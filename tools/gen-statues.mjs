// The Pantheon's god statues: four lesser gods (3 blocks tall) and the main god (5 blocks), white quartz and gold,
// shaped like Minecraft players in white stone, on 2x2 / 3x3 pedestals, built from cuboids in model units
// (16 = one block), no angled parts. Writes, for client/StatueRenderer: assets/.../statues/<id>.json (the quads) and
// textures/entity/statue/<id>.png; the items' icons and models, the blockstates; and preview/statues.png (all five).
// Usage (from the project root): node tools/gen-statues.mjs <outDir>     (outDir "." = this project)
// PREVIEW_ONE=<god>: only preview/statue_<god>.png, one statue closer.
// The skins (tools/skins, other authors' work) are not in the repository.
import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';
import { png, hex } from './png.mjs';

const out = process.argv[2];
if (!out) throw new Error('outDir required');
fs.mkdirSync(path.join(out, 'preview'), { recursive: true });

// ---------- materials: [dark, mid, light] ----------
const M = {
  quartz: ['#c9c2b8', '#ebe6de', '#faf7f2'],
  carved: ['#9c948a', '#bdb5ab', '#d6cfc5'],
  plinth: ['#a9a197', '#cfc8be', '#e6e0d7'],
  gold: ['#b5761a', '#e9b13a', '#ffe07a'],
  brass: ['#7a4c14', '#a8701f', '#cf9634'],
  blood: ['#5a0610', '#8e1020', '#b8202e'],
};

/**
 * A statue is a Minecraft player figure in white stone on a pedestal. Parts are given in skin pixels around the
 * figure's feet (x -8..8, y up from the feet, z -4..4, the face towards -z), scaled by k and lifted onto the pedestal.
 */
function statue(k, size, parts) {
  const half = size / 2, top = 8;
  const boxes = [
    { mat: 'plinth', from: [-half, 0, -half], to: [half, 4, half] },
    { mat: 'carved', from: [-half + 1, 4, -half + 1], to: [half - 1, 5, half - 1] },
    { mat: 'plinth', from: [-half + 2, 5, -half + 2], to: [half - 2, 8, half - 2] },
  ];
  for (const [mat, f, t, sample] of parts) boxes.push({ mat, sample, from: [f[0] * k, top + f[1] * k, f[2] * k], to: [t[0] * k, top + t[1] * k, t[2] * k] });
  return boxes;
}
const P = (mat, from, to, sample) => [mat, from, to, sample];
function readPng(file) {
  const b = fs.readFileSync(file);
  let p = 8, w, h, ct, pal, trns; const idat = [];
  while (p < b.length) {
    const len = b.readUInt32BE(p), t = b.toString('ascii', p + 4, p + 8), d = b.subarray(p + 8, p + 8 + len);
    if (t === 'IHDR') { w = d.readUInt32BE(0); h = d.readUInt32BE(4); ct = d[9]; }
    if (t === 'PLTE') pal = d; if (t === 'tRNS') trns = d; if (t === 'IDAT') idat.push(d);
    p += 12 + len;
  }
  const raw = zlib.inflateSync(Buffer.concat(idat)), bpp = { 6: 4, 2: 3, 4: 2, 3: 1, 0: 1 }[ct], stride = w * bpp;
  let prev = Buffer.alloc(stride); const px = [];
  for (let y = 0; y < h; y++) {
    const ft = raw[y * (stride + 1)], line = Buffer.from(raw.subarray(y * (stride + 1) + 1, (y + 1) * (stride + 1)));
    for (let i = 0; i < stride; i++) {
      const a = i >= bpp ? line[i - bpp] : 0, up = prev[i], c = i >= bpp ? prev[i - bpp] : 0;
      let v = line[i];
      if (ft === 1) v += a; else if (ft === 2) v += up; else if (ft === 3) v += (a + up) >> 1;
      else if (ft === 4) { const q = a + up - c, pa = Math.abs(q - a), pb = Math.abs(q - up), pc = Math.abs(q - c); v += pa <= pb && pa <= pc ? a : pb <= pc ? up : c; }
      line[i] = v & 255;
    }
    prev = line;
    for (let x = 0; x < w; x++) {
      const o = x * bpp;
      if (ct === 6) px.push([line[o], line[o + 1], line[o + 2], line[o + 3]]);
      else if (ct === 2) px.push([line[o], line[o + 1], line[o + 2], 255]);
      else if (ct === 3) { const k = line[o]; px.push([pal[k * 3], pal[k * 3 + 1], pal[k * 3 + 2], trns && k < trns.length ? trns[k] : 255]); }
      else px.push([line[o], line[o], line[o], ct === 4 ? line[o + 1] : 255]);
    }
  }
  return { w, h, px };
}

