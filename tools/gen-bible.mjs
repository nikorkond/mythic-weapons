// The Bible: the item (16x16) and the pictures of its menu (textures/gui/bible).
// The menu's own pictures (the book, the frame of the map, light and shadow on the walls, statues, chosen icons) were drawn for
// the page "Biblia w grze" and are collected here from its folder; everything of Minecraft's is drawn in the game from its own files.
// Usage (from the project root): node tools/gen-bible.mjs .            only the item
//                                node tools/gen-bible.mjs . <page>     also collects the menu's pictures from the page's folder
import fs from 'node:fs';
import path from 'node:path';
import { execFileSync } from 'node:child_process';
import { png, hex } from './png.mjs';

const [out, page] = process.argv.slice(2);
if (!out) throw new Error('outDir required');
const TEX = path.join(out, 'src/main/resources/assets/mythicweapons/textures');

// ---- the item: the user's drawing (2026-12-30): a leather book with a gold band and a bookmark ----
const COLORS = { a: '#3f2816', b: '#5e510e', c: '#5b3928', d: '#724838', e: '#ffd900', f: '#c9b124', g: '#3d0d19', h: '#d6ceb6', i: '#35220f', j: '#bba98c', k: '#1f1208', l: '#a69649', m: '#917c06', n: '#b29f36' };
const BOOK = `
................
.......aa.......
..bbb.acdaa.....
..beebbddddaa...
...bfefbcdddda..
...befgebbcdcca.
..adbeegfebcca..
.acddbffgfbcah..
.iacddbefgbajhi.
.ikaacdbbbeljik.
.ikjjaaccalbik..
.kijeejaajhik...
..kmmehjjhik....
...fmiihjik.....
..ffekkiik......
..mn...kk.......`.trim().split('\n');
{
  const b = Buffer.alloc(16 * 16 * 4);
  BOOK.forEach((row, y) => {
    if (row.length !== 16) throw new Error('row ' + y);
    [...row].forEach((c, x) => { if (c !== '.') b.set([...hex(COLORS[c]), 255], (y * 16 + x) * 4); });
  });
  fs.writeFileSync(path.join(TEX, 'item/bible.png'), png(16, 16, b));
}

// ---- the menu ----
if (page) {
  const read = (f, w, h, x, y) => execFileSync('ffmpeg', ['-v', 'error', '-i', path.join(page, f), '-vf', `format=rgba,crop=${w}:${h}:${x}:${y}`, '-f', 'rawvideo', '-pix_fmt', 'rgba', '-'], { maxBuffer: 1e8 });
  const dir = path.join(TEX, 'gui/bible');
  fs.mkdirSync(dir, { recursive: true });
  for (const [to, from] of [['book', 'img/book'], ['map', 'img/map'], ['the_holy', 'img/the_holy_big'], ['gods', 'img/gods'], ['insets', 'img/insets'], ['bar', 'img/xpgold'],
    ...[0, 1, 2, 3, 4].map((g) => ['wall' + g, `wall${g}_overlay`])]) fs.copyFileSync(path.join(page, from + '.png'), path.join(dir, to + '.png'));
  // the user's chosen icons that are not Minecraft's, in cells of 18: r t b1 d1 d2 a3 d3 d4, the tick, the scales
  const cells = [...[27, 32, 47, 59, 78, 10, 97, 17, 19].map((i) => [read('img/icons.png', 16, 16, i * 16, 0), 16]), [read('img/symbols.png', 18, 18, 36, 0), 18]];
  const W = cells.length * 18, b = Buffer.alloc(W * 18 * 4);
  cells.forEach(([src, s], k) => { const o = (18 - s) / 2; for (let y = 0; y < s; y++) src.copy(b, ((y + o) * W + k * 18 + o) * 4, y * s * 4, (y + 1) * s * 4); });
  fs.writeFileSync(path.join(dir, 'icons.png'), png(W, 18, b));
}
