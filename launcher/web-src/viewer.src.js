import * as THREE from "three";
import { SkinViewer, IdleAnimation, WalkingAnimation, RunningAnimation, WaveAnimation, FlyingAnimation, CrouchAnimation } from "skinview3d";
import { PETS } from "./pets.js";
import { createWings, animateWings, WING_STYLES } from "./wings.js";

const ANIMS = {
  idle: () => new IdleAnimation(), walk: () => new WalkingAnimation(), run: () => new RunningAnimation(),
  wave: () => new WaveAnimation("right"), fly: () => new FlyingAnimation(), crouch: () => new CrouchAnimation(),
};
let wingRig=null, wingIdx=-1, viewer=null, petGroup=null, petDef=null, petBorn=0, anchor={x:14,y:22,z:0};
const geoms=new Map(), mats=new Map(), VOX=1.1;
let activeModel=null, activeModelRig=null, activeModelBorn=0, lastModelFrame=0, previewAnimMode="idle", activeModelGeneration=0;
function mat(color){if(!mats.has(color))mats.set(color,new THREE.MeshLambertMaterial({color,emissive:new THREE.Color(color).multiplyScalar(.45)}));return mats.get(color);}
function buildPet(def){const g=new THREE.Group(),rows=def.grid,h=rows.length,w=Math.max(...rows.map(r=>r.length));if(!geoms.has("box"))geoms.set("box",new THREE.BoxGeometry(VOX*.98,VOX*.98,VOX*1.3));for(let y=0;y<h;y++)for(let x=0;x<rows[y].length;x++){const ch=rows[y][x];if(ch==="."||ch===" "||!def.pal[ch])continue;const m=new THREE.Mesh(geoms.get("box"),mat(def.pal[ch]));m.position.set((x-(w-1)/2)*VOX,((h-1)/2-y)*VOX,0);g.add(m);}return g;}
function computeAnchor(){
  // Companion preview is parented to the player wrapper (not the scene), so it
  // follows yaw, spin, skin changes and the player animation instead of floating
  // at an old screen-space coordinate.
  viewer.playerWrapper.updateMatrixWorld(true);
  const box=new THREE.Box3().setFromObject(viewer.playerWrapper);
  const worldAnchor=new THREE.Vector3(box.max.x+3,box.max.y-8,box.max.z+3);
  const localAnchor=viewer.playerWrapper.worldToLocal(worldAnchor);
  anchor={x:localAnchor.x,y:localAnchor.y,z:localAnchor.z};
}
let lookOn=true;const look={nx:0,ny:0};const clampN=(v,a,b)=>Math.max(a,Math.min(b,v));
addEventListener("pointermove",e=>{if(!viewer||!viewer.canvas)return;const r=viewer.canvas.getBoundingClientRect();if(!r.width)return;look.nx=clampN((e.clientX-(r.left+r.width/2))/Math.max(320,innerWidth/2),-1,1);look.ny=clampN((e.clientY-(r.top+r.height*.22))/Math.max(220,innerHeight/2),-1,1);});
function lookTick(){if(!viewer||!lookOn||viewer.autoRotate)return;const head=viewer.playerObject.skin.head,w=viewer.playerWrapper;const base=wingRig?Math.PI+.42:-.45;w.rotation.y+=((base+look.nx*.3)-w.rotation.y)*.08;const yaw=wingRig?0:clampN(look.nx*.95-(w.rotation.y+.45)*.6,-1.05,1.05),pitch=clampN(look.ny*.6,-.55,.6);head.rotation.y+=(yaw-head.rotation.y)*.16;head.rotation.x+=(pitch-head.rotation.x)*.16;}