/** The skin's pixels as stone: its light and dark kept (stretched over the skin's own range), its colour gone. */
// vivid: how much a strong colour counts as light (dark red cloth stands out from black hair); invert: a black skin
// becomes the lightest stone and its coloured details are carved darker
function stoneSkin(file, vivid = 0, invert = false) {
  const im = readPng(file);
  const lum = (c) => (invert ? -1 : 1) * lum0(c);
  const lum0 = (c) => 0.299 * c[0] + 0.587 * c[1] + 0.114 * c[2] + vivid * (Math.max(c[0], c[1], c[2]) - Math.min(c[0], c[1], c[2]));
  const ls = im.px.filter((c) => c[3] > 0).map(lum).sort((a, b) => a - b);
  const lo = ls[Math.floor(ls.length * 0.03)], hi = ls[Math.floor(ls.length * 0.97)];
  const dark = hex('#aaa298'), light = hex('#fffdf9');
  // half by brightness, half by rank among the skin's pixels, so a mostly dark skin keeps its details in white stone
  const rank = (l) => { let a = 0, b = ls.length; while (a < b) { const m = (a + b) >> 1; if (ls[m] < l) a = m + 1; else b = m; } return a / ls.length; };
  const at = (x, y) => {
    const c = im.px[y * im.w + x];
    if (!c || c[3] < 128) return null;
    const t = Math.pow(invert ? Math.max(0, Math.min(1, 1 + lum(c) / 260)) : 0.5 * Math.max(0, Math.min(1, (lum(c) - lo) / Math.max(1, hi - lo))) + 0.5 * rank(lum(c)), 0.7);
    return dark.map((d, i) => Math.round(d + (light[i] - d) * t));
  };
  at.edges = invert;
  return at;
}

/**
 * A skin box: a part of the player (w x h x d skin pixels) textured from the skin at (U, V), the standard layout.
 * up: the part turned upside down (an arm raised straight up). forward: turned to point at -z (an arm held out).
 * side: turned to point sideways, 1 = to +x (its right arm), -1 = to -x (the left). Overlay boxes are 0.5 px bigger all round.
 */
function skinPart(skin, from, to, U, V, { up = false, forward = false, side = 0, inflate = 0 } = {}) {
  const [dx, dy, dz] = to.map((v, i) => v - from[i]);
  const [w, h, d] = side ? [dy, dx, dz] : forward ? [dx, dz, dy] : [dx, dy, dz]; // the part's own size, as it hangs
  const rect = { up: [U + d, V, w, d], down: [U + d + w, V, w, d], east: [U, V + d, d, h], north: [U + d, V + d, w, h],
    west: [U + d + w, V + d, d, h], south: [U + 2 * d + w, V + d, w, h] };
  const swap = { north: 'south', south: 'north', up: 'down', down: 'up', east: 'east', west: 'west' };
  const sample = (face, s, t) => {
    let f = face, u = 1 - s, v = t;
    if (up) { f = swap[face]; if (face !== 'up' && face !== 'down') { v = 1 - t; } if (face === 'east' || face === 'west') u = s; }
    if (forward) [f, u, v] = { up: ['north', 1 - s, t], down: ['south', s, 1 - t], north: ['down', 1 - s, t], south: ['up', s, 1 - t],
      east: ['east', 1 - t, 1 - s], west: ['west', t, s] }[face];
    if (side > 0) [f, u, v] = { north: ['north', t, s], south: ['south', 1 - t, 1 - s], up: ['east', t, s], down: ['west', t, s],
      east: ['down', 1 - s, t], west: ['up', 1 - s, t] }[face];
    if (side < 0) [f, u, v] = { north: ['north', 1 - t, 1 - s], south: ['south', t, s], up: ['west', 1 - t, 1 - s], down: ['east', 1 - t, 1 - s],
      west: ['down', 1 - s, t], east: ['up', 1 - s, t] }[face];
    const [x0, y0, rw, rh] = rect[f];
    const px = Math.min(rw - 1, Math.floor(u * rw)), py = Math.min(rh - 1, Math.floor(v * rh)), c = skin(x0 + px, y0 + py);
    // a plain skin has no shading of its own: carve the part's edges so the limbs can be told apart
    if (c && skin.edges && !inflate && (px === 0 || px === rw - 1 || py === rh - 1)) return c.map((k) => Math.round(k * 0.86));
    return c;
  };
  sample.res = (f) => (f === 'up' || f === 'down' ? [dx, dz] : f === 'east' || f === 'west' ? [dz, dy] : [dx, dy]);
  const g = inflate;
  return P('quartz', [from[0] - g, from[1] - g, from[2] - g], [to[0] + g, to[1] + g, to[2] + g], sample);
}

