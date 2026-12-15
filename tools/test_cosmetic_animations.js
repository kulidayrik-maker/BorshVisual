#!/usr/bin/env node
'use strict';

// Runtime-level checks for the exact animation parser shipped in launcher/web/viewer.js.
// This does not require the browser or a WebGL context.
const fs = require('node:fs');
const vm = require('node:vm');
const path = require('node:path');

const root = path.resolve(__dirname, '..');
const viewerPath = `${root}/launcher/web/viewer.js`;
const catalogPath = `${root}/launcher/web/assets/cosmetics/pulse-model-catalog.json`;
const bundledSource = fs.readFileSync(viewerPath, 'utf8');
const sourceViewerPath = `${root}/launcher/web-src/viewer.src.js`;
const sourceViewer = fs.readFileSync(sourceViewerPath, 'utf8');

function loadRuntime(source, startToken, endToken, exportCode, label) {
  const start = source.indexOf(startToken);
  const end = source.indexOf(endToken, start);
  if (start < 0 || end < 0) throw new Error(`${label} animation parser was not found.`);
  const runtime = {};
  vm.createContext(runtime);
  vm.runInContext(source.slice(start, end) + `\n${exportCode}`, runtime);
  return runtime;
}

const context = loadRuntime(
  bundledSource,
  'function hRotationValue(',
  'function hApplyModelAnimation(',
  'this.parse=hParseModelAnimations;this.frames=hParseModelFrames;this.sample=hSampleModelTrack;this.alias=hAnimationAlias;this.boneAlias=hAnimationBoneAlias;',
  'Bundled launcher'
);
const sourceContext = loadRuntime(
  sourceViewer,
  'function rotationValue(',
  'function applyBedrockAnimation(',
  'this.parse=parseBedrockAnimations;this.frames=parseBedrockFrames;this.sample=sampleBedrockTrack;this.alias=animationAlias;this.boneAlias=animationBoneAlias;',
  'Launcher source'
);

// Build every model's actual Three.js rig with lightweight geometry stubs. This exercises
// the bundled importer and UV/vertex generation for all catalogue cubes without WebGL.
class FakeVector3 {
  constructor(x = 0, y = 0, z = 0) { this.set(x, y, z); }
  set(x, y, z) { this.x = x; this.y = y; this.z = z; return this; }
  clone() { return new FakeVector3(this.x, this.y, this.z); }
}
class FakeObject3D {
  constructor() {
    this.position = new FakeVector3();
    this.rotation = { x: 0, y: 0, z: 0, order: 'XYZ', set: (x, y, z, order) => { Object.assign(this.rotation, { x, y, z, order }); } };
    this.scale = new FakeVector3(1, 1, 1);
    this.userData = {};
    this.children = [];
    this.name = '';
  }
  add(child) { this.children.push(child); child.parent = this; }
}
class FakeAttribute {
  constructor(array, itemSize) { this.array = Array.from(array); this.itemSize = itemSize; }
}
class FakeGeometry {
  constructor() { this.attributes = {}; this.index = []; }
  setAttribute(name, attr) { this.attributes[name] = attr; }
  setIndex(index) { this.index = Array.from(index); }
  computeVertexNormals() {}
}
class FakeMesh extends FakeObject3D {
  constructor(geometry, material) { super(); this.geometry = geometry; this.material = material; this.isMesh = true; }
}
const geometryContext = { Ye: FakeObject3D, ze: FakeMesh, nn: FakeGeometry, Ot: FakeAttribute };
vm.createContext(geometryContext);
const geometryStart = bundledSource.indexOf('var hFaceOrder=');
const geometryEnd = bundledSource.indexOf('function hModelRender()', geometryStart);
if (geometryStart < 0 || geometryEnd < 0) throw new Error('Bundled model geometry builder was not found.');
vm.runInContext(bundledSource.slice(geometryStart, geometryEnd) + '\nthis.buildRig=hModelBuildBones;', geometryContext);

const catalog = JSON.parse(fs.readFileSync(catalogPath, 'utf8'));
let animatedModels = 0;
let clips = 0;
let channels = 0;
let keyframes = 0;
let samples = 0;
const errors = [];

function ensure(condition, message) {
  if (!condition) errors.push(message);
}
function channelKeyframes(raw) {
  if (Array.isArray(raw) || typeof raw === 'number') return 1;
  if (raw && typeof raw === 'object') return Object.keys(raw).length;
  return 0;
}