// Bedrock geometry preview: model JSON and its Base64 texture are taken from the supplied Pulse bundle.
const FACE_ORDER=["west","east","north","south","up","down"];
const FACE_VERTS={
  west:[3,2,0,1], east:[4,5,7,6], north:[2,4,6,0], south:[5,3,1,7], up:[3,5,4,2], down:[0,6,7,1]
};
// Bedrock mirror changes the winding of the X faces and swaps top/bottom faces.
const FACE_VERTS_MIRROR={
  west:[4,5,7,6], east:[3,2,0,1], north:[2,4,6,0], south:[5,3,1,7], up:[0,6,7,1], down:[3,5,4,2]
};
// Pulse keeps the normal up/down winding for legacy array UV boxes even when mirrored.
const FACE_VERTS_MIRROR_LEGACY={
  west:[4,5,7,6], east:[3,2,0,1], north:[2,4,6,0], south:[5,3,1,7], up:[3,5,4,2], down:[0,6,7,1]
};
function uvCorners(uv,tw,th,mirror=false){
  if(!uv||!Array.isArray(uv.uv)||!Array.isArray(uv.uv_size))return null;
  const [u,v]=uv.uv,[w,h]=uv.uv_size;
  if(Math.abs(w)<.001||Math.abs(h)<.001)return null;
  let u0=u/tw,u1=(u+w)/tw;
  // Pulse GeoModelParser flips U on every non-mirrored Bedrock face.
  if(!mirror)[u0,u1]=[u1,u0];
  const v0=v/th,v1=(v+h)/th;
  let pts=[[u0,v0],[u1,v0],[u1,v1],[u0,v1]];
  const turns=Math.floor((((Number(uv.uv_rotation)||0)%360)+360)%360/90);
  for(let n=0;n<turns;n++)pts=[pts[1],pts[2],pts[3],pts[0]];
  // TextureLoader uses flipY=true, so Bedrock's top-origin V is inverted here.
  return pts.map(([x,y])=>[x,1-y]);
}
function legacyUvFaces(uv,size){
  const [sx0,sy0,sz0]=size, sx=Math.floor(sx0),sy=Math.floor(sy0),sz=Math.floor(sz0),[u,v]=uv;
  return {
    west:{uv:[u+sz+sx,v+sz],uv_size:[sz,sy]},
    east:{uv:[u,v+sz],uv_size:[sz,sy]},
    north:{uv:[u+sz,v+sz],uv_size:[sx,sy]},
    south:{uv:[u+sz+sx+sz,v+sz],uv_size:[sx,sy]},
    up:{uv:[u+sz,v],uv_size:[sx,sz]},
    down:{uv:[u+sz+sx,v+sz],uv_size:[sx,-sz]}
  };
}
function cubeGeometry(cube,tw,th,boneInflate=0){
  const origin=cube.origin||[0,0,0],size=cube.size||[0,0,0];
  const inflate=Number(cube.inflate??boneInflate??0),mirror=!!cube.mirror;
  // Local cube vertices use the same converted Bedrock coordinates as Pulse:
  // x is inverted, Y/Z remain positive. Bone/cube pivots are applied separately.
  let x0=-size[0]/2-inflate,x1=size[0]/2+inflate;
  let y0=-size[1]/2-inflate,y1=size[1]/2+inflate;
  let z0=-size[2]/2-inflate,z1=size[2]/2+inflate;
  // Pulse GeoModelParser expands zero-thickness Bedrock cubes. In this preview
  // coordinates are pixels (Pulse uses blocks), so 0.001 block = 0.016 px.
  const thicken=(a,b)=>{if(b-a<.008){const mid=(a+b)*.5;return[mid-.016,mid+.016];}return[a,b];};
  [x0,x1]=thicken(x0,x1);[y0,y1]=thicken(y0,y1);[z0,z1]=thicken(z0,z1);
  const vertices=[[x0,y0,z0],[x0,y0,z1],[x0,y1,z0],[x0,y1,z1],[x1,y1,z0],[x1,y1,z1],[x1,y0,z0],[x1,y0,z1]];
  const pos=[],uvs=[],indices=[];
  const raw=cube.uv;
  const legacy=Array.isArray(raw);
  const faces=legacy?legacyUvFaces(raw,size):(raw||{});
  const faceVerts=mirror?(legacy?FACE_VERTS_MIRROR_LEGACY:FACE_VERTS_MIRROR):FACE_VERTS;
  let cursor=0;
  for(const face of FACE_ORDER){
    const faceUv=uvCorners(faces[face],tw,th,mirror);
    if(!faceUv)continue;
    const ids=faceVerts[face];
    for(let i=0;i<4;i++){
      const v=vertices[ids[i]];
      pos.push(v[0],v[1],v[2]);
      uvs.push(faceUv[i][0],faceUv[i][1]);
    }
    indices.push(cursor,cursor+1,cursor+2,cursor,cursor+2,cursor+3);
    cursor+=4;
  }
  const geometry=new THREE.BufferGeometry();
  geometry.setAttribute("position",new THREE.Float32BufferAttribute(pos,3));
  geometry.setAttribute("uv",new THREE.Float32BufferAttribute(uvs,2));
  geometry.setIndex(indices);geometry.computeVertexNormals();
  return geometry;
}
function vec3(v,sign=[1,1,1]){return new THREE.Vector3((v?.[0]||0)*sign[0],(v?.[1]||0)*sign[1],(v?.[2]||0)*sign[2]);}
function buildBoneTree(geo,material,tw,th){
  const bones=geo.bones||[],groups=new Map(),wingNodes=[],pivots=new Map();
  const convertedPivot=p=>new THREE.Vector3(-(p?.[0]||0),p?.[1]||0,p?.[2]||0);
  for(const bone of bones)pivots.set(bone.name,convertedPivot(bone.pivot||[0,0,0]));
  for(const bone of bones){
    const g=new THREE.Group();g.name=bone.name||"bone";g.visible=!bone.neverRender;const bp=pivots.get(bone.name)||new THREE.Vector3();
    const parentPivot=bone.parent?pivots.get(bone.parent)||new THREE.Vector3():new THREE.Vector3();
    // Bedrock pivots are model-space coordinates; convert them to parent-local deltas.
    g.position.copy(bp).sub(parentPivot);g.userData.bedrockPivot=bp.clone();
    g.userData.bvBasePosition=g.position.clone();g.userData.bvBaseScale=g.scale.clone();
    const rot=bone.rotation||[0,0,0];
    // Pulse/Gecko rotates bones Z -> Y -> X. Preserve that order explicitly.
    g.rotation.order="ZYX";
    g.rotation.set(THREE.MathUtils.degToRad(-rot[0]),THREE.MathUtils.degToRad(-rot[1]),THREE.MathUtils.degToRad(rot[2]),"ZYX");
    g.userData.bvBaseRotation={x:g.rotation.x,y:g.rotation.y,z:g.rotation.z};
    if(/wing|крыл/i.test(g.name)){g.userData.bvBaseRotationZ=g.rotation.z;wingNodes.push(g);}
    for(const cube of bone.cubes||[]){
      const cg=new THREE.Group(),cp=convertedPivot(cube.pivot||[0,0,0]);cg.position.copy(cp).sub(bp);
      const cr=cube.rotation||[0,0,0];cg.rotation.order="ZYX";cg.rotation.set(THREE.MathUtils.degToRad(-cr[0]),THREE.MathUtils.degToRad(-cr[1]),THREE.MathUtils.degToRad(cr[2]),"ZYX");
      const geom=cubeGeometry(cube,tw,th,bone.inflate||0),origin=cube.origin||[0,0,0],size=cube.size||[0,0,0];
      const center=new THREE.Vector3(-(origin[0]+size[0]/2),origin[1]+size[1]/2,origin[2]+size[2]/2);
      center.sub(cp);
      const mesh=new THREE.Mesh(geom,material);mesh.position.copy(center);mesh.frustumCulled=false;cg.add(mesh);g.add(cg);
    }
    groups.set(bone.name,g);
  }
  const root=new THREE.Group();
  for(const bone of bones){const g=groups.get(bone.name),parent=bone.parent&&groups.get(bone.parent);(parent||root).add(g);}
  root.userData.wingNodes=wingNodes;
  root.userData.boneGroups=groups;
  return root;
}
function removeLegacyWings(){
  if(wingRig?.parent)wingRig.parent.remove(wingRig);
  wingRig=null;wingIdx=-1;
}
function removeLegacyPet(){
  if(petGroup?.parent)petGroup.parent.remove(petGroup);
  petGroup=null;petDef=null;
}
function disposeModelRig(){
  // Increment first so any pending TextureLoader callback becomes stale.
  activeModelGeneration++;
  const roots=new Set();
  if(activeModelRig?.root)roots.add(activeModelRig.root);
  // Sweep every mount below the player wrapper. A stale preview root can survive
  // a rapid A -> B -> C switch if a skin/body object was replaced meanwhile.
  viewer?.playerWrapper?.traverse(o=>{if(o?.userData?.bvImportedCosmeticRig===true||o?.userData?.borshWearableRoot===true)roots.add(o);});
  for(const root of roots){
    if(root.parent)root.parent.remove(root);
    root.traverse(o=>{if(o.isMesh&&o.geometry)o.geometry.dispose();});
  }
  if(activeModelRig?.material)activeModelRig.material.dispose();
  if(activeModelRig?.texture)activeModelRig.texture.dispose();
  activeModelRig=null;
}
function previewFitScale(_root,_type,authoredScale){
  // Pulse catalog scales are authored per model. Never auto-fit them to a generic
  // player box: that shrank the Raven to 47% and wide wings to roughly 33%.
  return authoredScale;
}
function setModelCosmetic(item){
  const next=item||null;
  // The catalog can request the same item from several UI refresh paths. Treat
  // repeat requests as a no-op while the one active rig is still mounted.
  if(next&&activeModel===next&&activeModelRig?.root?.parent)return;
  activeModel=next;disposeModelRig();
  const generation=activeModelGeneration;
  // Never layer the old pixel pet / legacy wing rig under an imported 3D model.
  removeLegacyWings();
  removeLegacyPet();
  if(!viewer||!next||!next.model_json)return;
  const requestedItem=next;
  const mj=next.model_json,model=mj.model||{},geo=model["minecraft:geometry"]?.[0];if(!geo)return;
  let texture=null,material=null,root=null;
  try{
    if(mj.texture){
      texture=new THREE.TextureLoader().load("data:image/png;base64,"+mj.texture,loaded=>{if(generation!==activeModelGeneration||activeModel!==requestedItem)loaded.dispose();});
      texture.magFilter=THREE.NearestFilter;texture.minFilter=THREE.NearestFilter;texture.colorSpace=THREE.SRGBColorSpace;
      if(mj.textureAnimation?.frameCount>1){const count=Math.max(1,Number(mj.textureAnimation.frameCount)||1);texture.wrapT=THREE.RepeatWrapping;texture.repeat.y=1/count;texture.offset.y=1-1/count;}
    }
    material=new THREE.MeshBasicMaterial({map:texture||null,color:texture?0xffffff:0xff7777,transparent:true,alphaTest:.02,side:THREE.DoubleSide,depthWrite:true});
    const uvTextureHeight=Number(mj.textureAnimation?.frameHeight)||Number(geo.description?.texture_height)||64;
    root=buildBoneTree(geo,material,geo.description?.texture_width||64,uvTextureHeight);
    root.userData.bvImportedCosmeticRig=true;
    root.userData.borshWearableRoot=true;
    root.userData.borshWearableId=Number(item.id)||0;
    const parsedAnimations=parseBedrockAnimations(mj.animation,item.id);
    // The launcher preview is already in Three.js world coordinates. Pulse's
    // renderer applies a Z180 inside Minecraft's flipped model matrix; those two
    // flips cancel. Applying Z180 again here mirrored the item vertically.
    // Match Pulse's original render stack: apply roll(Z), yaw(Y), then pitch(X).
    // ZYX is important for imported pets, hats and backpacks with compound rotations.
    root.rotation.order="ZYX";
    const petFacingCorrection=(item.type==="pet"&&Number(item.id)===192)?180:0;
    root.rotation.set(
      THREE.MathUtils.degToRad(Number(mj.pitch||0)),
      THREE.MathUtils.degToRad(Number(mj.yaw||0)+petFacingCorrection),
      THREE.MathUtils.degToRad(Number(mj.roll||0)),
      "ZYX"
    );
    const previewScale=Number(mj.previewScale)||0,modelScale=Number(mj.scale)||1;
    // Pulse sets previewScale=1 as the neutral default for many imported models.
    // In that case use the authored model scale; only non-neutral previewScale is an override.
    const authored=Math.max(.05,Math.min(3,previewScale>0&&Math.abs(previewScale-1)>.0001?previewScale:modelScale));
    const fittedScale=previewFitScale(root,item.type,authored);
    // Pets and head accessories are front-facing companions: keep their authored
    // Bedrock depth and handedness. Only back-mounted items (wings/backpacks) are
    // mirrored through depth to sit behind the torso in skinview3d.
    const depthSign=(item.type==="wings"||item.type==="bodywear")?-1:1;
    root.scale.set(fittedScale,fittedScale,fittedScale*depthSign);
    const pos=Number(mj.pos||((item.type==="hat")?2:1));
    const mount=item.type==="hat"||pos===2?viewer.playerObject.skin.head:viewer.playerObject.skin.body;
    // These are the same model-space offsets as Pulse: pos=2 mounts to head,
    // everything else (wings, backpacks and pets) mounts to the torso.
    const isBodyMount=mount===viewer.playerObject.skin.body;
    // skinview3d places the body Group at its centre (y=-6), while Pulse's BODY
    // attachment point is the upper body pivot. Add 6px to convert between them.
    // Keep the source x/y/z offsets untouched; every Pulse model was authored for
    // those exact offsets and must not be squeezed toward the player.
    const bodyYOffset=isBodyMount?(-0.3*16+6):0;
    // Keep the launcher preview aligned with the in-game back mount. These are
    // position-only corrections: all catalogue scale values remain authoritative.
    const wingMountY={136:-.19,123:-.34,124:-.68,94:-.52,99:-.53,82:.22,86:-.07,91:-.03,65:-.03,61:-.24,62:-.36,63:-.34,64:-.33,25:-.22};
    const wingCorrection=item.type==="wings"?(Number(wingMountY[Number(item.id)])||0)*16:0;
    const mountX=Number(mj.x||0);
    root.position.set(
      mountX*16+(item.type==="wings"&&Number(item.id)===64?.08*16:0),
      Number(mj.y||0)*16+Number(mj.previewY||0)*16+bodyYOffset+wingCorrection,
      Number(mj.z||0)*16*depthSign
    );
    if(generation!==activeModelGeneration||activeModel!==requestedItem){
      root.traverse(o=>{if(o.isMesh&&o.geometry)o.geometry.dispose();});
      if(material)material.dispose();if(texture)texture.dispose();return;
    }
    mount.add(root);
    activeModelRig={root,texture,material,type:item.type,pet:item.type==="pet",depthSign,basePosition:root.position.clone(),baseYaw:root.rotation.y,textureAnimation:mj.textureAnimation||null,animations:parsedAnimations};
    activeModelBorn=performance.now();
  }catch(err){
    console.warn("Borsh 3D cosmetic preview failed",err);
    if(root?.parent)root.parent.remove(root);
    if(root)root.traverse(o=>{if(o.isMesh&&o.geometry)o.geometry.dispose();});
    if(material)material.dispose();if(texture)texture.dispose();
    activeModelRig=null;
  }
}
function rotationValue(value,channelName=""){
  if(typeof value==="number"&&Number.isFinite(value))return [value,value,value];
  if(Array.isArray(value)&&value.length===1&&Number.isFinite(Number(value[0])))return [Number(value[0]),Number(value[0]),Number(value[0])];
  if(Array.isArray(value)&&value.length>=3)return [Number(value[0])||0,Number(value[1])||0,Number(value[2])||0];
  if(value&&typeof value==="object")return rotationValue(value.post??value.vector??value.pre,channelName);
  return null;
}
function parseBedrockFrames(channel,channelName=""){
  const makeFrame=(time,raw)=>{
    const value=rotationValue(raw,channelName);if(!value)return null;
    const preValue=raw&&typeof raw==="object"&&!Array.isArray(raw)&&raw.pre!==undefined?rotationValue(raw.pre,channelName):null;
    return {time,value,preValue,lerpMode:String(raw?.lerp_mode||"linear").toLowerCase(),easing:String(raw?.easing||"")};
  };
  if(Array.isArray(channel)||typeof channel==="number"){const f=makeFrame(0,channel);return f?[f]:[];}
  if(!channel||typeof channel!=="object")return [];
  return Object.entries(channel).map(([time,value])=>makeFrame(Number(time),value))
    .filter(frame=>frame&&Number.isFinite(frame.time)&&frame.time>=0).sort((a,b)=>a.time-b.time);
}
function animationAlias(name){const key=String(name).toLowerCase();if(key.startsWith("animation.")){const dot=key.lastIndexOf(".");if(dot>"animation.".length&&dot<key.length-1)return key.slice(dot+1);}return key;}
function animationLoops(value){return value===undefined||value===null?true:(value===true||String(value).toLowerCase()==="true");}
function animationBoneAlias(itemId,name){const bone=String(name).toLowerCase();if(Number(itemId)===45){if(bone==="wing_structure2")return "upper_wing";if(bone==="wing_structure4")return "upper_wing2";if(bone==="pitchfork")return null;}return bone;}
function parseBedrockAnimations(animationRoot,itemId){
  const source=animationRoot?.animations||{},result={};
  for(const [name,animation] of Object.entries(source)){
    const tracks={};let latest=0;
    for(const [bone,channels] of Object.entries(animation?.bones||{})){
      const boneName=animationBoneAlias(itemId,bone);if(!boneName)continue;
      const boneTracks={};
      for(const channel of ["rotation","position","scale"]){
        const frames=parseBedrockFrames(channels?.[channel],channel);
        if(frames.length){boneTracks[channel]=frames;latest=Math.max(latest,frames[frames.length-1].time);}
      }
      if(Object.keys(boneTracks).length)tracks[boneName]=boneTracks;
    }
    if(Object.keys(tracks).length){
      const declaredLength=Number(animation.animation_length)||0;let length=Math.max(declaredLength,latest);if(!(length>0))length=1;const track={length,loop:animationLoops(animation.loop),tracks};
      const fullName=name.toLowerCase();result[fullName]=track;
      const alias=animationAlias(fullName);if(alias!==fullName&&!result[alias])result[alias]=track;
    }
  }
  return result;
}
function sampleBedrockTrack(track,boneName,time,channel="rotation",fallback=[0,0,0]){
  const frames=track?.tracks?.[boneName.toLowerCase()]?.[channel];if(!frames?.length)return fallback;
  const length=Math.max(.001,track.length),t=track.loop?((time%length)+length)%length:Math.min(time,length);
  if(frames.length===1)return t<frames[0].time&&frames[0].preValue?frames[0].preValue:frames[0].value;
  let leftIndex=0,rightIndex=1,sample=t;
  if(t<frames[0].time){if(track.loop){leftIndex=frames.length-1;rightIndex=0;sample=t+length;}else return frames[0].preValue||frames[0].value;}
  else if(t>frames[frames.length-1].time){if(track.loop){leftIndex=frames.length-1;rightIndex=0;}else return frames[frames.length-1].value;}
  else{for(let i=0;i<frames.length-1;i++){if(t>=frames[i].time&&t<=frames[i+1].time){leftIndex=i;rightIndex=i+1;break;}}}
  const left=frames[leftIndex],right=frames[rightIndex];let rightTime=right.time;if(rightIndex<=leftIndex)rightTime+=length;
  let alpha=Math.max(0,Math.min(1,(sample-left.time)/Math.max(.0001,rightTime-left.time)));
  const start=left.value,finish=right.preValue||right.value;
  if(left.lerpMode==="step")return start;
  if(left.easing.toLowerCase()==="easeinoutquad")alpha=alpha<.5?2*alpha*alpha:1-Math.pow(-2*alpha+2,2)/2;
  if(left.lerpMode==="catmullrom"){
    const prevIndex=leftIndex>0?leftIndex-1:(track.loop?frames.length-1:leftIndex);
    const nextIndex=rightIndex<frames.length-1?rightIndex+1:(track.loop?0:rightIndex);
    const p0=frames[prevIndex].value,p1=start,p2=finish,p3=frames[nextIndex].preValue||frames[nextIndex].value;
    const a2=alpha*alpha,a3=a2*alpha;
    return p1.map((v,i)=>.5*((2*v)+(-p0[i]+p2[i])*alpha+(2*p0[i]-5*v+4*p2[i]-p3[i])*a2+(-p0[i]+3*v-3*p2[i]+p3[i])*a3));
  }
  return start.map((v,i)=>v+(finish[i]-v)*alpha);
}
function applyBedrockAnimation(now){
  const rig=activeModelRig;if(!rig?.animations||!rig.root?.userData?.boneGroups)return;
  const all=rig.animations;
  const track=(previewAnimMode==="moving"?(all.moving||all.walking||all.walk||all.run):(all.gui||all.idle||all.main||all.anim||all.animation||all.afk||all["4leaf_hat"]))||Object.values(all)[0];
  if(!track)return;
  const t=Math.max(0,(now-activeModelBorn)/1000),groups=rig.root.userData.boneGroups;
  groups.forEach((group,name)=>{
    const base=group.userData.bvBaseRotation||{x:0,y:0,z:0};
    const basePosition=group.userData.bvBasePosition||group.position;
    const baseScale=group.userData.bvBaseScale||group.scale;
    const rotation=sampleBedrockTrack(track,name,t,"rotation");
    const position=sampleBedrockTrack(track,name,t,"position");
    const scale=sampleBedrockTrack(track,name,t,"scale",[1,1,1]);
    group.rotation.order="ZYX";
    group.rotation.set(base.x-THREE.MathUtils.degToRad(rotation[0]),base.y-THREE.MathUtils.degToRad(rotation[1]),base.z+THREE.MathUtils.degToRad(rotation[2]),"ZYX");
    group.position.set(basePosition.x-position[0],basePosition.y+position[1],basePosition.z+position[2]);
    group.scale.set(baseScale.x*scale[0],baseScale.y*scale[1],baseScale.z*scale[2]);
  });
}

