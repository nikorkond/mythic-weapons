// Generates the weapons' 3D models: Blockbench projects (.bbmodel), Java item models (.json),
// one pixel-art texture per weapon and isometric preview PNGs.
// Usage (from the project root): node tools/gen-models.mjs <outDir>     (outDir "." = this project)
// WARNING: overwrites blockbench/*.bbmodel, the item models and textures — edits made in Blockbench are lost.
//
// Every face of every cuboid gets its own area in the weapon's texture, at D pixels per model unit,
// painted by shade(): a material colour ramp, bevelled face edges, noise and a per-material pattern
// (wood grain, leaf vein, sparks, scratches).
import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';
import crypto from 'node:crypto';

const out = process.argv[2];
if (!out) throw new Error('outDir required');
const NS = 'mythicweapons';
const D = 2; // texture pixels per model unit

// ---------- PNG ----------
const crcTable = new Uint32Array(256).map((_, n) => {
  let c = n;
  for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1;
  return c >>> 0;
});
const crc32 = (buf) => { let c = 0xffffffff; for (const b of buf) c = crcTable[(c ^ b) & 0xff] ^ (c >>> 8); return (c ^ 0xffffffff) >>> 0; };
function chunk(type, data) {
  const len = Buffer.alloc(4); len.writeUInt32BE(data.length);
  const td = Buffer.concat([Buffer.from(type), data]);
  const crc = Buffer.alloc(4); crc.writeUInt32BE(crc32(td));
  return Buffer.concat([len, td, crc]);
}
function png(w, h, rgba) {
  const raw = Buffer.alloc((w * 4 + 1) * h);
  for (let y = 0; y < h; y++) rgba.copy(raw, y * (w * 4 + 1) + 1, y * w * 4, (y + 1) * w * 4);
  const ihdr = Buffer.alloc(13); ihdr.writeUInt32BE(w, 0); ihdr.writeUInt32BE(h, 4); ihdr[8] = 8; ihdr[9] = 6;
  return Buffer.concat([Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]),
    chunk('IHDR', ihdr), chunk('IDAT', zlib.deflateSync(raw)), chunk('IEND', Buffer.alloc(0))]);
}
const hex = (h) => [1, 3, 5].map((i) => parseInt(h.slice(i, i + 2), 16));
const mul = (c, f) => c.map((v) => Math.max(0, Math.min(255, Math.round(v * f))));

// ---------- materials: colour ramps, dark -> light ----------
const RAMP = {
  wood: ['#3b2414', '#5a3a1e', '#7d5129', '#a06a35', '#c08a4e'],
  wood_dark: ['#1c120a', '#2e1e10', '#45301b', '#5e4227', '#7a5833'],
  leaf: ['#123318', '#1f5a26', '#2f8433', '#55b443', '#97e266', '#d0f7a0'],
  red: ['#24040a', '#4e0a14', '#83121f', '#b5202b', '#e3443f', '#ff8a78'],
  leather: ['#170c0e', '#2e181b', '#47272b', '#62383d'],
  gold: ['#4a300a', '#875c17', '#c4902c', '#ecc153', '#fff0a8'],
  void: ['#0e0522', '#241050', '#43208f', '#6a3bd0', '#9a6cf2', '#d2b8ff'],
  cyan: ['#0f4249', '#218e95', '#3fd6d2', '#aefcf1'],
  steel: ['#191d26', '#2f3644', '#4a5466', '#6d798e', '#98a4b8', '#d3dbe8'],
  storm: ['#6b4c06', '#b9860f', '#eab92a', '#fff07a'],
};
// palette names used by the shapes below -> material + base step in its ramp
const MAT = {
  wood_dark: ['wood_dark', 2], wood: ['wood', 2], leaf_dark: ['leaf', 1], leaf: ['leaf', 3],
  red_dark: ['leather', 2], red: ['red', 3], red_light: ['red', 4], gold: ['gold', 2],
  void_dark: ['void', 1], void: ['void', 3], void_light: ['void', 4], cyan: ['cyan', 2],
  steel_dark: ['steel', 1], steel: ['steel', 3], steel_light: ['steel', 4], storm: ['storm', 2],
};

