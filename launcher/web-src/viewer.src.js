import * as THREE from "three";
import { SkinViewer, IdleAnimation, WalkingAnimation, RunningAnimation, WaveAnimation, FlyingAnimation, CrouchAnimation } from "skinview3d";
import { PETS } from "./pets.js";

const ANIMS = {
  idle: () => new IdleAnimation(),
  walk: () => new WalkingAnimation(),
  run: () => new RunningAnimation(),
  wave: () => new WaveAnimation("right"),
  fly: () => new FlyingAnimation(),
  crouch: () => new CrouchAnimation(),
};

let viewer = null, petGroup = null, petDef = null, petBorn = 0, anchor = { x: 14, y: 22 };
const geoms = new Map(), mats = new Map();
const VOX = 1.1;

function mat(color) {
  if (!mats.has(color)) mats.set(color, new THREE.MeshLambertMaterial({ color, emissive: new THREE.Color(color).multiplyScalar(0.45) }));
  return mats.get(color);
}

function buildPet(def) {
  const g = new THREE.Group();
  const rows = def.grid, h = rows.length, w = Math.max(...rows.map(r => r.length));
  if (!geoms.has("box")) geoms.set("box", new THREE.BoxGeometry(VOX * 0.98, VOX * 0.98, VOX * 1.3));
  for (let y = 0; y < h; y++) for (let x = 0; x < rows[y].length; x++) {
    const ch = rows[y][x];
    if (ch === "." || ch === " " || !def.pal[ch]) continue;
    const m = new THREE.Mesh(geoms.get("box"), mat(def.pal[ch]));
    m.position.set((x - (w - 1) / 2) * VOX, ((h - 1) / 2 - y) * VOX, 0);
    g.add(m);
  }
  return g;
}

function computeAnchor() {
  const box = new THREE.Box3().setFromObject(viewer.playerWrapper);
  anchor = { x: box.max.x + 3, y: box.max.y - 8 };
}

function tick(now) {
  requestAnimationFrame(tick);
  if (!viewer || !petGroup) return;
  const t = now / 1000;
  const age = Math.min(1, (now - petBorn) / 450);
  const pop = age < 1 ? 1 + 2.2 * Math.pow(age - 1, 3) + 1.2 * Math.pow(age - 1, 2) : 1;   // ease-out-back
  petGroup.position.set(anchor.x + Math.sin(t * 0.9) * 2.2, anchor.y + Math.sin(t * 1.7) * 1.6, 7 + Math.cos(t * 0.9) * 3);
  petGroup.rotation.y = Math.sin(t * 0.8) * 0.55;
  petGroup.scale.setScalar(Math.max(0.001, pop));
}
requestAnimationFrame(tick);

const API = {
  PETS,
  init(canvas, width, height) {
    viewer = new SkinViewer({ canvas, width, height, fov: 32, zoom: 0.86, animation: ANIMS.idle() });
    viewer.controls.enableZoom = false;
    viewer.controls.enablePan = false;
    viewer.playerWrapper.rotation.y = -0.45;
    viewer.autoRotateSpeed = 0.6;
    return viewer;
  },
  async setSkin(src, model) {
    await viewer.loadSkin(src, { model: model || "auto-detect" });
    computeAnchor();
  },
  setPet(id) {
    if (petGroup) { viewer.scene.remove(petGroup); petGroup = null; }
    petDef = PETS.find(p => p.id === id);
    if (!petDef || !petDef.grid) return;
    petGroup = buildPet(petDef);
    petBorn = performance.now();
    viewer.scene.add(petGroup);
  },
  model() { return viewer.playerObject.skin.modelType; },
  setAnim(name) { viewer.animation = (ANIMS[name] || ANIMS.idle)(); },
  setSpin(on) { viewer.autoRotate = !!on; },
  resize(w, h) { if (viewer) viewer.setSize(w, h); },
  _debug() { return { anchor, box: new THREE.Box3().setFromObject(viewer.playerWrapper) }; },
};

window.BorshViewer = API;
window.PETS = PETS;