function tick(now){
  requestAnimationFrame(tick);
  const dt=lastModelFrame?Math.min(.05,Math.max(.001,(now-lastModelFrame)/1000)):1/60;
  lastModelFrame=now;
  const easing=1-Math.exp(-12*dt);
  lookTick();animateWings(wingRig,now);
  if(petGroup){const t=now/1000,age=Math.min(1,(now-petBorn)/520),pop=age<1?1+2.2*Math.pow(age-1,3)+1.2*Math.pow(age-1,2):1;petGroup.position.set(anchor.x+Math.sin(t*.8)*.55,anchor.y+Math.sin(t*1.35)*.34,anchor.z+Math.cos(t*.8)*.55);petGroup.rotation.y=Math.sin(t*.65)*.18;petGroup.scale.setScalar(Math.max(.001,pop));}
  if(activeModelRig?.pet&&activeModelRig.basePosition){const t=now/1000;activeModelRig.root.position.y=activeModelRig.basePosition.y+Math.sin(t*1.25)*.22;activeModelRig.root.rotation.y=activeModelRig.baseYaw+Math.sin(t*.55)*.08;}
  applyBedrockAnimation(now);
  if(activeModelRig?.textureAnimation&&activeModelRig.texture){const a=activeModelRig.textureAnimation,count=Math.max(1,Number(a.frameCount)||1),duration=Math.max(1,Number(a.frameTime)||5),frame=Math.floor(now/50/duration)%count;activeModelRig.texture.offset.y=1-(frame+1)/count;}
  if(activeModelRig?.type==="wings"&&!Object.keys(activeModelRig.animations||{}).length&&activeModelRig.root?.userData?.wingNodes?.length){const t=now/1000;activeModelRig.root.userData.wingNodes.forEach((g,i)=>{const base=Number(g.userData.bvBaseRotationZ)||0;const target=base+Math.sin(t*2.35+i*Math.PI)*.045;g.rotation.z+=(target-g.rotation.z)*easing;});}
}
requestAnimationFrame(tick);

