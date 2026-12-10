// Generates the weapon altars: one block per weapon, a stepped stone pedestal; the materials only hint at the weapon.
// Writes per altar: textures/block/<id>_altar_{side,top,bottom}.png, models/block/<id>_altar.json,
// models/item/<id>_altar.json, blockstates/<id>_altar.json, and preview/altars.png (isometric preview).
// Usage (from the project root): node tools/gen-altars.mjs <outDir>     (outDir "." = this project)
import fs from 'node:fs';
import path from 'node:path';
import { png, hex } from './png.mjs';

const out = process.argv[2];
if (!out) throw new Error('outDir required');
const NS = 'mythicweapons';
const ASSETS = path.join(out, 'src/main/resources/assets', NS);
const mk = (...p) => { const d = path.join(...p); fs.mkdirSync(d, { recursive: true }); return d; };
const dirs = {
  tex: mk(ASSETS, 'textures/block'), block: mk(ASSETS, 'models/block'), item: mk(ASSETS, 'models/item'),
  state: mk(ASSETS, 'blockstates'), prev: mk(out, 'preview'),
};

// ---------- colour ramps, dark -> light ----------
const R = {
  stone: ['#2a2b2e', '#3d3f43', '#55585c', '#6f7276', '#8b8e91'],
  moss: ['#1d3313', '#2e4f1c', '#46702a', '#5f8f37', '#7fae4a'],
  wood: ['#2e1e10', '#45301b', '#5e4227', '#7a5833', '#946d40'],
  leaf: ['#1f5a26', '#2f8433', '#55b443', '#97e266', '#d0f7a0'],
  black: ['#120f12', '#1d181d', '#2a232a', '#393039', '#4a3f48'],
  redbrick: ['#24040a', '#3e0a12', '#5c1019', '#7a1820', '#962229'],
  gold: ['#4a300a', '#875c17', '#c4902c', '#ecc153', '#fff0a8'],
  blood: ['#83121f', '#b5202b', '#e3443f', '#ff8a78', '#ffd0c4'],
  obsidian: ['#08040f', '#110922', '#1c1036', '#2a1a4c', '#3b2766'],
  void: ['#241050', '#43208f', '#6a3bd0', '#9a6cf2', '#d2b8ff'],
  cyan: ['#0f4249', '#218e95', '#3fd6d2', '#aefcf1', '#e6fffb'],
  slate: ['#1d2129', '#2b303b', '#3b4250', '#4e5666', '#646d7e'],
  steel: ['#2f3644', '#4a5466', '#6d798e', '#98a4b8', '#d3dbe8'],
  storm: ['#6b4c06', '#b9860f', '#eab92a', '#fff07a', '#fffbd0'],
  // muted ramps for the subtle look: each altar only hints at its weapon
  mossdim: ['#2e4f1c', '#3d6326', '#4f7a31', '#62903d', '#78a64b'],
  blackpolished: ['#1a1619', '#262026', '#332b33', '#433843', '#544754'],
  reddim: ['#3e0a12', '#5a121a', '#7a1c22', '#93282b', '#a83a36'],
  obsidianlight: ['#140b26', '#1f1338', '#2c1d4a', '#3a285c', '#4a346e'],
  voiddim: ['#2a1a4c', '#3b2766', '#4e3580', '#614499', '#7656ad'],
  patina: ['#1f4a43', '#2b5e55', '#3a7468', '#4c8a7c', '#62a090'],
  copper: ['#5a3220', '#7a4428', '#955634', '#ad6a42', '#c07f55'],
};

// ---------- the sigil on the top plate: the same plain circle on every altar (12 x 12, '#' = inlay) ----------
const SIGIL = [
  '....####....',
  '..##....##..',
  '.#........#.',
  '.#...##...#.',
  '#...#..#...#',
  '#..#....#..#',
  '#..#....#..#',
  '#...#..#...#',
  '.#...##...#.',
  '.#........#.',
  '..##....##..',
  '....####....',
];