/**
 * A whole player from a skin, both layers. right: the right arm (at +x) 'down', 'up' or 'forward'; left: 'down' or 'forward'; spread: both arms straight out to the sides; slim: 3 px arms.
 */
function skinPlayer(file, { right = 'down', left = 'down', vivid = 0, invert = false, slim = false, spread = false } = {}) {
  const sk = stoneSkin(file, vivid, invert), aw = slim ? 3 : 4, x1 = 4 + aw;
  const part = (from, to, U, V, U2, V2, opt = {}) => [skinPart(sk, from, to, U, V, { ...opt, inflate: 0 }), skinPart(sk, from, to, U2, V2, { inflate: 0.5, ...opt })];
  const armR = { up: [[4, 24, -2], [x1, 36, 2]], forward: [[4, 20, -10], [x1, 24, 2]], down: [[4, 12, -2], [x1, 24, 2]] }[right];
  const arms = spread ? [
    ...part([4, 24 - aw, -2], [16, 24, 2], 40, 16, 40, 32, { side: 1, inflate: 0.42 }),
    ...part([-16, 24 - aw, -2], [-4, 24, 2], 32, 48, 48, 48, { side: -1, inflate: 0.42 }),
  ] : [
    ...part(armR[0], armR[1], 40, 16, 40, 32, { up: right === 'up', forward: right === 'forward', inflate: 0.42 }),
    ...(left === 'forward' ? part([-x1, 20, -10], [-4, 24, 2], 32, 48, 48, 48, { forward: true, inflate: 0.42 })
      : part([-x1, 12, -2], [-4, 24, 2], 32, 48, 48, 48, { inflate: 0.42 })),
  ];
  return [
    ...part([-4, 24, -4], [4, 32, 4], 0, 0, 32, 0),                          // head, hat
    ...part([-4, 12, -2], [4, 24, 2], 16, 16, 16, 32),                       // body, jacket
    ...arms,
    ...part([0, 0, -2], [4, 12, 2], 0, 16, 0, 32, { inflate: 0.34 }),        // right leg, pants
    ...part([-4, 0, -2], [0, 12, 2], 16, 48, 0, 48, { inflate: 0.3 }),       // left leg, pants
  ];
}
const SKINS = path.join(path.dirname(new URL(import.meta.url).pathname.replace(/^\/([A-Za-z]:)/, '$1')), 'skins');

/** One pixel of a vanilla texture as the statue's white stone, '.' = nothing there. */
const stonePx = (c) => {
  if (c === '.') return null;
  const [r, g, b] = hex('#' + c), t = Math.pow((0.299 * r + 0.587 * g + 0.114 * b) / 255, 0.7);
  return hex('#aaa298').map((d, i) => Math.round(d + (hex('#fffdf9')[i] - d) * t));
};
const ownPx = (c) => (c === '.' ? null : hex('#' + c));
const grid = (rows) => (px) => rows.map((r) => r.split(' ').map(px));
const at = (g, s, t) => g[Math.min(g.length - 1, Math.floor(t * g.length))][Math.min(g[0].length - 1, Math.floor(s * g[0].length))];