const API={
  PETS,
  init(canvas,width,height){viewer=new SkinViewer({canvas,width,height,fov:32,zoom:.86,animation:ANIMS.idle()});viewer.controls.enableZoom=false;viewer.controls.enablePan=false;viewer.playerWrapper.rotation.y=-.45;viewer.autoRotateSpeed=.6;return viewer;},
  async setSkin(src,model){await viewer.loadSkin(src,{model:model||"auto-detect"});computeAnchor();if(activeModel)setModelCosmetic(activeModel);},
  setPet(id){
    if(!viewer)return;
    removeLegacyPet();
    if(Number(id)>0){
      setModelCosmetic(null);
      removeLegacyWings();
      petDef=PETS.find(p=>p.id===Number(id));
      if(!petDef||!petDef.grid)return;
      petGroup=buildPet(petDef);petBorn=performance.now();viewer.playerWrapper.add(petGroup);
    }
  },
  setWings(idx){
    if(!viewer)return;
    if(Number(idx)>=0){setModelCosmetic(null);removeLegacyPet();}
    removeLegacyWings();
    if(Number(idx)<0){viewer.zoom=.86;return;}
    wingIdx=Number(idx);viewer.zoom=.6;wingRig=createWings(wingIdx);viewer.playerObject.skin.body.add(wingRig);
  },
  setModelCosmetic,clearModelCosmetic(){setModelCosmetic(null);},
  hasModelCosmetic(){return !!activeModel&&!!activeModelRig?.root?.parent;},
  WING_STYLES:WING_STYLES.map(s=>s.name),model(){return viewer.playerObject.skin.modelType;},
  setAnim(name){lookOn=!name||name==="idle";previewAnimMode=(name==="walk"||name==="run")?"moving":"idle";viewer.animation=(ANIMS[name]||ANIMS.idle)();},setSpin(on){viewer.autoRotate=!!on;},resize(w,h){if(viewer)viewer.setSize(w,h);},
  _debug(){return{anchor,box:new THREE.Box3().setFromObject(viewer.playerWrapper),model:activeModel?.name||null};}
};
window.BorshViewer=API;window.PETS=PETS;