// ---------- weapons: cuboids in model space (y up, built vertically) ----------
// c(name, colour, from, to, rot?) rot = {axis, angle, origin}
const c = (name, color, from, to, rot) => ({ name, color, from, to, rot });
const W = {
  rootspear: [
    c('pommel', 'leaf_dark', [7.25, -9, 7.25], [8.75, -8, 8.75]),
    c('shaft', 'wood', [7.5, -8, 7.5], [8.5, 18, 8.5]),
    c('vine_1', 'leaf', [7.25, -3, 7.25], [8.75, -2, 8.75]),
    c('vine_2', 'leaf_dark', [7.25, 3, 7.25], [8.75, 4, 8.75]),
    c('vine_3', 'leaf', [7.25, 9, 7.25], [8.75, 10, 8.75]),
    c('leaf_left', 'leaf', [5, 15, 7.75], [7.5, 16, 8.25], { axis: 'z', angle: -45, origin: [7.5, 15.5, 8] }),
    c('leaf_right', 'leaf', [8.5, 13, 7.75], [11, 14, 8.25], { axis: 'z', angle: 45, origin: [8.5, 13.5, 8] }),
    c('collar', 'leaf_dark', [6.5, 17, 7.5], [9.5, 18, 8.5]),
    c('blade_base', 'leaf', [7, 18, 7.75], [9, 22, 8.25]),
    c('blade_edge_l', 'leaf_dark', [6.5, 18.5, 7.8], [7, 21, 8.2]),
    c('blade_edge_r', 'leaf_dark', [9, 18.5, 7.8], [9.5, 21, 8.2]),
    c('blade_tip', 'leaf', [7.5, 22, 7.75], [8.5, 25, 8.25]),
  ],
  crimson_cleaver: [
    c('pommel', 'gold', [7.25, -7, 7.25], [8.75, -6, 8.75]),
    c('grip', 'red_dark', [7.5, -6, 7.5], [8.5, 3, 8.5]),
    c('guard', 'gold', [5, 3, 7], [11, 4, 9]),
    c('blade', 'red', [5.5, 4, 7.75], [12, 20, 8.25]),
    c('edge', 'red_light', [12, 5, 7.8], [13, 20, 8.2]),
    c('spine', 'red_dark', [5, 4, 7.7], [5.5, 19, 8.3]),
    c('tip', 'red', [6, 20, 7.75], [11.5, 22, 8.25]),
    c('tip_edge', 'red_light', [11.5, 20, 7.8], [12.5, 21.5, 8.2]),
    c('gem', 'gold', [8, 6, 7.6], [9.5, 7.5, 8.4]),
  ],
  void_edge: [
    c('pommel', 'cyan', [7.25, -6, 7.25], [8.75, -5, 8.75]),
    c('grip', 'void_dark', [7.5, -5, 7.5], [8.5, 3, 8.5]),
    c('guard', 'void_dark', [4.5, 3, 7.25], [11.5, 4, 8.75]),
    c('guard_tip_l', 'void', [4, 4, 7.5], [5, 6, 8.5]),
    c('guard_tip_r', 'void', [11, 4, 7.5], [12, 6, 8.5]),
    c('guard_gem', 'cyan', [7.5, 3, 7.1], [8.5, 4, 8.9]),
    c('blade', 'void', [7, 4, 7.75], [9, 21, 8.25]),
    c('fuller', 'void_light', [7.75, 4.5, 7.7], [8.25, 20, 8.3]),
    c('tip', 'void', [7.5, 21, 7.75], [8.5, 23, 8.25]),
  ],
  storm_hammer: [
    c('pommel', 'steel_dark', [7.25, -9, 7.25], [8.75, -8, 8.75]),
    c('handle', 'wood_dark', [7.5, -8, 7.5], [8.5, 12, 8.5]),
    c('wrap_1', 'storm', [7.25, -5, 7.25], [8.75, -4, 8.75]),
    c('wrap_2', 'storm', [7.25, -1, 7.25], [8.75, 0, 8.75]),
    c('head', 'steel', [3, 12, 5], [13, 18, 11]),
    c('cap_left', 'steel_dark', [2.5, 12.5, 5.5], [3, 17.5, 10.5]),
    c('cap_right', 'steel_dark', [13, 12.5, 5.5], [13.5, 17.5, 10.5]),
    c('band', 'steel_light', [3, 14.5, 4.9], [13, 15.5, 11.1]),
    c('rune_front', 'storm', [7, 13, 4.8], [9, 17, 4.9]),
    c('rune_back', 'storm', [7, 13, 11.1], [9, 17, 11.2]),
    c('top', 'steel_dark', [7, 18, 7], [9, 19, 9]),
  ],
};

