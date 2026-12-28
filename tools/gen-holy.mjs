// THE HOLY's lights: the wings (three pairs of light feathers), the broken halo, the glare over the face, the rays and
// the sun's glow, for client/HolyRenderer and client/HolySky; the figure's own skin (the_holy.png) is made by
// gen-statues.mjs. Also preview/holy.png: the textures on a sky-blue background.
// Usage (from the project root): node tools/gen-holy.mjs <outDir>     (outDir "." = this project)
import fs from 'node:fs';
import path from 'node:path';
import { png, hex } from './png.mjs';

const out = process.argv[2];
if (!out) throw new Error('outDir required');
const dir = path.join(out, 'src/main/resources/assets/mythicweapons/textures/entity');
fs.mkdirSync(dir, { recursive: true });
fs.mkdirSync(path.join(out, 'preview'), { recursive: true });
const image = (w, h) => ({ w, h, d: Buffer.alloc(w * h * 4) });
const put = (im, x, y, c, a = 255) => { if (x >= 0 && y >= 0 && x < im.w && y < im.h) im.d.set([...c.map((k) => Math.round(Math.max(0, Math.min(255, k)))), Math.round(a)], (y * im.w + x) * 4); };
const mix = (a, b, t) => a.map((k, i) => k + (b[i] - k) * t);
const save = (name, im) => { fs.writeFileSync(path.join(dir, name + '.png'), png(im.w, im.h, im.d)); return im; };

// ---------- wings: one side, 128x128, growing from (4, 64) to the right; long feathers of light, white to gold ----------
const WHITE = hex('#fffdf2'), PALE = hex('#ffeeb8'), GOLD = hex('#ffcf6a'), AMBER = hex('#f2a13c');
/** One feather: from (x0, y0) at an angle (degrees up), curved a little downwards, widest past the middle, pointed. */
function feather(im, x0, y0, angle, length, width, bend) {
  const a = (angle * Math.PI) / 180, best = new Map();
  for (let i = 0; i <= length * 4; i++) {
    const t = i / (length * 4), r = t * length, w = width * (t < 0.6 ? 0.45 + 0.55 * (t / 0.6) : Math.pow(1 - (t - 0.6) / 0.4, 0.7));
    const b = a - bend * t * t, cx = x0 + Math.cos(b) * r, cy = y0 - Math.sin(b) * r, nx = Math.sin(b), ny = Math.cos(b);
    for (let s = -w; s <= w; s += 0.25) {
      const x = Math.floor(cx + nx * s), y = Math.floor(cy + ny * s), k = x + ',' + y, side = s / width;
      if (!best.has(k) || Math.abs(side) < Math.abs(best.get(k).side)) best.set(k, { x, y, t, side, edge: Math.abs(s) > w - 1 });
    }
  }
  for (const { x, y, t, side, edge } of best.values()) {
    let c = t < 0.35 ? mix(WHITE, PALE, t / 0.35) : t < 0.75 ? mix(PALE, GOLD, (t - 0.35) / 0.4) : mix(GOLD, AMBER, (t - 0.75) / 0.25);
    if (Math.abs(side) < 0.12) c = mix(c, WHITE, 0.75);       // the shaft
    else if (edge) c = mix(c, side > 0 ? AMBER : WHITE, side > 0 ? 0.6 : 0.5); // lit from above
    put(im, x, y, c, t < 0.6 ? 255 : 255 - (t - 0.6) / 0.4 * 70);
  }
}
/** A wing: its arm goes out from the back at `arm` degrees; n feathers along it, short and hanging by the body, long and spread at the end. */
const wings = [{ arm: 58, bone: 27, n: 9, long: 44, fan: 74 }, { arm: 14, bone: 21, n: 7, long: 41, fan: 62 }, { arm: -30, bone: 14, n: 5, long: 33, fan: 46 }]
  .map(({ arm, bone, n, long, fan }, index) => {
    const im = image(128, 128), a = (arm * Math.PI) / 180;
    const at = (t) => [4 + Math.cos(a - 0.5 * t * t + 0.25) * bone * t, 64 - Math.sin(a - 0.5 * t * t + 0.25) * bone * t]; // the arm bends down at its end
    for (let i = 0; i < n; i++) { // the long feathers, the outermost on top
      const t = i / (n - 1), [x, y] = at(0.15 + 0.85 * t);
      feather(im, x, y, arm - fan * (1 - t) - 6, long * (0.5 + 0.5 * Math.pow(t, 0.8)), 3.1, 0.2);
    }
    for (let i = 0; i < n; i++) { // coverts: a short row over their roots
      const t = i / (n - 1), [x, y] = at(0.05 + 0.95 * t);
      feather(im, x, y, arm - fan * 0.8 * (1 - t) - 4, long * (0.22 + 0.16 * t), 2.9, 0.1);
    }
    for (let i = 0; i <= 60; i++) { const [x, y] = at(i / 60); for (const [dx, dy] of [[0, 0], [0, -1], [1, 0], [1, -1]]) put(im, Math.floor(x + dx), Math.floor(y + dy), dy < 0 ? WHITE : PALE); } // the arm
    return save('holy_wing_' + (index + 1), im);
  });

