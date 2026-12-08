// Generates Blockbench (.bbmodel) + Java item models (.json) + palette texture + isometric preview PNGs.
// Usage (from the project root): node tools/gen-models.mjs .
// WARNING: overwrites blockbench/*.bbmodel and the item models — edits made in Blockbench are lost.
import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';
import crypto from 'node:crypto';

const out = process.argv[2];
if (!out) throw new Error('outDir required');
const NS = 'mythicweapons';

// ---------- PNG ----------
const crcTable = new Uint32Array(256).map((_, n) => {
  let c = n;
  for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1;
  return c >>> 0;
});
function crc32(buf) {
  let c = 0xffffffff;
  for (const b of buf) c = crcTable[(c ^ b) & 0xff] ^ (c >>> 8);
  return (c ^ 0xffffffff) >>> 0;
}
function chunk(type, data) {
  const len = Buffer.alloc(4);
  len.writeUInt32BE(data.length);
  const td = Buffer.concat([Buffer.from(type), data]);
  const crc = Buffer.alloc(4);
  crc.writeUInt32BE(crc32(td));
  return Buffer.concat([len, td, crc]);
}
function png(w, h, rgba) {
  const raw = Buffer.alloc((w * 4 + 1) * h);
  for (let y = 0; y < h; y++) {
    raw[y * (w * 4 + 1)] = 0;
    rgba.copy(raw, y * (w * 4 + 1) + 1, y * w * 4, (y + 1) * w * 4);
  }
  const ihdr = Buffer.alloc(13);
  ihdr.writeUInt32BE(w, 0);
  ihdr.writeUInt32BE(h, 4);
  ihdr[8] = 8;
  ihdr[9] = 6;
  return Buffer.concat([
    Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]),
    chunk('IHDR', ihdr),
    chunk('IDAT', zlib.deflateSync(raw)),
    chunk('IEND', Buffer.alloc(0)),
  ]);
}
const hex = (h) => [1, 3, 5].map((i) => parseInt(h.slice(i, i + 2), 16));
const shade = (c, f) => c.map((v) => Math.max(0, Math.min(255, Math.round(v * f))));

// ---------- palette texture: 16 swatches of 4x4 ----------
const PALETTE = [
  'wood_dark #6b4423', 'wood #a8743f', 'leaf_dark #2a6b33', 'leaf #7bd55a',
  'red_dark #5e0b12', 'red #c4242e', 'red_light #ff6b70', 'gold #e2b33c',
  'void_dark #2f1460', 'void #7b3fe4', 'void_light #c9a6ff', 'cyan #45e0d8',
  'steel_dark #3e4757', 'steel #8a96a8', 'steel_light #dfe6f0', 'storm #ffd84a',
].map((s) => { const [name, h] = s.split(' '); return { name, rgb: hex(h) }; });
const COL = Object.fromEntries(PALETTE.map((p, i) => [p.name, i]));
const tex = Buffer.alloc(16 * 16 * 4);
PALETTE.forEach((p, i) => {
  const sx = (i % 4) * 4, sy = Math.floor(i / 4) * 4;
  for (let y = 0; y < 4; y++) for (let x = 0; x < 4; x++) {
    const f = y === 0 || x === 0 ? 1.15 : y === 3 || x === 3 ? 0.82 : (x + y) % 3 === 0 ? 0.95 : 1;
    const c = shade(p.rgb, f);
    const o = ((sy + y) * 16 + sx + x) * 4;
    tex[o] = c[0]; tex[o + 1] = c[1]; tex[o + 2] = c[2]; tex[o + 3] = 255;
  }
});
const texPng = png(16, 16, tex);
const uvOf = (name) => { const i = COL[name]; const x = (i % 4) * 4, y = Math.floor(i / 4) * 4; return [x, y, x + 4, y + 4]; };

// ---------- weapons: cuboids in model space (y up, built vertically) ----------
// c(name, color, from, to, rot?) rot = {axis, angle, origin}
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

// ---------- writers ----------
const dirs = {
  bb: path.join(out, 'blockbench'),
  model: path.join(out, 'src', 'main', 'resources', 'assets', NS, 'models', 'item'),
  tex: path.join(out, 'src', 'main', 'resources', 'assets', NS, 'textures', 'item'),
  prev: path.join(out, 'preview'),
};
Object.values(dirs).forEach((d) => fs.mkdirSync(d, { recursive: true }));
fs.writeFileSync(path.join(dirs.tex, 'mythic_palette.png'), texPng);
fs.writeFileSync(path.join(dirs.bb, 'mythic_palette.png'), texPng);