/** The ordinary hanging Minecraft lantern, in white stone or its own colours: its top at (x, y, z), straight chain instead of the turned one. */
const LANTERN = {
  side: grid(['3e4453 495065 495065 495065 495065 3e4453', '814023 c36322 f09149 f09149 c36322 814023', '8b5230 f09149 f9c966 f9c966 f09149 8b5230',
    '8b5230 f9c966 ffffd5 fdfd8b f9c966 8b5230', '8b5230 f9c966 fdfd8b ffffd5 f9c966 8b5230', '814023 f09149 f9c966 f9c966 f09149 814023',
    '3e4453 495065 495065 495065 495065 3e4453']),
  top: grid(['3e4453 3e4453 424a5e 424a5e 3e4453 3e4453', '3e4453 424a5e 495065 495065 424a5e 3e4453', '424a5e 495065 495065 495065 495065 424a5e',
    '424a5e 495065 495065 495065 495065 424a5e', '3e4453 424a5e 495065 495065 424a5e 3e4453', '3e4453 3e4453 424a5e 424a5e 3e4453 3e4453']),
  cap: grid(['3e4453 495065 495065 3e4453', '8b5230 814023 814023 8b5230']),
  chain: grid(['495065 3e4453 3e4453', '3e4453 . 252c3d', '3e4453 . 252c3d', '252c3d 3e4453 252c3d']),
};
function lantern(x, y, z, colour = stonePx) {
  const L = Object.fromEntries(Object.entries(LANTERN).map(([k, g]) => [k, g(colour)]));
  const sized = (pick, sample) => Object.assign(sample, { res: (f) => [pick(f)[0].length, pick(f).length] });
  const sides = (g) => { const pick = (f) => (f === 'up' || f === 'down' ? L.top : g); return sized(pick, (f, s, t) => at(pick(f), s, t)); };
  const flat = (...shown) => sized(() => L.chain, (f, s, t) => (shown.includes(f) ? at(L.chain, s, t) : null));
  return [
    P('quartz', [x - 1.5, y - 4, z - 0.02], [x + 1.5, y, z + 0.02], flat('north', 'south')),
    P('quartz', [x - 0.02, y - 4, z - 1.5], [x + 0.02, y, z + 1.5], flat('east', 'west')),
    P('quartz', [x - 2, y - 6, z - 2], [x + 2, y - 4, z + 2], sides(L.cap)),
    P('quartz', [x - 3, y - 13, z - 3], [x + 3, y - 6, z + 3], sides(L.side)),
  ];
}

/** The Minecraft bowl as a held item (its sprite one pixel thick), in white stone or its own colours: middle at x, bottom at y, front at z, k per pixel. */
const BOWL = ['. . . 3f2b0b 3f2b0b 3f2b0b 3f2b0b 3f2b0b 3f2b0b . . .', '. 3f2b0b 3f2b0b 533909 714f0f 714f0f 714f0f 533909 533909 3f2b0b 3f2b0b .',
  '3f2b0b 533909 43300b 43300b 43300b 533909 533909 533909 43300b 43300b 533909 1f1502', '3f2b0b 3a2706 3a2706 43300b 43300b 43300b 43300b 43300b 43300b 3a2706 3a2706 1f1502',
  '3f2b0b 714f0f 533909 3a2706 3a2706 3a2706 3a2706 3a2706 3a2706 533909 533909 1f1502', '. 302109 714f0f 714f0f 714f0f 714f0f 714f0f 714f0f 714f0f 533909 1f1502 .',
  '. . 1f1502 1f1502 533909 714f0f 714f0f 533909 1f1502 1f1502 . .', '. . . . 1f1502 1f1502 1f1502 1f1502 . . . .'].map((r) => r.split(' '));
function bowl(x, y, z, k, own = false) {
  const parts = [], dark = hex('#857d73'), light = hex('#fffdf9');
  BOWL.forEach((row, j) => row.forEach((c, i) => {
    if (c === '.') return;
    const [r, g, b] = hex('#' + c), t = Math.max(0, Math.min(1, (0.299 * r + 0.587 * g + 0.114 * b - 22) / 60));
    const px = own ? hex('#' + c) : dark.map((d, n) => Math.round(d + (light[n] - d) * t));
    const right = x + (6 - i) * k, top = y + (BOWL.length - j) * k; // the sprite's left is the statue's right (+x)
    parts.push(P('quartz', [right - k, top - k, z], [right, top, z + k], Object.assign(() => px, { res: () => [1, 1] })));
  }));
  return parts;
}

/**
 * A box painted by hand: one grid of shades per face as the viewer sees it, 0 (deepest) .. 9 (lightest), R / r blood,
 * '.' a hole. all: the grid for the faces not given.
 */