let totalBuiltBones = 0;
let totalBuiltCubes = 0;
for (const item of catalog.items) {
  const geometry = item.model_json?.model?.['minecraft:geometry']?.[0];
  if (!geometry) errors.push(`Model ${item.id} ${item.name}: geometry missing in preview importer.`);
  else {
    try {
      const description = geometry.description || {};
      const built = geometryContext.buildRig(geometry, {}, Number(description.texture_width) || 64, Number(item.model_json.textureAnimation?.frameHeight) || Number(description.texture_height) || 64);
      const expectedCubes = (geometry.bones || []).reduce((n, bone) => n + (bone.cubes || []).length, 0);
      let builtCubes = 0;
      const visit = node => {
        if (node.isMesh) {
          builtCubes++;
          const pos = node.geometry?.attributes?.position?.array || [];
          const uv = node.geometry?.attributes?.uv?.array || [];
          const indices = node.geometry?.index || [];
          ensure(pos.length > 0 && pos.length % 3 === 0, `Model ${item.id}: malformed cube position buffer.`);
          ensure(uv.length === (pos.length / 3) * 2, `Model ${item.id}: position/UV vertex counts differ.`);
          ensure(indices.length > 0 && indices.length % 3 === 0 && indices.every(ix => Number.isInteger(ix) && ix >= 0 && ix < pos.length / 3), `Model ${item.id}: invalid cube triangle indices.`);
          ensure(pos.every(Number.isFinite) && uv.every(Number.isFinite), `Model ${item.id}: non-finite preview vertex/UV.`);
        }
        for (const child of node.children || []) visit(child);
      };
      visit(built);
      totalBuiltBones += built.userData.hBoneGroups.size;
      totalBuiltCubes += builtCubes;
      ensure(built.userData.hBoneGroups.size === (geometry.bones || []).length, `Model ${item.id}: preview rig bone count mismatch.`);
      ensure(builtCubes === expectedCubes, `Model ${item.id}: preview built ${builtCubes}/${expectedCubes} cubes.`);
    } catch (error) {
      errors.push(`Model ${item.id} ${item.name}: preview geometry build threw ${error.message}`);
    }
  }
  const animationRoot = item.model_json?.animation;
  const rawClips = animationRoot?.animations;
  if (!rawClips || !Object.keys(rawClips).length) continue;
  animatedModels++;
  const parsed = context.parse(animationRoot, item.id);
  const parsedSource = sourceContext.parse(animationRoot, item.id);
  ensure(JSON.stringify(parsed) === JSON.stringify(parsedSource), `Model ${item.id}: bundled and source animation parsers have diverged.`);
  const originalNames = Object.keys(rawClips);
  ensure(Object.keys(parsed).length > 0, `Model ${item.id} ${item.name}: no clips parsed.`);

  for (const originalName of originalNames) {
    const normalizedName = originalName.toLowerCase();
    const clip = parsed[normalizedName];
    clips++;
    ensure(!!clip, `Model ${item.id} ${item.name}: source clip ${originalName} was dropped.`);
    if (!clip) continue;

    const expectedAlias = context.alias(normalizedName);
    if (expectedAlias !== normalizedName) {
      ensure(parsed[expectedAlias] === clip, `Model ${item.id}: namespaced alias ${expectedAlias} does not resolve to ${originalName}.`);
    }

    let latestTime = 0;
    for (const [sourceBone, sourceChannels] of Object.entries(rawClips[originalName].bones || {})) {
      const targetBone = context.boneAlias(item.id, sourceBone);
      if (!targetBone) continue;
      for (const [channelName, rawFrames] of Object.entries(sourceChannels || {})) {
        if (!['rotation', 'position', 'scale'].includes(channelName)) continue;
        channels++;
        const parsedFrames = clip.tracks[targetBone.toLowerCase()]?.[channelName] || [];
        ensure(parsedFrames.length > 0, `Model ${item.id}/${originalName}: ${sourceBone}.${channelName} was not parsed.`);
        keyframes += channelKeyframes(rawFrames);
        for (const frame of parsedFrames) {
          latestTime = Math.max(latestTime, frame.time);
          const exact = context.sample(clip, targetBone, frame.time, channelName, channelName === 'scale' ? [1, 1, 1] : [0, 0, 0]);
          ensure(Array.isArray(exact) && exact.length === 3 && exact.every(Number.isFinite), `Model ${item.id}/${originalName}: invalid ${channelName} sample at ${frame.time}.`);
          samples++;
        }
        for (let i = 0; i + 1 < parsedFrames.length; i++) {
          const midpoint = (parsedFrames[i].time + parsedFrames[i + 1].time) / 2;
          const value = context.sample(clip, targetBone, midpoint, channelName, channelName === 'scale' ? [1, 1, 1] : [0, 0, 0]);
          ensure(Array.isArray(value) && value.length === 3 && value.every(Number.isFinite), `Model ${item.id}/${originalName}: invalid midpoint ${channelName} sample at ${midpoint}.`);
          samples++;
        }
      }
    }
    ensure(clip.length + 1e-5 >= latestTime, `Model ${item.id}/${originalName}: clip ends at ${clip.length}s before its last key at ${latestTime}s.`);
  }

  // Launcher preview should use a GUI pose where the source model provides one.
  const previewTrack = parsed.gui || parsed.idle || parsed.main || parsed.anim || parsed.animation || parsed.afk || parsed['4leaf_hat'] || Object.values(parsed)[0];
  ensure(!!previewTrack, `Model ${item.id}: launcher preview has no selectable animation track.`);
}