for (const [id, parts] of Object.entries(W)) {
  const faces = (p) => Object.fromEntries(FACES.map((f) => [f, { uv: uvOf(p.color), texture: '#0' }]));
  const javaModel = {
    credit: 'Mythic Weapons (generated, edit in Blockbench)',
    texture_size: [16, 16],
    textures: { 0: `${NS}:item/mythic_palette`, particle: `${NS}:item/mythic_palette` },
    elements: parts.map((p) => ({
      name: p.name, from: p.from, to: p.to,
      ...(p.rot ? { rotation: { angle: p.rot.angle, axis: p.rot.axis, origin: p.rot.origin } } : {}),
      faces: faces(p),
    })),
    display: DISPLAY,
  };
  fs.writeFileSync(path.join(dirs.model, `${id}.json`), JSON.stringify(javaModel, null, 2));

  const texUuid = crypto.randomUUID();
  const elements = parts.map((p) => ({
    name: p.name, box_uv: false, rescale: false, locked: false, render_order: 'default', allow_mirror_modeling: true,
    from: p.from, to: p.to, autouv: 0, color: COL[p.color] % 8,
    ...(p.rot ? { rotation: [0, 0, 0].map((_, i) => (['x', 'y', 'z'][i] === p.rot.axis ? p.rot.angle : 0)), origin: p.rot.origin } : { origin: [8, 8, 8] }),
    faces: Object.fromEntries(FACES.map((f) => [f, { uv: uvOf(p.color), texture: 0 }])),
    type: 'cube', uuid: crypto.randomUUID(),
  }));
  const bb = {
    meta: { format_version: '4.10', model_format: 'java_block', box_uv: false },
    name: id, parent: '', ambientocclusion: true, front_gui_light: false, visible_box: [1, 1, 0],
    variable_placeholders: '', variable_placeholder_buttons: [],
    unhandled_root_fields: {},
    resolution: { width: 16, height: 16 },
    elements,
    outliner: elements.map((e) => e.uuid),
    textures: [{
      path: '', name: 'mythic_palette.png', folder: 'item', namespace: NS, id: '0', group: '', width: 16, height: 16, uv_width: 16, uv_height: 16,
      particle: true, use_as_default: false, layers_enabled: false, sync_to_project: '', render_mode: 'default', render_sides: 'auto',
      frame_time: 1, frame_order_type: 'loop', frame_order: '', frame_interpolate: false, visible: true, internal: true, saved: true,
      uuid: texUuid, relative_path: '../src/main/resources/assets/mythicweapons/textures/item/mythic_palette.png',
      source: `data:image/png;base64,${texPng.toString('base64')}`,
    }],
    display: DISPLAY,
  };
  fs.writeFileSync(path.join(dirs.bb, `${id}.bbmodel`), JSON.stringify(bb));

  fs.writeFileSync(path.join(dirs.prev, `${id}.png`), renderPreview(parts));
}

// ---------- isometric software preview (painter's algorithm) ----------
function renderPreview(parts) {
  const S = 256, scale = 6.5;
  const img = Buffer.alloc(S * S * 4);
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
    x -= 8; y -= 8; z -= 8;
    [x, z] = [x * Math.cos(ya) + z * Math.sin(ya), -x * Math.sin(ya) + z * Math.cos(ya)];
    [y, z] = [y * Math.cos(xa) - z * Math.sin(xa), y * Math.sin(xa) + z * Math.cos(xa)];
    [x, y] = [x * Math.cos(za) - y * Math.sin(za), x * Math.sin(za) + y * Math.cos(za)];
    return [S / 2 + x * scale, S / 2 - y * scale, z];
  };
  const quads = [];
  const light = { north: 0.8, south: 0.8, east: 0.62, west: 0.62, up: 1.08, down: 0.5 };
  for (const p of parts) {
    const [a, b] = [p.from, p.to];
    const v = (x, y, z) => view(rotPt([x, y, z], p.rot));
    const F = {
      north: [v(a[0], a[1], a[2]), v(b[0], a[1], a[2]), v(b[0], b[1], a[2]), v(a[0], b[1], a[2])],
      south: [v(a[0], a[1], b[2]), v(b[0], a[1], b[2]), v(b[0], b[1], b[2]), v(a[0], b[1], b[2])],
      west: [v(a[0], a[1], a[2]), v(a[0], a[1], b[2]), v(a[0], b[1], b[2]), v(a[0], b[1], a[2])],
      east: [v(b[0], a[1], a[2]), v(b[0], a[1], b[2]), v(b[0], b[1], b[2]), v(b[0], b[1], a[2])],
      up: [v(a[0], b[1], a[2]), v(b[0], b[1], a[2]), v(b[0], b[1], b[2]), v(a[0], b[1], b[2])],
      down: [v(a[0], a[1], a[2]), v(b[0], a[1], a[2]), v(b[0], a[1], b[2]), v(a[0], a[1], b[2])],
    };
    for (const [f, q] of Object.entries(F)) {
      const depth = q.reduce((s, pt) => s + pt[2], 0) / 4;
      quads.push({ q, depth, col: shade(PALETTE[COL[p.color]].rgb, light[f]) });
    }
  }
  quads.sort((m, n) => m.depth - n.depth); // far (small z after rotation = farther? ) drawn first
  for (const { q, col } of quads) fillQuad(img, S, q, col);
  return png(S, S, img);
}
function fillQuad(img, S, q, col) {
  const ys = q.map((p) => p[1]);
  const y0 = Math.max(0, Math.floor(Math.min(...ys))), y1 = Math.min(S - 1, Math.ceil(Math.max(...ys)));
  for (let y = y0; y <= y1; y++) {
    const xs = [];
    for (let i = 0; i < 4; i++) {
      const [ax, ay] = q[i], [bx, by] = q[(i + 1) % 4];
      if ((ay <= y + 0.5 && by > y + 0.5) || (by <= y + 0.5 && ay > y + 0.5)) xs.push(ax + ((y + 0.5 - ay) / (by - ay)) * (bx - ax));
    }
    xs.sort((m, n) => m - n);
    for (let k = 0; k + 1 < xs.length; k += 2) {
      for (let x = Math.max(0, Math.round(xs[k])); x < Math.min(S, Math.round(xs[k + 1])); x++) {
        const o = (y * S + x) * 4;
        img[o] = col[0]; img[o + 1] = col[1]; img[o + 2] = col[2];
      }
    }
  }
}
console.log('ok', Object.keys(W).join(', '));
