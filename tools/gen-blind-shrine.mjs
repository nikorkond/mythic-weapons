// The place of Alyg, the god of blindness (LesserGod, GodScene): an eclipse. A black ball hangs before a golden sun and
// only the rim and the rays are left of the light: what you go blind from when you look at it.
// Writes data/mythicweapons/structures/blind_god.nbt (Minecraft 1.20.1). It stands in until the user builds their own:
// saving a structure as blind_god replaces it, so do not run this again after that.
// Usage (from the project root): node tools/gen-blind-shrine.mjs <outDir>
import path from 'node:path';
import { saveStructure } from './structure.mjs';

const out = process.argv[2];
if (!out) throw new Error('outDir required');
const SIZE = [21, 29, 31], MID = 15, UP = 14; // the front is towards +x; UP: the height of the sun's middle
const blocks = new Map();
const put = (x, y, z, name, props) => blocks.set([x, y, z].join(), { pos: [x, y, z], state: JSON.stringify([`minecraft:${name}`, props ?? {}]) });
const fill = (x0, y0, z0, x1, y1, z1, f) => { for (let x = x0; x <= x1; x++) for (let y = y0; y <= y1; y++) for (let z = z0; z <= z1; z++) f(x, y, z); };

// the floor: a round white stone, and on it the black shadow with a golden rim
fill(0, 0, 0, 20, 0, 30, (x, y, z) => {
  const r = Math.hypot(x - 10, (z - MID) * 0.7), shade = Math.hypot(x - 10, z - MID);
  if (r > 10.6) return;
  put(x, y, z, shade < 5.5 ? 'black_concrete' : shade < 6.5 ? 'gold_block' : r > 9.4 ? 'quartz_bricks' : 'smooth_quartz');
});
// the sun: a flat disc; around the black ball a bright rim, then gold, then the rays, pointed, every second one short
const SUN = 7, R = 10.5, STEP = Math.PI / 8;
fill(SUN, 0, 0, SUN, SIZE[1] - 1, 30, (x, y, z) => {
  const r = Math.hypot(y - UP, z - MID), a = Math.atan2(z - MID, y - UP), i = Math.round(a / STEP);
  if (r <= R) return put(x, y, z, r > R - 1.1 ? 'gold_block' : 'ochre_froglight', r > R - 1.1 ? {} : { axis: 'x' });
  const long = i % 4 === 0 ? 4.6 : i % 2 === 0 ? 4.6 : 2.4, left = 1 - (r - R) / long;
  if (left > 0 && Math.abs(Math.sin(a - i * STEP)) * r <= 1.5 * left) put(x, y, z, 'gold_block');
});
// the black ball before it
fill(SUN + 1, 0, 0, SUN + 8, SIZE[1] - 1, 30, (x, y, z) => {
  if (Math.hypot((x - SUN - 1) * 1.3, y - UP, z - MID) <= 8.4) put(x, y, z, 'black_concrete');
});
// the white foot it stands on
fill(SUN - 2, 1, MID - 3, SUN + 2, 2, MID + 3, (x, y, z) => { if (y === 1 || (Math.abs(z - MID) < 3 && x > SUN - 2 && x < SUN + 2)) put(x, y, z, y === 1 ? 'quartz_bricks' : 'smooth_quartz'); });
// stones that once counted the hours by the sun, lower and lower towards you; the candles on them are out
for (const s of [-1, 1]) for (const [x, v, h] of [[9, 13, 7], [14, 12, 5], [18, 8, 3]]) {
  for (let y = 1; y <= h; y++) put(x, y, MID + s * v, y === h ? 'chiseled_quartz_block' : 'quartz_pillar', y === h ? {} : { axis: 'y' });
  put(x, h + 1, MID + s * v, 'black_candle', { candles: String(1 + (h % 4)), lit: 'false', waterlogged: 'false' });
}

saveStructure(path.join(out, 'src/main/resources/data/mythicweapons/structures/blind_god.nbt'), SIZE, blocks);
