// Generates the background of each weapon's stats screen (pixel art, one theme per weapon).
// Usage (from the project root): node tools/gen-gui.mjs <outDir>     (outDir "." = this project)
// Writes src/main/resources/assets/mythicweapons/textures/gui/<id>.png (512x256, panel in the top-left
// 300x212) and preview/gui.png. The layout constants must match client/WeaponScreen.java.
import fs from 'node:fs';
import path from 'node:path';
import { png, hex } from './png.mjs';

const out = process.argv[2];
if (!out) throw new Error('outDir required');
const NS = 'mythicweapons';

// ---------- layout (keep in sync with WeaponScreen.java) ----------
const W = 300, H = 212, TEX_W = 512, TEX_H = 256;
const FRAME = 5;
const TITLE = { x: FRAME, y: FRAME, w: W - FRAME * 2, h: 17 }; // title bar, divider below it
const ITEM_BOX = { x: 9, y: 28, w: 90, h: 80 };
const VICTIMS_BOX = { x: 9, y: 170, w: W - 18, h: 34 };

// ---------- themes ----------
const THEMES = {
  rootspear: {
    frame: ['#140c06', '#3b2414', '#5a3a1e', '#7d5129', '#a06a35', '#c08a4e'],
    bg: ['#0b0f08', '#10160c', '#141c10', '#1a2414'],
    accent: ['#1f5a26', '#2f8433', '#55b443', '#97e266'],
    deco: rootDeco,
  },
  crimson_cleaver: {
    frame: ['#1a0f03', '#4a300a', '#875c17', '#c4902c', '#ecc153', '#fff0a8'],
    bg: ['#0e0305', '#150508', '#1c070b', '#260a10'],
    accent: ['#4e0a14', '#83121f', '#b5202b', '#e3443f'],
    deco: cleaverDeco,
  },
  void_edge: {
    frame: ['#05010f', '#1a0a3d', '#2f1670', '#4d27a8', '#7a4fe0', '#b496ff'],
    bg: ['#05020b', '#09040f', '#0d0716', '#130a20'],
    accent: ['#218e95', '#3fd6d2', '#aefcf1', '#ffffff'],
    deco: voidDeco,
  },
  storm_hammer: {
    frame: ['#08090d', '#2f3644', '#4a5466', '#6d798e', '#98a4b8', '#d3dbe8'],
    bg: ['#0a0c10', '#0f1217', '#13171d', '#1a1f28'],
    accent: ['#6b4c06', '#b9860f', '#eab92a', '#fff07a'],
    deco: stormDeco,
  },
};

// ---------- drawing helpers ----------
function canvas() {
  const buf = Buffer.alloc(TEX_W * TEX_H * 4);
  const set = (x, y, col) => {
    if (x < 0 || y < 0 || x >= W || y >= H || !col) return;
    const o = (y * TEX_W + x) * 4, [r, g, b] = typeof col === 'string' ? hex(col) : col;
    buf[o] = r; buf[o + 1] = g; buf[o + 2] = b; buf[o + 3] = 255;
  };
  const get = (x, y) => { const o = (y * TEX_W + x) * 4; return buf[o + 3] ? [buf[o], buf[o + 1], buf[o + 2]] : null; };
  return { buf, set, get };
}
function hash(...n) {
  let h = 2166136261;
  for (const v of n) { h ^= v | 0; h = Math.imul(h, 16777619); h ^= h >>> 13; }
  return ((h >>> 0) % 10007) / 10007;
}
const inRect = (x, y, r) => x >= r.x && y >= r.y && x < r.x + r.w && y < r.y + r.h;

/** Recessed box: dark top/left edge, light bottom/right edge, darker fill. */
function inset(c, t, r) {
  for (let y = r.y; y < r.y + r.h; y++) for (let x = r.x; x < r.x + r.w; x++) {
    const top = y === r.y || x === r.x, bottom = y === r.y + r.h - 1 || x === r.x + r.w - 1;
    c.set(x, y, top ? t.frame[0] : bottom ? t.frame[2] : hash(x, y, 9) < 0.06 ? t.bg[1] : t.bg[0]);
  }
}

