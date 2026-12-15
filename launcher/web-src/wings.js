import * as THREE from "three";

// Воксельные 3D-крылья (пиксель-арт, 2 слоя, тёмная обводка). Стили: Алые, Ангел, Тёмные.
export const WING_STYLES = [
  { name: "Алые",   c: [0xff2b3d, 0xffffff, 0xff2b3d], cov: [0xd41426, 0xf4f4f8], line: 0x2a0709, glow: 0xff3b4a },
  { name: "Ангел",  c: [0xffe29a, 0xffffff, 0xf2f2f8], cov: [0xffd479, 0xffffff], line: 0x6b5320, glow: 0xffe9b0 },
  { name: "Тёмные", c: [0x4a1c20, 0x2a1517, 0xff2b3d], cov: [0x1b0d0f, 0x3a1a1d], line: 0x0a0405, glow: 0xff3b4a },
];
const ROOT = { x: 0, y: 17 }, W = 30, H = 34, D2R = Math.PI / 180;

function raster(n, aTop, aBot, lenMax, lenMin, colors, peakA, rad) {
  const g = Array.from({ length: H }, () => Array(W).fill(null));
  for (let i = 0; i < n; i++) {
    const t = i / (n - 1), a = (aTop + (aBot - aTop) * t) * D2R;
    const peak = Math.cos(((aTop + (aBot - aTop) * t) - peakA) / 75 * Math.PI / 2);
    const L = lenMin + (lenMax - lenMin) * Math.max(0, peak);
    const dx = Math.cos(a), dy = -Math.sin(a);
    for (let s = 0; s <= L; s += 0.4) {
      const x = ROOT.x + dx * s, y = ROOT.y + dy * s, f = s / L;
      const col = f < 0.42 ? colors[0] : f < 0.82 ? colors[1] : colors[2 % colors.length];
      for (let oy = -2; oy <= 2; oy++) for (let ox = -2; ox <= 2; ox++) {
        const cx = Math.round(x) + ox, cy = Math.round(y) + oy;
        if (cx < 0 || cx >= W || cy < 0 || cy >= H) continue;
        if (Math.hypot(cx - x, cy - y) <= rad) g[cy][cx] = col;
      }
    }
  }
  return g;
}
function outline(g, line) {
  const o = g.map(r => r.slice());
  for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) if (g[y][x] == null) {
    if ((y > 0 && g[y - 1][x] != null) || (y < H - 1 && g[y + 1][x] != null) || (x > 0 && g[y][x - 1] != null) || (x < W - 1 && g[y][x + 1] != null)) o[y][x] = line;
  }
  return o;
}
const box = new THREE.BoxGeometry(1, 1, 1);
function layerMesh(grid, z, glow) {
  const cells = [];
  grid.forEach((row, y) => row.forEach((c, x) => { if (c != null) cells.push([x, y, c]); }));
  const mat = new THREE.MeshLambertMaterial({ emissive: new THREE.Color(0x2a2a2a) });
  const m = new THREE.InstancedMesh(box, mat, cells.length), d = new THREE.Object3D(), col = new THREE.Color();
  cells.forEach(([x, y, c], i) => {
    d.position.set(x - ROOT.x, ROOT.y - y, z); d.updateMatrix(); m.setMatrixAt(i, d.matrix);
    m.setColorAt(i, col.set(c));
  });
  m.instanceMatrix.needsUpdate = true; if (m.instanceColor) m.instanceColor.needsUpdate = true;
  return m;
}
function buildWing(style) {
  const wing = new THREE.Group();
  // длинные маховые перья (задний слой) + кроющие (передний слой, ближе к зрителю сзади)
  const main = outline(raster(8, 84, -20, 26, 14, style.c, 40, 1.7), style.line);
  const cov = outline(raster(5, 86, 14, 15, 9, style.cov, 55, 1.5), style.line);
  wing.add(layerMesh(main, 0, style.glow));
  wing.add(layerMesh(cov, -1, style.glow));
  return wing;
}
export function createWings(styleIdx) {
  const style = WING_STYLES[styleIdx] || WING_STYLES[0];
  const rig = new THREE.Group(), R = buildWing(style), L = buildWing(style);
  R.position.x = 1.2; L.position.x = -1.2; L.scale.x = -1;
  rig.add(R, L);
  rig.userData = { R, L, born: performance.now() };
  rig.position.set(0, -2.6, -2.9);
  return rig;
}
export function animateWings(rig, now) {
  if (!rig) return;
  const { R, L, born } = rig.userData, t = now / 1000;
  const age = Math.min(1, (now - born) / 550), e = age < 1 ? 1 + 2.2 * Math.pow(age - 1, 3) + 1.2 * Math.pow(age - 1, 2) : 1;
  const flap = Math.sin(t * 2.1) * 0.09 + Math.sin(t * 4.6) * 0.015;
  R.rotation.y = L.rotation.y = 0.38 + flap;
  R.rotation.z = -0.1 + Math.sin(t * 1.3) * 0.025; L.rotation.z = -R.rotation.z;
  rig.position.y = -2.6 + Math.sin(t * 1.5) * 0.25;
  rig.scale.setScalar(Math.max(0.001, e) * 0.86);
}