const DISPLAY = {
  thirdperson_righthand: { rotation: [0, -90, 0], translation: [0, 4, 0.5], scale: [0.85, 0.85, 0.85] },
  thirdperson_lefthand: { rotation: [0, 90, 0], translation: [0, 4, 0.5], scale: [0.85, 0.85, 0.85] },
  firstperson_righthand: { rotation: [0, -90, 25], translation: [1.13, 3.2, 1.13], scale: [0.68, 0.68, 0.68] },
  firstperson_lefthand: { rotation: [0, 90, -25], translation: [1.13, 3.2, 1.13], scale: [0.68, 0.68, 0.68] },
  ground: { rotation: [0, 0, 0], translation: [0, 2, 0], scale: [0.4, 0.4, 0.4] },
  gui: { rotation: [0, 0, -45], translation: [-1, -1, 0], scale: [0.48, 0.48, 0.48] },
  fixed: { rotation: [0, 0, -45], translation: [0, 0, 0], scale: [0.6, 0.6, 0.6] },
};
const FACES = ['north', 'east', 'south', 'west', 'up', 'down'];

// ---------- faces: origin = texture's top-left corner, u = texture right, v = texture down (Minecraft UV convention) ----------
function faceGeom(p, f) {
  const [ax, ay, az] = p.from, [bx, by, bz] = p.to, dx = bx - ax, dy = by - ay, dz = bz - az;
  return {
    north: { o: [bx, by, az], u: [-dx, 0, 0], v: [0, -dy, 0] },
    south: { o: [ax, by, bz], u: [dx, 0, 0], v: [0, -dy, 0] },
    east: { o: [bx, by, bz], u: [0, 0, -dz], v: [0, -dy, 0] },
    west: { o: [ax, by, az], u: [0, 0, dz], v: [0, -dy, 0] },
    up: { o: [ax, by, az], u: [dx, 0, 0], v: [0, 0, dz] },
    down: { o: [ax, ay, bz], u: [dx, 0, 0], v: [0, 0, -dz] },
  }[f];
}
const len = (v) => Math.hypot(...v);
const px = (units) => Math.max(1, Math.round(units * D));