function painted(from, to, grids) {
  const dark = hex('#857d73'), light = hex('#fffdf9');
  const colour = { R: hex('#8e1020'), r: hex('#5a0610') };
  const sample = (f, s, t) => {
    const g = grids[f] ?? grids.all;
    const row = g[Math.min(g.length - 1, Math.floor(t * g.length))], c = row[Math.min(row.length - 1, Math.floor((1 - s) * row.length))];
    if (c === '.') return null;
    return colour[c] ?? dark.map((d, i) => Math.round(d + (light[i] - d) * (Number(c) / 9)));
  };
  sample.res = (f) => { const g = grids[f] ?? grids.all; return [g[0].length, g.length]; };
  return P('quartz', from, to, sample);
}
const same = (row, n) => Array(n).fill(row);

/** The halo behind THE HOLY's head: a smooth ring, broken, one piece slipped outwards; its top is exactly 5 blocks up. */
function halo() {
  const parts = [], px = (x, y, shade) => parts.push(painted([x, y, 4.8], [x + 1, y + 1, 5.8], { all: [String(shade)] }));
  for (let j = 0; j < 18; j++) for (let i = 0; i < 18; i++) {
    const u = i - 8.5, v = j - 8.5, d = Math.hypot(u, v), x = i - 9, y = 18 + j;
    if (d < 7.3 || d > 8.9) continue;
    const angle = (Math.atan2(v, u) * 180) / Math.PI; // 90 = up, 0 = +x (the viewer's left)
    if (angle > 95 && angle < 150) {
      if (angle > 104 && angle < 138) px(x - 2, y - 1, 6); // the broken piece
    } else px(x, y, 9);
  }
  return parts;
}

/** The main god, THE HOLY: the user's skin (a hood with nothing in it), arms spread, a broken halo, blood on the palms. */
function mainGod() {
  const parts = skinPlayer(path.join(SKINS, 'main.png'), { spread: true, slim: true, vivid: 0.6 });
  for (const m of [1, -1]) { // m = 1: its right hand (on the viewer's left)
    const b = (x0, y0, z0, x1, y1, z1, g) => parts.push(painted(m > 0 ? [x0, y0, z0] : [-x1, y0, z0], m > 0 ? [x1, y1, z1] : [-x0, y1, z1], g));
    const palm = ['.RR.', 'RRRR', 'rRRr', 'R.rR'];
    b(12.9, 20.5, -2.55, 16.45, 24.2, -2.43, { north: m > 0 ? palm : palm.map((r) => [...r].reverse().join('')), all: ['.'] }); // the palm, facing you
    b(14.6, 18.6, -2.55, 15.5, 20.6, -1.65, { all: ['R', 'r'] });          // running down
    b(13, 19.6, -2.55, 13.9, 20.6, -1.65, { all: ['r'] });
  }
  parts.push(...halo());
  return parts;
}

/** Kairos's scales, hanging from the right hand held out. */
const SCALES = [
  P('carved', [5.5, 15, -8.5], [6.5, 19.8, -7.5]),                         // rod down from the hand
  P('quartz', [-2, 14, -8.5], [14, 15, -7.5]),                             // beam
  P('carved', [-1.5, 8, -8.5], [-0.5, 14, -7.5]), P('carved', [12.5, 8, -8.5], [13.5, 14, -7.5]), // strings
  P('quartz', [-3.5, 7, -10.5], [1.5, 8, -5.5]), P('quartz', [10.5, 7, -10.5], [15.5, 8, -5.5]), // pans
];

const STATUES = {
  // fire (Aztec): the user's skin, a lantern hanging from the right hand
  xiuhtecuhtli: statue(1.25, 32, [
    ...skinPlayer(path.join(SKINS, 'xiuhtecuhtli.png'), { right: 'forward' }),
    ...lantern(6, 19.8, -7.5),                                             // hanging from the hand held out
  ]),
  // fasting: the user's skin (a helmeted knight), an empty bowl held out in both hands
  nestis: statue(1.25, 32, [
    ...skinPlayer(path.join(SKINS, 'nestis.png'), { right: 'forward', left: 'forward', vivid: 0.4 }),
    ...bowl(0, 17.6, -11.4, 0.9),                                          // the Minecraft bowl, in front of both hands
  ]),
  // the moment: the user's skin (half masked, in armour), scales hanging from the right hand
  kairos: statue(1.25, 32, [
    ...skinPlayer(path.join(SKINS, 'kairos.png'), { right: 'forward', vivid: 0.8 }),
    ...SCALES,
  ]),
  // blindness: the user's skin (blindfolded), arms along the body
  alyg: statue(1.25, 32, skinPlayer(path.join(SKINS, 'alyg.png'), { vivid: 1.3 })),
  // the main god: robed, arms spread wide, a smooth mask with two slits, a halo; red on the palms
  main: statue(2, 48, mainGod()),
};