const angel = catalog.items.find(item => Number(item.id) === 45);
if (angel) {
  const parsed = context.parse(angel.model_json.animation, 45);
  const names = new Set(Object.values(parsed).flatMap(track => Object.keys(track.tracks)));
  ensure(names.has('upper_wing') && names.has('upper_wing2'), 'Angel: legacy wing names were not mapped to the current skeleton.');
  ensure(!names.has('pitchfork'), 'Angel: obsolete pitchfork track was not filtered.');
}

// Verify Catmull-Rom and pre/post handling with a synthetic known curve.
const testFrames = context.frames({
  '0': { pre: [0, 0, 0], post: [0, 0, 0], lerp_mode: 'catmullrom' },
  '1': { pre: [0, 10, 0], post: [0, 10, 0], lerp_mode: 'catmullrom' },
  '2': { pre: [0, 0, 0], post: [0, 0, 0] }
}, 'rotation');
const synthetic = { length: 2, loop: false, tracks: { root: { rotation: testFrames } } };
const curve = context.sample(synthetic, 'root', 0.5, 'rotation', [0, 0, 0]);
ensure(curve.every(Number.isFinite), 'Catmull-Rom pre/post sample is not finite.');
ensure(curve[1] > 0 && curve[1] < 10, 'Catmull-Rom pre/post interpolation did not interpolate between key values.');
const oneKey = context.frames({ '1': { pre: [0, 0, 0], post: [0, 10, 0] } }, 'rotation');
const oneKeyTrack = { length: 2, loop: false, tracks: { root: { rotation: oneKey } } };
const beforeSingleKey = context.sample(oneKeyTrack, 'root', 0.5, 'rotation', [0, 0, 0]);
const afterSingleKey = context.sample(oneKeyTrack, 'root', 1.5, 'rotation', [0, 0, 0]);
ensure(beforeSingleKey[1] === 0 && afterSingleKey[1] === 10, 'Single-key pre/post switching is incorrect.');

console.log(`Animated models: ${animatedModels}; source clips: ${clips}; channels: ${channels}; source keyframes: ${keyframes}.`);
console.log(`Runtime keyframe and midpoint samples checked: ${samples}; bundled/source parser parity: ${animatedModels}/${animatedModels} animated models.`);
console.log(`Preview rig built: ${totalBuiltBones} bones and ${totalBuiltCubes} cube meshes across ${catalog.items.length} models.`);
console.log(`Catmull-Rom/pre-post sample: [${curve.map(v => v.toFixed(3)).join(', ')}]; single-key pre/post: ${beforeSingleKey[1]} -> ${afterSingleKey[1]}.`);
if (errors.length) {
  console.error(`FAIL: ${errors.length} animation issue(s).`);
  for (const error of errors.slice(0, 60)) console.error(`  ${error}`);
  process.exit(1);
}
console.log('PASS: every animated catalogue model parses and samples through the bundled launcher runtime.');