// ---------- painting ----------
function hash(...n) {
  let h = 2166136261;
  for (const v of n) { h ^= Math.round(v * 64) | 0; h = Math.imul(h, 16777619); h ^= h >>> 13; }
  return ((h >>> 0) % 10007) / 10007;
}
/** Colour of one texture pixel. part: the cuboid; g: face geometry; (i, j): pixel in a w x h face. */
function shade(part, g, i, j, w, h) {
  const [mat, base] = MAT[part.color];
  const ramp = RAMP[mat];
  const s = (i + 0.5) / w, t = (j + 0.5) / h;
  const pos = [0, 1, 2].map((k) => g.o[k] + g.u[k] * s + g.v[k] * t);
  const q = pos.map((v) => Math.floor(v * D)); // pixel-grid position, shared by touching faces
  const size = part.to.map((v, k) => v - part.from[k]);
  const longAxis = size.indexOf(Math.max(...size));
  const across = [0, 1, 2].filter((k) => k !== longAxis);
  let step = base;

  // bevel: lit top/left edge, shaded bottom/right edge (only on faces big enough to show it)
  if (w >= 3 && h >= 3) {
    if (j === 0 || i === 0) step += 1;
    else if (j === h - 1 || i === w - 1) step -= 1;
    else if (w >= 10 && h >= 10 && (j === 1 || i === 1)) step += 1; // second bevel ring on big faces
  } else if (h >= 4 && w <= 2) {
    if (j === 0) step += 1; else if (j === h - 1) step -= 1;
  }
  // noise
  const n = hash(q[0], q[1], q[2], 7);
  if (n < 0.05) step -= 1; else if (n > 0.96) step += 1;
  // blades: darker at the spine (low x), brighter towards the cutting edge (high x)
  if ((mat === 'red' || mat === 'void') && size[0] >= 2) {
    const tx = (pos[0] - part.from[0]) / size[0];
    step += Math.round((tx - 0.45) * 1.8);
  }

  // per-material patterns
  const along = q[longAxis];
  if (mat === 'wood' || mat === 'wood_dark') {
    const col = q[across[0]] * 31 + q[across[1]];
    if (hash(col, Math.floor(along / 3), 1) < 0.3) step -= 1; // grain streaks
    if (hash(col, along, 2) > 0.96) step -= 2; // knots
  }
  if (mat === 'leaf' && size[longAxis] >= 2) {
    const mid = (part.from[across[0]] + part.to[across[0]]) / 2;
    if (Math.abs(pos[across[0]] - mid) < 0.5 / D + 0.01 && longAxis === 1) step += 1; // vein
  }
  if (mat === 'void' && hash(q[0], q[1], q[2], 3) > 0.955) return hex(RAMP.cyan[3]); // sparks
  if (mat === 'steel' && w >= 6 && h >= 6 && (i + j) % 7 === 0 && hash(q[0], q[1], q[2], 5) > 0.7) step += 1; // scratches
  if (mat === 'leather' && Math.abs(along % 3) === 0) step -= 1; // wrap
  if (mat === 'storm' || mat === 'cyan' || mat === 'gold') {
    if (w >= 3 && h >= 3 && i > 0 && j > 0 && i < w - 1 && j < h - 1 && (i + j) % 4 === 1) step += 1; // glint
  }
  return hex(ramp[Math.max(0, Math.min(ramp.length - 1, step))]);
}

// ---------- texture atlas: shelf-pack all faces of a weapon ----------
function buildTexture(parts) {
  const rects = [];
  for (const part of parts) for (const f of FACES) {
    const g = faceGeom(part, f);
    rects.push({ part, f, g, w: px(len(g.u)), h: px(len(g.v)) });
  }
  const order = rects.slice().sort((a, b) => b.h - a.h || b.w - a.w);
  for (let T = 16; ; T *= 2) {
    let x = 0, y = 0, rowH = 0, fits = true;
    for (const r of order) {
      if (x + r.w > T) { x = 0; y += rowH; rowH = 0; }
      if (r.w > T || y + r.h > T) { fits = false; break; }
      r.x = x; r.y = y; x += r.w; rowH = Math.max(rowH, r.h);
    }
    if (!fits) continue;
    const img = Buffer.alloc(T * T * 4);
    for (const r of rects) {
      r.pixels = [];
      for (let j = 0; j < r.h; j++) for (let i = 0; i < r.w; i++) {
        const col = shade(r.part, r.g, i, j, r.w, r.h);
        r.pixels.push(col);
        const o = ((r.y + j) * T + r.x + i) * 4;
        img[o] = col[0]; img[o + 1] = col[1]; img[o + 2] = col[2]; img[o + 3] = 255;
      }
    }
    return { T, rects, png: png(T, T, img) };
  }
}

// ---------- writers ----------
const dirs = {
  bb: path.join(out, 'blockbench'),
  model: path.join(out, 'src', 'main', 'resources', 'assets', NS, 'models', 'item'),
  tex: path.join(out, 'src', 'main', 'resources', 'assets', NS, 'textures', 'item'),
  prev: path.join(out, 'preview'),
};
Object.values(dirs).forEach((d) => fs.mkdirSync(d, { recursive: true }));
const previews = [];