function panel(id) {
  const t = THEMES[id], c = canvas();
  for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) {
    const d = Math.min(x, y, W - 1 - x, H - 1 - y);
    const corner = Math.min(x, W - 1 - x) + Math.min(y, H - 1 - y);
    if (corner < 2) continue; // rounded outer corners stay transparent
    if (d < FRAME) {
      const lit = x < W - 1 - x ? y <= H - 1 - y || x <= H - 1 - y : y < W - 1 - x; // top/left half
      const steps = [0, lit ? 5 : 3, 4, 3, lit ? 2 : 1];
      let s = steps[d];
      if (d >= 2 && d <= 3 && hash(x, y, 1) < 0.08) s -= 1;
      c.set(x, y, t.frame[Math.max(0, s)]);
    } else if (d === FRAME) {
      c.set(x, y, t.frame[0]); // inner outline
    } else {
      const n = hash(x, y, 2);
      c.set(x, y, n < 0.05 ? t.bg[1] : n > 0.97 ? t.bg[3] : t.bg[2]);
    }
  }
  // title bar and divider
  for (let y = TITLE.y + 1; y < TITLE.y + TITLE.h; y++) for (let x = TITLE.x + 1; x < TITLE.x + TITLE.w - 1; x++) {
    c.set(x, y, hash(x, y, 3) < 0.04 ? t.bg[2] : t.bg[3]);
  }
  for (let x = FRAME + 1; x < W - FRAME - 1; x++) {
    c.set(x, TITLE.y + TITLE.h, t.frame[3]);
    c.set(x, TITLE.y + TITLE.h + 1, t.frame[1]);
  }
  inset(c, t, ITEM_BOX);
  inset(c, t, VICTIMS_BOX);
  t.deco(c, t);
  return c;
}

// ---------- theme decorations ----------
function cornerGem(c, cx, cy, ramp, r = 3) {
  for (let y = -r; y <= r; y++) for (let x = -r; x <= r; x++) {
    const m = Math.abs(x) + Math.abs(y);
    if (m > r) continue;
    c.set(cx + x, cy + y, m === r ? '#000000' : x + y < 0 ? ramp[3] : x + y === 0 ? ramp[2] : ramp[1]);
  }
}
const corners = () => [[2, 2], [W - 3, 2], [2, H - 3], [W - 3, H - 3]];

function rootDeco(c, t) {
  // a vine running along the frame, with leaves poking into the panel
  const along = [];
  for (let x = 3; x < W - 3; x++) { along.push([x, 2 + Math.round(Math.sin(x / 5) * 1.4), 'top', x]); along.push([x, H - 3 - Math.round(Math.sin(x / 5 + 2) * 1.4), 'bottom', x]); }
  for (let y = 3; y < H - 3; y++) { along.push([2 + Math.round(Math.sin(y / 5 + 1) * 1.4), y, 'left', y]); along.push([W - 3 - Math.round(Math.sin(y / 5 + 3) * 1.4), y, 'right', y]); }
  for (const [x, y, side, k] of along) {
    c.set(x, y, hash(k, 4) < 0.5 ? t.accent[1] : t.accent[2]);
    if (k % 29 === 13) { // leaf pointing inward and slanting along the frame
      const [dx, dy] = { top: [0, 1], bottom: [0, -1], left: [1, 0], right: [-1, 0] }[side];
      const [px, py] = [dy, dx]; // sideways
      const widths = [0, 1, 1, 2, 2, 2, 1, 1, 0];
      widths.forEach((wdt, i) => {
        const slant = Math.floor(i / 2);
        for (let s = -wdt; s <= wdt; s++) {
          const col = s === 0 ? t.accent[1] : s < 0 ? t.accent[3] : t.accent[2]; // dark vein in the middle
          c.set(x + dx * (i + 2) + px * (s + slant), y + dy * (i + 2) + py * (s + slant), col);
        }
        c.set(x + dx * (i + 2) + px * (-wdt - 1 + slant), y + dy * (i + 2) + py * (-wdt - 1 + slant), '#0b0f08');
        c.set(x + dx * (i + 2) + px * (wdt + 1 + slant), y + dy * (i + 2) + py * (wdt + 1 + slant), '#0b0f08');
      });
    }
  }
  for (const [x, y] of corners()) cornerGem(c, x, y, t.accent, 4);
}

function cleaverDeco(c, t) {
  // blood dripping from the frame under the title bar and from the bottom of the top frame
  const y0 = TITLE.y + TITLE.h + 2;
  for (let x = FRAME + 6; x < W - FRAME - 6; x += 9 + Math.floor(hash(x, 5) * 14)) {
    if (x > ITEM_BOX.x - 2 && x < ITEM_BOX.x + ITEM_BOX.w + 2 && hash(x, 7) < 0.5) continue;
    const len = 1 + Math.floor(hash(x, 6) * 4);
    for (let i = 0; i < len; i++) { c.set(x, y0 + i, t.accent[2]); c.set(x + 1, y0 + i, t.accent[1]); }
    // the drop: 4 wide, lit on the left
    const d = y0 + len;
    for (const [dx, dy, k] of [[0, 0, 3], [1, 0, 2], [-1, 1, 2], [0, 1, 3], [1, 1, 2], [2, 1, 1], [-1, 2, 1], [0, 2, 2], [1, 2, 1], [2, 2, 0], [0, 3, 1], [1, 3, 0]]) c.set(x + dx, d + dy, t.accent[k]);
    c.set(x, d + 1, '#ff9a8a'); // shine
  }
  // red gems set into the frame
  for (let x = 30; x < W - 20; x += 60) { cornerGem(c, x, 2, t.accent, 2); cornerGem(c, x, H - 3, t.accent, 2); }
  for (const [x, y] of corners()) cornerGem(c, x, y, t.accent, 4);
}