// ---------- a statue's faces ----------
/** Each face: its corner o and edges u, v (u x v points outwards). */
function faces(b) {
  const [x0, y0, z0] = b.from, [x1, y1, z1] = b.to;
  return {
    north: { o: [x0, y1, z0], u: [x1 - x0, 0, 0], v: [0, -(y1 - y0), 0] },
    south: { o: [x1, y1, z1], u: [-(x1 - x0), 0, 0], v: [0, -(y1 - y0), 0] },
    west: { o: [x0, y1, z1], u: [0, 0, -(z1 - z0)], v: [0, -(y1 - y0), 0] },
    east: { o: [x1, y1, z0], u: [0, 0, z1 - z0], v: [0, -(y1 - y0), 0] },
    up: { o: [x0, y1, z1], u: [x1 - x0, 0, 0], v: [0, 0, -(z1 - z0)] },
    down: { o: [x0, y0, z0], u: [x1 - x0, 0, 0], v: [0, 0, z1 - z0] },
  };
}
/** The colour of a face at (s, t) in 0..1, null = a hole. Plain stone: one texel per unit, lit top-left edge, dark bottom-right edge. */
function colourAt(b, f, g, s, t) {
  if (b.sample) return b.sample(f, s, t);
  const lu = Math.hypot(...g.u), lv = Math.hypot(...g.v), ramp = M[b.mat].map(hex);
  const tu = Math.floor(s * Math.ceil(lu)), tv = Math.floor(t * Math.ceil(lv));
  if (tv === Math.ceil(lv) - 1 || tu === Math.ceil(lu) - 1) return ramp[0];
  return tv === 0 || tu === 0 ? ramp[2] : ramp[1];
}

// ---------- pictures: front-left view, z-buffer, flat faces ----------
const LIGHT = { north: 0.92, south: 0.6, east: 0.62, west: 0.78, up: 1.0, down: 0.45 };
const ya = (-28 * Math.PI) / 180, xa = (-16 * Math.PI) / 180;
function draw(list, W, H, scale, cx, cy, img) {
  const zbuf = new Float32Array(W * H).fill(-Infinity);
  const view = ([x, y, z]) => {
    [x, z] = [x * Math.cos(ya) + z * Math.sin(ya), -x * Math.sin(ya) + z * Math.cos(ya)];
    [y, z] = [y * Math.cos(xa) - z * Math.sin(xa), y * Math.sin(xa) + z * Math.cos(xa)];
    return [cx - x * scale, cy - y * scale, -z];
  };
  for (const [boxes, offset] of list) for (const b0 of boxes) {
    const b = { ...b0, from: [b0.from[0] + offset, b0.from[1], b0.from[2]], to: [b0.to[0] + offset, b0.to[1], b0.to[2]] };
    for (const [f, g] of Object.entries(faces(b))) {
      const p0 = view(g.o), pu = view(g.o.map((k, i) => k + g.u[i])), pv = view(g.o.map((k, i) => k + g.v[i]));
      const ux = pu[0] - p0[0], uy = pu[1] - p0[1], vx = pv[0] - p0[0], vy = pv[1] - p0[1];
      const det = ux * vy - uy * vx;
      if (det >= -1e-6) continue; // back face
      const xs = [p0[0], pu[0], pv[0], pu[0] + vx], ys = [p0[1], pu[1], pv[1], pu[1] + vy];
      const X0 = Math.max(0, Math.floor(Math.min(...xs))), X1 = Math.min(W - 1, Math.ceil(Math.max(...xs)));
      const Y0 = Math.max(0, Math.floor(Math.min(...ys))), Y1 = Math.min(H - 1, Math.ceil(Math.max(...ys)));
      for (let y = Y0; y <= Y1; y++) for (let x = X0; x <= X1; x++) {
        const dx = x + 0.5 - p0[0], dy = y + 0.5 - p0[1];
        const s = (dx * vy - dy * vx) / det, w = (ux * dy - uy * dx) / det;
        if (s < 0 || s >= 1 || w < 0 || w >= 1) continue;
        const z = p0[2] + s * (pu[2] - p0[2]) + w * (pv[2] - p0[2]);
        if (z <= zbuf[y * W + x]) continue;
        const c = colourAt(b, f, g, s, w);
        if (!c) continue;
        zbuf[y * W + x] = z;
        img.set([...c.map((k) => Math.round(Math.min(255, k * LIGHT[f]))), 255], (y * W + x) * 4);
      }
    }
  }
  return img;
}
/** The item's icon: 64x64, transparent around the statue, drawn 6 times bigger and averaged. */
function icon(id) {
  const N = 64, K = 6, S = N * K, scale = (id === 'main' ? 0.72 : 1.12) * K;
  const big = draw([[STATUES[id], 0]], S, S, scale, S / 2, S * (id === 'main' ? 0.9 : 0.87), Buffer.alloc(S * S * 4)), img = Buffer.alloc(N * N * 4);
  for (let y = 0; y < N; y++) for (let x = 0; x < N; x++) {
    const sum = [0, 0, 0]; let n = 0;
    for (let j = 0; j < K; j++) for (let i = 0; i < K; i++) {
      const p = ((y * K + j) * S + x * K + i) * 4;
      if (big[p + 3]) { n++; for (let c = 0; c < 3; c++) sum[c] += big[p + c]; }
    }
    if (n * 2 >= K * K) img.set([...sum.map((c) => Math.round(c / n)), 255], (y * N + x) * 4);
  }
  return png(N, N, img);
}