for (const [id, parts] of Object.entries(W)) {
  const atlas = buildTexture(parts);
  const { T } = atlas;
  const rectOf = (part, f) => atlas.rects.find((r) => r.part === part && r.f === f);
  fs.writeFileSync(path.join(dirs.tex, `${id}.png`), atlas.png);

  const javaModel = {
    credit: 'Mythic Weapons (generated by tools/gen-models.mjs, edit in Blockbench)',
    texture_size: [T, T],
    textures: { 0: `${NS}:item/${id}`, particle: `${NS}:item/${id}` },
    elements: parts.map((p) => ({
      name: p.name, from: p.from, to: p.to,
      ...(p.rot ? { rotation: { angle: p.rot.angle, axis: p.rot.axis, origin: p.rot.origin } } : {}),
      faces: Object.fromEntries(FACES.map((f) => {
        const r = rectOf(p, f), k = 16 / T;
        return [f, { uv: [r.x * k, r.y * k, (r.x + r.w) * k, (r.y + r.h) * k], texture: '#0' }];
      })),
    })),
    display: DISPLAY,
  };
  fs.writeFileSync(path.join(dirs.model, `${id}.json`), JSON.stringify(javaModel, null, 2));

  const elements = parts.map((p, n) => ({
    name: p.name, box_uv: false, rescale: false, locked: false, render_order: 'default', allow_mirror_modeling: true,
    from: p.from, to: p.to, autouv: 0, color: n % 8,
    ...(p.rot ? { rotation: [0, 0, 0].map((_, i) => (['x', 'y', 'z'][i] === p.rot.axis ? p.rot.angle : 0)), origin: p.rot.origin } : { origin: [8, 8, 8] }),
    faces: Object.fromEntries(FACES.map((f) => {
      const r = rectOf(p, f);
      return [f, { uv: [r.x, r.y, r.x + r.w, r.y + r.h], texture: 0 }];
    })),
    type: 'cube', uuid: crypto.randomUUID(),
  }));
  const bb = {
    meta: { format_version: '4.10', model_format: 'java_block', box_uv: false },
    name: id, parent: '', ambientocclusion: true, front_gui_light: false, visible_box: [1, 1, 0],
    variable_placeholders: '', variable_placeholder_buttons: [],
    unhandled_root_fields: {},
    resolution: { width: T, height: T },
    elements,
    outliner: elements.map((e) => e.uuid),
    textures: [{
      path: '', name: `${id}.png`, folder: 'item', namespace: NS, id: '0', group: '', width: T, height: T, uv_width: T, uv_height: T,
      particle: true, use_as_default: false, layers_enabled: false, sync_to_project: '', render_mode: 'default', render_sides: 'auto',
      frame_time: 1, frame_order_type: 'loop', frame_order: '', frame_interpolate: false, visible: true, internal: true, saved: true,
      uuid: crypto.randomUUID(), relative_path: `../src/main/resources/assets/${NS}/textures/item/${id}.png`,
      source: `data:image/png;base64,${atlas.png.toString('base64')}`,
    }],
    display: DISPLAY,
  };
  fs.writeFileSync(path.join(dirs.bb, `${id}.bbmodel`), JSON.stringify(bb));

  const prev = renderPreview(parts, atlas);
  fs.writeFileSync(path.join(dirs.prev, `${id}.png`), png(prev.S, prev.S, prev.img));
  previews.push(prev);
}

// all previews side by side, for a quick look
{
  const S = previews[0].S, sheetW = S * previews.length, sheet = Buffer.alloc(sheetW * S * 4);
  previews.forEach(({ img }, n) => {
    for (let y = 0; y < S; y++) img.copy(sheet, (y * sheetW + n * S) * 4, y * S * 4, (y + 1) * S * 4);
  });
  fs.writeFileSync(path.join(dirs.prev, 'all.png'), png(sheetW, S, sheet));
}