function voidDeco(c, t) {
  // starfield inside the panel (not over the boxes)
  for (let y = FRAME + 1; y < H - FRAME - 1; y++) for (let x = FRAME + 1; x < W - FRAME - 1; x++) {
    if (inRect(x, y, ITEM_BOX) || inRect(x, y, VICTIMS_BOX) || inRect(x, y, TITLE)) continue;
    const h = hash(x, y, 7);
    if (h < 0.004) {
      c.set(x, y, t.accent[2]);
      if (hash(x, y, 8) < 0.35) { c.set(x - 1, y, t.accent[0]); c.set(x + 1, y, t.accent[0]); c.set(x, y - 1, t.accent[0]); c.set(x, y + 1, t.accent[0]); }
    } else if (h < 0.009) c.set(x, y, t.frame[3]);
  }
  // cyan rift crystals in the frame
  for (let x = 40; x < W - 20; x += 55) { cornerGem(c, x, 2, t.accent, 2); cornerGem(c, x, H - 3, t.accent, 2); }
  for (const [x, y] of corners()) cornerGem(c, x, y, t.accent, 4);
}

function stormDeco(c, t) {
  // brushed metal lines in the background
  for (let y = FRAME + 1; y < H - FRAME - 1; y++) for (let x = FRAME + 1; x < W - FRAME - 1; x++) {
    if (inRect(x, y, ITEM_BOX) || inRect(x, y, VICTIMS_BOX) || inRect(x, y, TITLE)) continue;
    if (y % 4 === 0 && hash(Math.floor(x / 9), y, 3) < 0.4) c.set(x, y, t.bg[3]);
  }
  // rivets along the frame
  const rivet = (x, y) => { c.set(x, y, t.frame[5]); c.set(x + 1, y, t.frame[3]); c.set(x, y + 1, t.frame[3]); c.set(x + 1, y + 1, t.frame[0]); };
  for (let x = 14; x < W - 14; x += 16) { rivet(x, 1); rivet(x, H - 4); }
  for (let y = 18; y < H - 14; y += 16) { rivet(1, y); rivet(W - 4, y); }
  // lightning bolts in the corners
  const bolt = [[3, 0], [4, 0], [2, 1], [3, 1], [1, 2], [2, 2], [1, 3], [2, 3], [3, 3], [4, 3], [3, 4], [2, 5], [1, 6]];
  for (const [cx, cy, fx] of [[1, 1, 1], [W - 6, 1, -1], [1, H - 8, 1], [W - 6, H - 8, -1]]) {
    for (const [x, y] of bolt) {
      const px = fx > 0 ? cx + x : cx + 4 - x;
      c.set(px, cy + y, y < 3 ? t.accent[3] : t.accent[2]);
    }
  }
}

// ---------- write ----------
const guiDir = path.join(out, 'src', 'main', 'resources', 'assets', NS, 'textures', 'gui');
const prevDir = path.join(out, 'preview');
fs.mkdirSync(guiDir, { recursive: true });
fs.mkdirSync(prevDir, { recursive: true });
const panels = [];
for (const id of Object.keys(THEMES)) {
  const c = panel(id);
  fs.writeFileSync(path.join(guiDir, `${id}.png`), png(TEX_W, TEX_H, c.buf));
  panels.push(c);
}
// preview: the four panels in a 2x2 grid at 2x scale
{
  const Z = 2, G = 8, SW = (W * Z + G) * 2 + G, SH = (H * Z + G) * 2 + G, sheet = Buffer.alloc(SW * SH * 4);
  for (let i = 0; i < SW * SH; i++) { sheet[i * 4] = 40; sheet[i * 4 + 1] = 40; sheet[i * 4 + 2] = 46; sheet[i * 4 + 3] = 255; }
  panels.forEach((c, n) => {
    const ox = G + (n % 2) * (W * Z + G), oy = G + Math.floor(n / 2) * (H * Z + G);
    for (let y = 0; y < H * Z; y++) for (let x = 0; x < W * Z; x++) {
      const col = c.get(Math.floor(x / Z), Math.floor(y / Z));
      if (!col) continue;
      const o = ((oy + y) * SW + ox + x) * 4;
      sheet[o] = col[0]; sheet[o + 1] = col[1]; sheet[o + 2] = col[2];
    }
  });
  fs.writeFileSync(path.join(prevDir, 'gui.png'), png(SW, SH, sheet));
}
console.log('ok', Object.keys(THEMES).join(', '));