// base: outer stone; trim: the step and the top plate's rim; column: the pillar; rune: glowing ramp
// Themed but quiet: stone that only hints at the weapon (moss, red veins, purple specks, copper and patina).
const ALTARS = {
  rootspear: { base: 'stone', patch: 'mossdim', trim: 'stone', column: 'stone', rune: 'mossdim' },
  crimson_cleaver: { base: 'black', patch: 'reddim', trim: 'blackpolished', column: 'black', rune: 'reddim' },
  void_edge: { base: 'obsidian', patch: 'obsidianlight', trim: 'obsidianlight', column: 'obsidian', rune: 'voiddim' },
  storm_hammer: { base: 'slate', patch: 'patina', trim: 'copper', column: 'slate', rune: 'patina' },
};

// ---------- the pedestal: cuboids (from, to) and which part of the side texture they show ----------
const ELEMENTS = [
  { name: 'base', from: [0, 0, 0], to: [16, 4, 16] },
  { name: 'step', from: [2, 4, 2], to: [14, 6, 14] },
  { name: 'column', from: [4, 6, 4], to: [12, 11, 12] },
  { name: 'top', from: [1, 11, 1], to: [15, 14, 15] },
];
const partAt = (v) => (v >= 12 ? 'base' : v >= 10 ? 'step' : v >= 5 ? 'column' : 'top'); // side texture row -> part

function hash(...n) {
  let h = 2166136261;
  for (const v of n) { h ^= v | 0; h = Math.imul(h, 16777619); h ^= h >>> 13; }
  return ((h >>> 0) % 10007) / 10007;
}
const pick = (ramp, step) => hex(R[ramp][Math.max(0, Math.min(R[ramp].length - 1, step))]);
const noise = (seed, u, v) => { const n = hash(u, v, seed); return n < 0.08 ? -1 : n > 0.93 ? 1 : 0; };

/**
 * Masonry in the top plate's material (so the base matches the top): square blocks TILE px wide with dark 1 px joints. Each block has its own shade, a lit top-left
 * edge and a shaded bottom-right edge, and some blocks are overgrown/veined with the altar's patch colour.
 * (bu, bv) = block index, (iu, iv) = pixel inside the block. Returns [ramp, step].
 */
const TILE = 4;
function masonry(a, u, v, seed) {
  const bu = Math.floor(u / TILE), bv = Math.floor(v / TILE), iu = u % TILE, iv = v % TILE;
  if (iu === TILE - 1 || iv === TILE - 1) return [a.trim, 0]; // joint
  const h = hash(bu, bv, seed);
  let step = h < 0.25 ? 1 : h > 0.75 ? 3 : 2;
  if (iu === 0 && iv === 0) step += 1; // lit corner
  else if (iu === TILE - 2 && iv === TILE - 2) step -= 1; // shaded corner
  if (hash(bu, bv, seed + 1) > 0.7 && hash(u, v, seed + 2) > 0.45) return [a.patch, 1 + noise(seed + 3, u, v)];
  return [a.trim, step];
}

/** Side texture: rows show the base, step, column and the top plate's edge, each with its own material. */
function sideTexture(id, a) {
  const img = Buffer.alloc(16 * 16 * 4);
  for (let v = 0; v < 16; v++) for (let u = 0; u < 16; u++) {
    const part = partAt(v);
    let ramp, step;
    if (part === 'base') { // one course of square blocks
      [ramp, step] = masonry(a, u, v, 1);
    } else if (part === 'step') { // a band of slabs with seams
      ramp = a.trim; step = v === 10 ? 3 : 2;
      if (u % 4 === 3) step = 1;
    } else if (part === 'column') { // pillar with a vertical glowing rune line in the middle
      ramp = a.column; step = 2 + noise(2, u, v);
      if (u === 4 || u === 11) step -= 1;
      if (u === 5) step += 1;
      if ((u === 7 || u === 8) && v >= 6 && v <= 8) { ramp = a.rune; step = v === 7 ? 2 : 1; }
    } else { // top plate's edge
      ramp = a.trim; step = v === 2 ? 3 : v === 4 ? 1 : 2;
      if (u % 4 === 1 && v === 3) { ramp = a.rune; step = 1; }
    }
    if (v < 2) { ramp = a.base; step = 2; } // unused rows
    img.set([...pick(ramp, step), 255], (v * 16 + u) * 4);
  }
  return img;
}