// ---------- isometric software preview: textured faces, z-buffer ----------
function renderPreview(parts, atlas) {
  const S = 512, scale = 15;
  const img = Buffer.alloc(S * S * 4), zbuf = new Float32Array(S * S).fill(-Infinity);
  for (let i = 0; i < S * S; i++) { img[i * 4] = 34; img[i * 4 + 1] = 32; img[i * 4 + 2] = 41; img[i * 4 + 3] = 255; }
  const rotPt = (p, r) => {
    if (!r) return p;
    const a = (r.angle * Math.PI) / 180, [ox, oy, oz] = r.origin;
    let [x, y, z] = [p[0] - ox, p[1] - oy, p[2] - oz];
    if (r.axis === 'z') [x, y] = [x * Math.cos(a) - y * Math.sin(a), x * Math.sin(a) + y * Math.cos(a)];
    if (r.axis === 'y') [x, z] = [x * Math.cos(a) + z * Math.sin(a), -x * Math.sin(a) + z * Math.cos(a)];
    if (r.axis === 'x') [y, z] = [y * Math.cos(a) - z * Math.sin(a), y * Math.sin(a) + z * Math.cos(a)];
    return [x + ox, y + oy, z + oz];
  };
  // view: rotate around y by 35°, then x by 20°; weapon tilted 45° (gui-like) around view z
  const ya = (35 * Math.PI) / 180, xa = (20 * Math.PI) / 180, za = (-45 * Math.PI) / 180;
  const view = ([x, y, z]) => {
    x -= 8; y -= 7; z -= 8;
    [x, z] = [x * Math.cos(ya) + z * Math.sin(ya), -x * Math.sin(ya) + z * Math.cos(ya)];
    [y, z] = [y * Math.cos(xa) - z * Math.sin(xa), y * Math.sin(xa) + z * Math.cos(xa)];
    [x, y] = [x * Math.cos(za) - y * Math.sin(za), x * Math.sin(za) + y * Math.cos(za)];
    return [S / 2 + x * scale, S / 2 - y * scale, z];
  };
  const light = { north: 0.8, south: 0.8, east: 0.62, west: 0.62, up: 1.0, down: 0.5 };
  for (const r of atlas.rects) {
    const { o, u, v } = r.g;
    const P = (pt) => view(rotPt(pt, r.part.rot));
    const p0 = P(o), pu = P(o.map((k, i) => k + u[i])), pv = P(o.map((k, i) => k + v[i]));
    const ux = pu[0] - p0[0], uy = pu[1] - p0[1], vx = pv[0] - p0[0], vy = pv[1] - p0[1];
    const det = ux * vy - uy * vx;
    if (Math.abs(det) < 1e-6) continue;
    const xs = [p0[0], pu[0], pv[0], pu[0] + vx], ys = [p0[1], pu[1], pv[1], pu[1] + vy];
    const x0 = Math.max(0, Math.floor(Math.min(...xs))), x1 = Math.min(S - 1, Math.ceil(Math.max(...xs)));
    const y0 = Math.max(0, Math.floor(Math.min(...ys))), y1 = Math.min(S - 1, Math.ceil(Math.max(...ys)));
    for (let y = y0; y <= y1; y++) for (let x = x0; x <= x1; x++) {
      const dx = x + 0.5 - p0[0], dy = y + 0.5 - p0[1];
      const s = (dx * vy - dy * vx) / det, t = (ux * dy - uy * dx) / det;
      if (s < 0 || s >= 1 || t < 0 || t >= 1) continue;
      const z = p0[2] + s * (pu[2] - p0[2]) + t * (pv[2] - p0[2]);
      if (z <= zbuf[y * S + x]) continue;
      zbuf[y * S + x] = z;
      const col = mul(r.pixels[Math.floor(t * r.h) * r.w + Math.floor(s * r.w)], light[r.f]);
      const k = (y * S + x) * 4;
      img[k] = col[0]; img[k + 1] = col[1]; img[k + 2] = col[2];
    }
  }
  return { S, img };
}
console.log('ok', Object.keys(W).join(', '));