const ONE = process.env.PREVIEW_ONE; // one statue, closer, for looking at details
const ORDER = ONE ? [ONE] : ['xiuhtecuhtli', 'nestis', 'main', 'kairos', 'alyg'];
{
  const OFFSET = ONE ? { [ONE]: 0 } : { xiuhtecuhtli: 124, nestis: 72, main: 0, kairos: -76, alyg: -130 };
  const W = ONE ? 900 : 1600, H = ONE ? 900 : 800, img = Buffer.alloc(W * H * 4);
  for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) img.set([...(y < H * 0.78 ? [134, 174, 249] : [92, 140, 72]), 255], (y * W + x) * 4);
  draw(ORDER.map((id) => [STATUES[id], OFFSET[id]]), W, H, ONE ? (ONE === 'main' ? 8 : 10.5) : 5.4, W / 2, H * (ONE ? 0.85 : 0.78), img);
  fs.writeFileSync(path.join(out, 'preview', ONE ? `statue_${ONE}.png` : 'statues.png'), png(W, H, img));
}

// ---------- the game's files ----------
/** A statue as textured quads: every face painted into its own tile of one texture (same tiles once, a 1 px border around each). */
function mesh(boxes) {
  const quads = [], tiles = new Map();
  const key = (g) => { // a face's place, whichever way it looks
    const e = g.o.map((k, i) => k + g.u[i] + g.v[i]), r = (k) => k.toFixed(3);
    return [...g.o.map((k, i) => r(Math.min(k, e[i]))), ...g.o.map((k, i) => r(Math.max(k, e[i])))].join();
  };
  const all = boxes.flatMap((b) => Object.entries(faces(b)).map(([f, g]) => ({ b, f, g, key: key(g) })));
  const count = new Map();
  for (const q of all) if (q.b.sample?.res('north').join() === '1,1') count.set(q.key, (count.get(q.key) ?? 0) + 1);
  for (const { b, f, g, key } of all) {
    if (count.get(key) === 2) continue; // between two pixels of the bowl or the halo
    const [w, h] = b.sample ? b.sample.res(f) : [Math.ceil(Math.hypot(...g.u)), Math.ceil(Math.hypot(...g.v))];
    const px = [];
    for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) px.push(colourAt(b, f, g, (x + 0.5) / w, (y + 0.5) / h));
    if (px.every((c) => !c)) continue;
    const id = w + 'x' + h + ':' + px.map((c) => (c ? c.join() : '.')).join(' ');
    if (!tiles.has(id)) tiles.set(id, { w, h, px });
    quads.push({ g, tile: tiles.get(id) });
  }
  // shelves, tallest tiles first, in the smallest power-of-two square that holds them
  const sorted = [...tiles.values()].sort((a, b) => b.h - a.h || b.w - a.w);
  let size = 64;
  for (; ; size *= 2) {
    let x = 0, y = 0, row = 0, ok = true;
    for (const t of sorted) {
      if (x + t.w + 2 > size) { x = 0; y += row; row = 0; }
      if (t.w + 2 > size || y + t.h + 2 > size) { ok = false; break; }
      t.x = x + 1; t.y = y + 1; x += t.w + 2; row = Math.max(row, t.h + 2);
    }
    if (ok) break;
  }
  const img = Buffer.alloc(size * size * 4);
  for (const t of sorted) for (let y = -1; y <= t.h; y++) for (let x = -1; x <= t.w; x++) {
    const c = t.px[Math.max(0, Math.min(t.h - 1, y)) * t.w + Math.max(0, Math.min(t.w - 1, x))];
    if (c) img.set([...c, 255], ((t.y + y) * size + t.x + x) * 4);
  }
  const r = (k) => Math.round(k * 1000) / 1000;
  return { size, texture: png(size, size, img), quads: quads.map(({ g, tile: t }) => [...g.o, ...g.u, ...g.v, t.x, t.y, t.x + t.w, t.y + t.h].map(r)) };
}

