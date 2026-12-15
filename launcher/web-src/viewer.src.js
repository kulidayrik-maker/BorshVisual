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
let activeModel=null, activeModelRig=null, activeModelBorn=0;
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
    g.position.copy(bp).sub(parentPivot);g.userData.bedrockPivot=bp.clone();
    const rot=bone.rotation||[0,0,0];
    // Pulse/Gecko rotates bones Z -> Y -> X. Preserve that order explicitly.
    g.rotation.order="ZYX";
    g.rotation.set(THREE.MathUtils.degToRad(-rot[0]),THREE.MathUtils.degToRad(-rot[1]),THREE.MathUtils.degToRad(rot[2]),"ZYX");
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
  root.userData.wingNodes=wingNodes;return root;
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
  if(!activeModelRig)return;
  const {root,texture,material,pet}=activeModelRig;
  if(root.parent)root.parent.remove(root);
  root.traverse(o=>{if(o.isMesh&&o.geometry)o.geometry.dispose();});
  if(material)material.dispose();if(texture)texture.dispose();activeModelRig=null;
}
function previewFitScale(root,type,authoredScale){
  // Preview-only safety bounds. Pulse assets include oversized wings and backpacks;
  // keep every item inside a predictable envelope around the player.
  // Compact player-relative envelopes: huge source wings/backpacks are scaled down,
  // never allowed to cover the head or extend far beyond the avatar silhouette.
  const limits={wings:[14,16,6],hat:[10,10,8],bodywear:[10,13,6],pet:[9,11,7]};
  const limit=limits[type]||[20,20,16];
  root.updateMatrixWorld(true);
  const box=new THREE.Box3().setFromObject(root),size=new THREE.Vector3();box.getSize(size);
  const candidates=[1];
  if(size.x>0.01)candidates.push(limit[0]/(size.x*authoredScale));
  if(size.y>0.01)candidates.push(limit[1]/(size.y*authoredScale));
  if(size.z>0.01)candidates.push(limit[2]/(size.z*authoredScale));
  const fit=Math.max(.001,Math.min(1,...candidates));
  return authoredScale*fit;
}
function setModelCosmetic(item){
  activeModel=item||null;disposeModelRig();
  // Never layer the old pixel pet / legacy wing rig under an imported 3D model.
  removeLegacyWings();
  removeLegacyPet();
  if(!viewer||!item||!item.model_json)return;
  const requestedItem=item;
  const mj=item.model_json,model=mj.model||{},geo=model["minecraft:geometry"]?.[0];if(!geo)return;
  let texture=null,material=null;
  try{
    if(mj.texture){
      texture=new THREE.TextureLoader().load("data:image/png;base64,"+mj.texture,loaded=>{if(activeModel!==requestedItem)loaded.dispose();});
      texture.magFilter=THREE.NearestFilter;texture.minFilter=THREE.NearestFilter;texture.colorSpace=THREE.SRGBColorSpace;
      if(mj.textureAnimation?.frameCount>1){const count=Math.max(1,Number(mj.textureAnimation.frameCount)||1);texture.repeat.y=1/count;texture.offset.y=1-1/count;}
    }
    material=new THREE.MeshBasicMaterial({map:texture||null,color:texture?0xffffff:0xff7777,transparent:true,alphaTest:.02,side:THREE.DoubleSide,depthWrite:true});
    const root=buildBoneTree(geo,material,geo.description?.texture_width||64,geo.description?.texture_height||64);
    // The launcher preview is already in Three.js world coordinates. Pulse's
    // renderer applies a Z180 inside Minecraft's flipped model matrix; those two
    // flips cancel. Applying Z180 again here mirrored the item vertically.
    // Pulse root rotation order is Y -> X -> Z.
    root.rotation.order="YXZ";
    root.rotation.set(
      THREE.MathUtils.degToRad(Number(mj.pitch||0)),
      THREE.MathUtils.degToRad(Number(mj.yaw||0)),
      THREE.MathUtils.degToRad(Number(mj.roll||0)),
      "YXZ"
    );
    const authored=Math.max(.05,Math.min(3,Number(mj.previewScale||mj.scale||1)));
    const fittedScale=previewFitScale(root,item.type,authored);
    // skinview3d's camera-facing side is +Z, while Bedrock/Pulse +Z points
    // through the player's back. Mirror preview depth so wings/backpacks sit behind the torso.
    root.scale.set(fittedScale,fittedScale,-fittedScale);
    const pos=Number(mj.pos||((item.type==="hat")?2:1));
    const mount=item.type==="hat"||pos===2?viewer.playerObject.skin.head:viewer.playerObject.skin.body;
    // These are the same model-space offsets as Pulse: pos=2 mounts to head,
    // everything else (wings, backpacks and pets) mounts to the torso.
    const isBodyMount=mount===viewer.playerObject.skin.body;
    const bodyYOffset=isBodyMount?-0.3*16:0;
    // skinview3d's body Group is already positioned at the torso anchor.
    // Do not add another +6px here: that pushed wings/backpacks up toward the head.
    // Pulse pets are authored slightly outside the player. Keep them close enough
    // to read as a companion in the narrow launcher preview instead of a detached prop.
    const mountX=(Number(mj.x||0))*(item.type==="pet"?0.68:1);
    root.position.set(
      mountX*16,
      Number(mj.y||0)*16+Number(mj.previewY||0)*16+bodyYOffset,
      -Number(mj.z||0)*16
    );
    mount.add(root);
    activeModelRig={root,texture,material,type:item.type,pet:item.type==="pet",basePosition:root.position.clone(),baseYaw:root.rotation.y,textureAnimation:mj.textureAnimation||null};
    activeModelBorn=performance.now();
  }catch(err){
    console.warn("Borsh 3D cosmetic preview failed",err);
    if(material)material.dispose();if(texture)texture.dispose();
    activeModelRig=null;
  }
}
function tick(now){
  requestAnimationFrame(tick);lookTick();animateWings(wingRig,now);
  if(petGroup){const t=now/1000,age=Math.min(1,(now-petBorn)/450),pop=age<1?1+2.2*Math.pow(age-1,3)+1.2*Math.pow(age-1,2):1;petGroup.position.set(anchor.x+Math.sin(t*.9)*.65,anchor.y+Math.sin(t*1.7)*.45,anchor.z+Math.cos(t*.9)*.65);petGroup.rotation.y=Math.sin(t*.8)*.22;petGroup.scale.setScalar(Math.max(.001,pop));}
  if(activeModelRig?.pet&&activeModelRig.basePosition){const t=now/1000;activeModelRig.root.position.y=activeModelRig.basePosition.y+Math.sin(t*1.8)*.35;activeModelRig.root.rotation.y=activeModelRig.baseYaw+Math.sin(t*.7)*.12;}
  if(activeModelRig?.textureAnimation&&activeModelRig.texture){const a=activeModelRig.textureAnimation,count=Math.max(1,Number(a.frameCount)||1),duration=Math.max(1,Number(a.frameTime)||5),frame=Math.floor(now/50/duration)%count;activeModelRig.texture.offset.y=1-(frame+1)/count;}
  if(activeModelRig?.type==="wings"&&activeModelRig.root?.userData?.wingNodes?.length){const t=now/1000;activeModelRig.root.userData.wingNodes.forEach((g,i)=>{const base=Number(g.userData.bvBaseRotationZ)||0;const target=base+Math.sin(t*3+i*Math.PI)*.06;g.rotation.z+=(target-g.rotation.z)*.025;});}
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
  hasModelCosmetic(){return !!activeModel;},
  WING_STYLES:WING_STYLES.map(s=>s.name),model(){return viewer.playerObject.skin.modelType;},
  setAnim(name){lookOn=!name||name==="idle";viewer.animation=(ANIMS[name]||ANIMS.idle)();},setSpin(on){viewer.autoRotate=!!on;},resize(w,h){if(viewer)viewer.setSize(w,h);},
  _debug(){return{anchor,box:new THREE.Box3().setFromObject(viewer.playerWrapper),model:activeModel?.name||null};}
};
window.BorshViewer=API;window.PETS=PETS;