// ---------- the broken halo, as on the statue: 22x22, its middle at (11, 11) ----------
const halo = image(22, 22);
for (let j = 0; j < 18; j++) for (let i = 0; i < 18; i++) {
  const u = i - 8.5, v = j - 8.5, d = Math.hypot(u, v);
  if (d < 7.3 || d > 8.9) continue;
  const angle = (Math.atan2(v, u) * 180) / Math.PI, slip = angle > 95 && angle < 150;
  if (slip && !(angle > 104 && angle < 138)) continue;
  put(halo, 2 + i - (slip ? 2 : 0), 21 - (4 + j - (slip ? 1 : 0)) + 2, d > 8.1 ? GOLD : WHITE);
}
save('holy_halo', halo);

// ---------- lights drawn by adding (black = nothing) ----------
const light = (name, n, at) => {
  const im = image(n, n);
  for (let y = 0; y < n; y++) for (let x = 0; x < n; x++) {
    const u = (x + 0.5) / n * 2 - 1, v = (y + 0.5) / n * 2 - 1;
    put(im, x, y, at(Math.hypot(u, v), Math.atan2(v, u)));
  }
  return save(name, im);
};
const SUN = hex('#fff6d8'), WARM = hex('#ffc873');
/** Brightness k as light: white in the middle, golden as it fades. */
const glow = (k) => mix(WARM, SUN, Math.min(1, k)).map((c) => c * Math.max(0, Math.min(1, k)));
const glare = light('holy_glare', 64, (r) => glow(r >= 1 ? 0 : Math.pow(1 - r, 1.7) * 1.9));
const sun = light('holy_sun', 64, (r) => glow(r >= 1 ? 0 : 0.55 * Math.pow(1 - r, 2.2) + (r < 0.2 ? 1 : r < 0.24 ? 0.45 : 0)));
const RAYS = [[0.1, 0.09, 1], [0.62, 0.05, 0.7], [1.05, 0.11, 0.9], [1.7, 0.06, 0.65], [2.2, 0.1, 1], [2.75, 0.05, 0.6], [3.3, 0.1, 0.85],
  [3.9, 0.07, 0.95], [4.35, 0.05, 0.6], [4.8, 0.11, 0.9], [5.4, 0.06, 0.75], [5.85, 0.08, 0.95]]; // angle, half width, length