if (!ONE) {
  const assets = path.join(out, 'src/main/resources/assets/mythicweapons');
  const write = (file, data) => {
    fs.mkdirSync(path.dirname(path.join(assets, file)), { recursive: true });
    fs.writeFileSync(path.join(assets, file), typeof data === 'object' && !Buffer.isBuffer(data) ? JSON.stringify(data, null, 2) + '\n' : data);
  };
  // THE HOLY as he stands in his own world (client/HolyRenderer): the same stone, as a 64x64 player skin
  const holy = stoneSkin(path.join(SKINS, 'main.png'), 0.6), skin = Buffer.alloc(64 * 64 * 4);
  for (let y = 0; y < 64; y++) for (let x = 0; x < 64; x++) { const c = holy(x, y); if (c) skin.set([...c, 255], (y * 64 + x) * 4); }
  write('textures/entity/the_holy.png', png(64, 64, skin));
  // the lesser gods alive (client/LesserGodRenderer): the skins in their own colours, and what they hold, in skin pixels from the feet
  const held = {
    kairos: ['kairos_scales', SCALES.map(([mat, from, to]) => ({ mat: mat === 'carved' ? 'brass' : 'gold', from, to }))],
    xiuhtecuhtli: ['xiuhtecuhtli_lantern', lantern(6, 19.8, -7.5, ownPx).map(([mat, from, to, sample]) => ({ mat, from, to, sample }))],
    nestis: ['nestis_bowl', bowl(0, 17.6, -11.4, 0.9, true).map(([mat, from, to, sample]) => ({ mat, from, to, sample }))],
  };
  for (const [god, [name, boxes]] of Object.entries(held)) {
    write(`textures/entity/${god}.png`, png(64, 64, Buffer.from(readPng(path.join(SKINS, `${god}.png`)).px.flat())));
    const m = mesh(boxes);
    write(`statues/${name}.json`, `{"texture_size": ${m.size}, "quads": [\n${m.quads.map((q) => JSON.stringify(q)).join(',\n')}\n]}\n`);
    write(`textures/entity/statue/${name}.png`, m.texture);
  }
  write('textures/entity/alyg.png', png(64, 64, Buffer.from(readPng(path.join(SKINS, 'alyg.png')).px.flat()))); // he holds an item, the blindfold (gen-blindfold.mjs)
  // the block itself is invisible (StatueRenderer draws it): only the particles' texture
  write('models/block/god_statue.json', { textures: { particle: 'minecraft:block/quartz_block_side' } });
  for (const god of ORDER) {
    const id = god === 'main' ? 'the_holy' : god, m = mesh(STATUES[god]);
    // [corner x y z, edge u x y z, edge v x y z, texture u0 v0 u1 v1], in units of 1/16 block and in pixels
    write(`statues/${id}.json`, `{"texture_size": ${m.size}, "quads": [\n${m.quads.map((q) => JSON.stringify(q)).join(',\n')}\n]}\n`);
    write(`textures/entity/statue/${id}.png`, m.texture);
    write(`textures/item/${id}_statue.png`, icon(god));
    write(`models/item/${id}_statue.json`, { parent: 'minecraft:item/generated', textures: { layer0: `mythicweapons:item/${id}_statue` } });
    write(`blockstates/${id}_statue.json`, { variants: { '': { model: 'mythicweapons:block/god_statue' } } });
    console.log(id, m.quads.length, 'quads, texture', m.size);
  }
}
console.log('ok', ORDER.join(', '));