/** Top texture: the plate's rim, a dark inlay and the weapon's rune in the middle. */
function topTexture(id, a) {
  const img = Buffer.alloc(16 * 16 * 4);
  for (let v = 0; v < 16; v++) for (let u = 0; u < 16; u++) {
    let ramp = a.base, step = 1 + noise(3, u, v);
    const edge = Math.min(u, v, 15 - u, 15 - v);
    if (edge <= 1) { ramp = a.trim; step = edge === 1 ? 3 : 2; } // rim (plate spans 1..15)
    else if (edge === 2) { ramp = a.trim; step = 1; }
    if (SIGIL[v - 2]?.[u - 2] === '#') { ramp = a.rune; step = 2; }
    img.set([...pick(ramp, step), 255], (v * 16 + u) * 4);
  }
  return img;
}

function bottomTexture(id, a) {
  const img = Buffer.alloc(16 * 16 * 4);
  for (let v = 0; v < 16; v++) for (let u = 0; u < 16; u++) {
    const [ramp, step] = masonry(a, u, v, 4);
    img.set([...pick(ramp, step), 255], (v * 16 + u) * 4);
  }
  return img;
}

// ---------- faces (shared by the model writer and the preview) ----------
// o = texture's top-left corner in model space, u / v = texture right / down; uv = the face's area in the texture
function faces(e) {
  const [x0, y0, z0] = e.from, [x1, y1, z1] = e.to, dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
  const sideUv = (a0, a1) => [a0, 16 - y1, a1, 16 - y0];
  return {
    north: { o: [x1, y1, z0], u: [-dx, 0, 0], v: [0, -dy, 0], uv: sideUv(16 - x1, 16 - x0), tex: 'side' },
    south: { o: [x0, y1, z1], u: [dx, 0, 0], v: [0, -dy, 0], uv: sideUv(x0, x1), tex: 'side' },
    west: { o: [x0, y1, z0], u: [0, 0, dz], v: [0, -dy, 0], uv: sideUv(z0, z1), tex: 'side' },
    east: { o: [x1, y1, z1], u: [0, 0, -dz], v: [0, -dy, 0], uv: sideUv(16 - z1, 16 - z0), tex: 'side' },
    up: { o: [x0, y1, z0], u: [dx, 0, 0], v: [0, 0, dz], uv: [x0, z0, x1, z1], tex: e.name === 'top' ? 'top' : 'bottom' },
    down: { o: [x0, y0, z1], u: [dx, 0, 0], v: [0, 0, -dz], uv: [x0, 16 - z1, x1, 16 - z0], tex: 'bottom' },
  };
}

const previews = [];
for (const [id, a] of Object.entries(ALTARS)) {
  const name = `${id}_altar`;
  const tex = { side: sideTexture(id, a), top: topTexture(id, a), bottom: bottomTexture(id, a) };
  for (const [k, img] of Object.entries(tex)) fs.writeFileSync(path.join(dirs.tex, `${name}_${k}.png`), png(16, 16, img));

  const model = {
    parent: 'block/block',
    textures: {
      particle: `${NS}:block/${name}_side`, side: `${NS}:block/${name}_side`,
      top: `${NS}:block/${name}_top`, bottom: `${NS}:block/${name}_bottom`,
    },
    elements: ELEMENTS.map((e) => ({
      name: e.name, from: e.from, to: e.to,
      faces: Object.fromEntries(Object.entries(faces(e)).map(([f, g]) => {
        const face = { uv: g.uv, texture: `#${g.tex}` };
        if (f === 'down' && e.name === 'base') face.cullface = 'down';
        if (e.name === 'base' && f !== 'up' && f !== 'down') face.cullface = f;
        return [f, face];
      })),
    })),
  };
  fs.writeFileSync(path.join(dirs.block, `${name}.json`), JSON.stringify(model, null, 2) + '\n');
  fs.writeFileSync(path.join(dirs.item, `${name}.json`), JSON.stringify({ parent: `${NS}:block/${name}` }, null, 2) + '\n');
  fs.writeFileSync(path.join(dirs.state, `${name}.json`),
    JSON.stringify({ variants: { '': { model: `${NS}:block/${name}` } } }, null, 2) + '\n');
  previews.push(render(tex));
}