const rays = light('holy_rays', 128, (r, a) => {
  let k = 0;
  for (const [at, half, len] of RAYS) {
    let d = Math.abs(a - at) % (2 * Math.PI); d = Math.min(d, 2 * Math.PI - d);
    if (d < half && r < len) k = Math.max(k, (1 - d / half) * Math.pow(1 - r / len, 1.1) * 0.7);
  }
  return glow(k);
});
/** The sun's path on the water: broken glints, denser in the middle; tiles upwards. */
const path_ = image(32, 64);
{
  let seed = 7; const rnd = () => (seed = (seed * 16807) % 2147483647) / 2147483647;
  for (let i = 0; i < 32 * 64; i++) path_.d[i * 4 + 3] = 255;
  for (let n = 0; n < 120; n++) {
    const x = Math.round(16 + (rnd() + rnd() - 1) * 14), y = Math.floor(rnd() * 64), w = 2 + Math.floor(rnd() * 5), k = (0.35 + rnd() * 0.5) * (1 - Math.abs(x - 16) / 18);
    for (let i = 0; i < w; i++) put(path_, x - (w >> 1) + i, y, glow(k));
  }
}
save('holy_path', path_);

// ---------- the water: 16x16, opaque, tiles and loops ----------
// Ripples as in Minecraft's water (drops of light that spread sideways and fade), but bright sky blue: the game's own
// texture is grey, so tinted it can only be dark.
{
  const F = 32, BLEND = 10, im = image(16, 16 * F), LOW = hex('#1fa2f2'), HIGH = hex('#a6ebff');
  let seed = 4242; const rnd = () => (seed = (seed * 16807) % 2147483647) / 2147483647;
  let now = new Float64Array(256), next = new Float64Array(256);
  const store = new Float64Array(256), drop = new Float64Array(256), frames = [];
  for (let n = 0; n < 200 + F + BLEND; n++) {
    for (let x = 0; x < 16; x++) for (let y = 0; y < 16; y++) {
      const i = x + y * 16;
      next[i] = (now[((x + 15) & 15) + y * 16] + now[i] + now[((x + 1) & 15) + y * 16]) / 3.3 + store[i] * 0.8;
    }
    for (let i = 0; i < 256; i++) {
      store[i] = Math.max(0, store[i] + drop[i] * 0.05);
      drop[i] -= 0.1;
      if (rnd() < 0.05) drop[i] = 0.5;
    }
    [now, next] = [next, now];
    if (n >= 200) frames.push(now.map((k) => Math.max(0, Math.min(1, k)) ** 2));
  }
  for (let f = 0; f < F; f++) for (let i = 0; i < 256; i++) {
    const t = f < BLEND ? (f + 1) / (BLEND + 1) : 1, k = frames[f][i] * t + (t < 1 ? frames[F + f][i] * (1 - t) : 0); // the end flows into the start
    put(im, i & 15, (i >> 4) + f * 16, mix(LOW, HIGH, k));
  }
  const block = path.join(dir, '../block');
  fs.writeFileSync(path.join(block, 'holy_water.png'), png(16, 16 * F, im.d));
  fs.writeFileSync(path.join(block, 'holy_water.png.mcmeta'), JSON.stringify({ animation: { frametime: 2 } }) + '\n');
}

// ---------- preview ----------
{
  const W = 1180, H = 560, im = image(W, H);
  for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) put(im, x, y, [110, 170, 225]);
  const blit = (t, X, Y, k, add, flip) => { for (let y = 0; y < t.h * k; y++) for (let x = 0; x < t.w * k; x++) {
    const sx = Math.floor(x / k), p = (Math.floor(y / k) * t.w + (flip ? t.w - 1 - sx : sx)) * 4, a = t.d[p + 3] / 255, q = ((Y + y) * W + X + x) * 4;
    if (X + x < 0 || X + x >= W || Y + y >= H) continue;
    put(im, X + x, Y + y, [0, 1, 2].map((i) => (add ? im.d[q + i] + t.d[p + i] : im.d[q + i] * (1 - a) + t.d[p + i] * a)));
  } };
  for (const w of [...wings].reverse()) { blit(w, 300, 10, 2); blit(w, 300 - 256 + 16, 10, 2, false, true); }
  blit(halo, 262, 40, 4);
  blit(glare, 640, 10, 4, true); blit(sun, 910, 10, 4, true); blit(rays, 640, 280, 2, true); blit(path_, 940, 290, 4, true);
  fs.writeFileSync(path.join(out, 'preview', 'holy.png'), png(W, H, im.d));
}
console.log('ok');
