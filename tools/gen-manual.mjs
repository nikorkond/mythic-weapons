// The Blood Altar Manual: the open book (textures/gui/blood_manual.png, 320x208 in 512x256) and the item (16x16).
// Usage (from the project root): node tools/gen-manual.mjs <outDir>     (outDir "." = this project)
import fs from 'node:fs';
import path from 'node:path';
import { png, hex } from './png.mjs';

const out = process.argv[2];
if (!out) throw new Error('outDir required');
const TEX = path.join(out, 'src/main/resources/assets/mythicweapons/textures');
const canvas = (w, h) => {
  const b = Buffer.alloc(w * h * 4);
  const px = (x, y, c) => { if (c && x >= 0 && y >= 0 && x < w && y < h) { const [r, g, bl] = hex(c); b.set([r, g, bl, 255], (y * w + x) * 4); } };
  const rect = (x, y, rw, rh, c) => { for (let j = 0; j < rh; j++) for (let i = 0; i < rw; i++) px(x + i, y + j, c); };
  return { px, rect, save: (f) => { fs.mkdirSync(path.dirname(f), { recursive: true }); fs.writeFileSync(f, png(w, h, b)); } };
};
const COVER = ['#1c0509', '#34090f', '#4c0e16', '#661520'], PAPER = ['#a98a5c', '#c9ad7b', '#dcc596', '#e8d6ac', '#f0e2bf'];
const GOLD = ['#6b4711', '#a8761f', '#dcaa3a', '#f6d878'], BLOOD = ['#4a0710', '#7c0f1b', '#a81b26'];

// ---- the open book ----
{
  const W = 320, H = 208, { px, rect, save } = canvas(512, 256);
  // the leather cover, its corners cut
  rect(2, 0, W - 4, H, COVER[0]); rect(0, 2, W, H - 4, COVER[0]);
  rect(2, 2, W - 4, H - 4, COVER[2]); rect(2, 2, W - 4, 1, COVER[3]); rect(2, H - 4, W - 4, 2, COVER[1]);
  // the pages under the open ones, three steps
  for (let i = 0; i < 3; i++) rect(7 + i, 7, W - 14 - 2 * i, H - 13 - i, PAPER[i % 2 ? 1 : 0]);
  for (const side of [0, 1]) {
    const x0 = side ? 160 : 10, w = 150;
    rect(x0, 7, w, H - 17, PAPER[4]);
    // a border line inside the page, broken at the corners
    const l = x0 + 4, r = x0 + w - 5, t = 11, b = H - 15;
    for (let x = l + 4; x <= r - 4; x++) { px(x, t, PAPER[1]); px(x, b, PAPER[1]); }
    for (let y = t + 4; y <= b - 4; y++) { px(l, y, PAPER[1]); px(r, y, PAPER[1]); }
    for (const [cx, cy, sx, sy] of [[l, t, 1, 1], [r, t, -1, 1], [l, b, 1, -1], [r, b, -1, -1]]) {
      for (const [i, j] of [[1, 1], [2, 1], [1, 2], [3, 1], [1, 3]]) px(cx + i * sx, cy + j * sy, BLOOD[1]);
      px(cx + 2 * sx, cy + 2 * sy, BLOOD[2]);
    }
    // the page bends down to the spine
    const bend = [PAPER[0], PAPER[1], PAPER[1], PAPER[2], PAPER[2], PAPER[2], PAPER[3], PAPER[3], PAPER[3], PAPER[3]];
    bend.forEach((c, i) => rect(side ? 160 + i : 159 - i, 7, 1, H - 17, c));
    rect(x0, 7, w, 1, PAPER[3]); rect(x0, H - 11, w, 1, PAPER[2]);
  }
  rect(159, 7, 2, H - 17, PAPER[0]);
  // gold corners
  for (const [cx, cy, sx, sy] of [[0, 0, 1, 1], [W - 1, 0, -1, 1], [0, H - 1, 1, -1], [W - 1, H - 1, -1, -1]]) {
    for (let i = 0; i < 14; i++) for (let j = 0; j < 14 - i; j++) {
      if (i + j < 2) continue;
      const edge = i + j === 13, rim = i === 0 || j === 0 || i + j === 2;
      if (i < 6 || j < 6) px(cx + i * sx, cy + j * sy, edge ? GOLD[0] : rim ? GOLD[1] : i + j < 7 ? GOLD[3] : GOLD[2]);
    }
  }
  save(path.join(TEX, 'gui/blood_manual.png'));
}

// ---- the item: a brown leather book, a blood-red blade across it, a red ribbon (the user's own drawing, 2026-12-28) ----
{
  const { px, save } = canvas(16, 16);
  // leather a c d, its edge j l, blade b e f g h, paper i k, red m n o p q
  const C = { a: '#3f2816', b: '#69262d', c: '#5b3928', d: '#724838', e: '#b54b5f', f: '#b83751', g: '#b02a47', h: '#3d0d19', i: '#d6ceb6', j: '#35220f', k: '#bba98c', l: '#1f1208', m: '#730017', n: '#57061a', o: '#990030', p: '#85042d', q: '#8a163d' };
  [
    '................',
    '.......aa.......',
    '..bbb.acdaa.....',
    '..beebbddddaa...',
    '...bfefbcdddda..',
    '...bgfhebbcdcca.',
    '..adbeehfgbcca..',
    '.acddbffhfbcai..',
    '.jacddbefhbakij.',
    '.jlaacdbbbmnkjl.',
    '.jlkkaaccanbjl..',
    '.ljkookaakijl...',
    '..lppoikkijl....',
    '...qpjjikjl.....',
    '..qqolljjl......',
    '..po...ll.......',
  ].forEach((row, y) => [...row].forEach((ch, x) => px(x, y, C[ch])));
  save(path.join(TEX, 'item/blood_altar_manual.png'));
}