// all previews side by side
{
  const S = previews[0].S, W = S * previews.length, sheet = Buffer.alloc(W * S * 4);
  previews.forEach(({ img }, n) => {
    for (let y = 0; y < S; y++) img.copy(sheet, (y * W + n * S) * 4, y * S * 4, (y + 1) * S * 4);
  });
  fs.writeFileSync(path.join(dirs.prev, 'altars.png'), png(W, S, sheet));
}

// ---------- isometric preview: textured faces, z-buffer ----------
function render(tex) {
  const S = 384, scale = 15;
  const img = Buffer.alloc(S * S * 4), zbuf = new Float32Array(S * S).fill(-Infinity);
  for (let i = 0; i < S * S; i++) img.set([34, 32, 41, 255], i * 4);
  const ya = (-135 * Math.PI) / 180, xa = (30 * Math.PI) / 180; // looking at the north-west corner from above
  const view = ([x, y, z]) => {
    x -= 8; y -= 7; z -= 8;
    [x, z] = [x * Math.cos(ya) + z * Math.sin(ya), -x * Math.sin(ya) + z * Math.cos(ya)];
    [y, z] = [y * Math.cos(xa) - z * Math.sin(xa), y * Math.sin(xa) + z * Math.cos(xa)];
    return [S / 2 + x * scale, S / 2 - y * scale, z];
  };
  const light = { north: 0.8, south: 0.8, east: 0.62, west: 0.62, up: 1.0, down: 0.5 };
  for (const e of ELEMENTS) for (const [f, g] of Object.entries(faces(e))) {
    const p0 = view(g.o), pu = view(g.o.map((k, i) => k + g.u[i])), pv = view(g.o.map((k, i) => k + g.v[i]));
    const ux = pu[0] - p0[0], uy = pu[1] - p0[1], vx = pv[0] - p0[0], vy = pv[1] - p0[1];
    const det = ux * vy - uy * vx;
    if (Math.abs(det) < 1e-6) continue;
    const xs = [p0[0], pu[0], pv[0], pu[0] + vx], ys = [p0[1], pu[1], pv[1], pu[1] + vy];
    const x0 = Math.max(0, Math.floor(Math.min(...xs))), x1 = Math.min(S - 1, Math.ceil(Math.max(...xs)));
    const y0 = Math.max(0, Math.floor(Math.min(...ys))), y1 = Math.min(S - 1, Math.ceil(Math.max(...ys)));
    const [a0, b0, a1, b1] = g.uv, t = tex[g.tex];
    for (let y = y0; y <= y1; y++) for (let x = x0; x <= x1; x++) {
      const dx = x + 0.5 - p0[0], dy = y + 0.5 - p0[1];
      const s = (dx * vy - dy * vx) / det, w = (ux * dy - uy * dx) / det;
      if (s < 0 || s >= 1 || w < 0 || w >= 1) continue;
      const z = p0[2] + s * (pu[2] - p0[2]) + w * (pv[2] - p0[2]);
      if (z <= zbuf[y * S + x]) continue;
      zbuf[y * S + x] = z;
      const tu = Math.min(15, Math.floor(a0 + s * (a1 - a0))), tv = Math.min(15, Math.floor(b0 + w * (b1 - b0)));
      const k = (tv * 16 + tu) * 4;
      img.set([0, 1, 2].map((c) => Math.round(t[k + c] * light[f])), (y * S + x) * 4);
    }
  }
  return { S, img };
}
console.log('ok', Object.keys(ALTARS).join(', '));
