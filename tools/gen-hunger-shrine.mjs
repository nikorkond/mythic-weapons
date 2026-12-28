// The place of Nestis, the goddess of fasting (LesserGod, GodScene): a giant's table with one huge empty bowl on it,
// a spoon nobody uses and the bones of the last fish.
// Writes data/mythicweapons/structures/hunger_god.nbt (Minecraft 1.20.1). It stands in until the user builds their own:
// saving a structure as hunger_god replaces it, so do not run this again after that.
// Usage (from the project root): node tools/gen-hunger-shrine.mjs <outDir>
import path from 'node:path';
import { saveStructure } from './structure.mjs';

const out = process.argv[2];
if (!out) throw new Error('outDir required');
const SIZE = [17, 21, 35], MID = 17, TOP = 3; // the front is towards +x; TOP: the table top
const blocks = new Map();
const put = (x, y, z, name, props) => blocks.set([x, y, z].join(), { pos: [x, y, z], state: JSON.stringify([`minecraft:${name}`, props ?? {}]) });
const fill = (x0, y0, z0, x1, y1, z1, f) => { for (let x = x0; x <= x1; x++) for (let y = y0; y <= y1; y++) for (let z = z0; z <= z1; z++) f(x, y, z); };
const both = (f) => { f((z) => z); f((z) => 2 * MID - z); }; // the same at both ends of the table

// the floor: white stone, a purple line inside its edge
fill(0, 0, 0, 16, 0, 34, (x, y, z) => {
  const edge = Math.min(x, 16 - x, z, 34 - z);
  put(x, y, z, edge === 1 ? 'purple_terracotta' : edge === 0 ? 'quartz_bricks' : 'smooth_quartz');
});
// the table: thick legs under a heavy top
both((m) => { for (const z of [3, 11]) for (const x of [3, 12]) fill(x, 1, z, x + 1, TOP - 1, z + 1, (a, b, c) => put(a, b, m(c), 'dark_oak_log', { axis: 'y' })); });
fill(2, TOP, 1, 14, TOP, 33, (x, y, z) => put(x, y, z, x === 2 || x === 14 || z === 1 || z === 33 ? 'dark_oak_planks' : 'spruce_planks'));
// the cloth across the middle, hanging down in front
fill(2, TOP, MID - 5, 15, TOP, MID + 5, (x, y, z) => put(x, y, z, Math.abs(z - MID) === 5 ? 'magenta_wool' : 'purple_wool'));
for (let v = -5; v <= 5; v++) for (let y = Math.abs(v) >= 4 ? 2 : 1; y < TOP; y++) put(15, y, MID + v, Math.abs(v) === 5 || y === 1 || (y === 2 && Math.abs(v) === 4) ? 'magenta_wool' : 'purple_wool');

// the bowl, turned to you so that you see there is nothing in it
const R = 7.9, TILT = (16 * Math.PI) / 180, B = [9, TOP + 8, MID], n = [Math.cos(TILT), Math.sin(TILT)];
fill(0, TOP + 1, MID - 9, 16, SIZE[1] - 1, MID + 9, (x, y, z) => {
  const p = [x - B[0], y - B[1], z - B[2]], r = Math.hypot(...p), up = p[0] * n[0] + p[1] * n[1];
  if (r > R || r < R - 2 || up > 0.5) return;
  if (up > -0.6) put(x, y, z, 'stripped_oak_wood', { axis: 'y' });
  else put(x, y, z, r > R - 1 ? 'spruce_planks' : 'dark_oak_planks');
});
// two white stones keep it from rolling away
for (const s of [-1, 1]) fill(10, TOP + 1, 4, 13, TOP + 2, 6, (x, y, v) => { if (y === TOP + 1 || v > 4) put(x, y, MID + s * v, 'quartz_bricks'); });

// at one end the fish, eaten to the bone: tail, spine, ribs, head
const bone = (z, y0, y1, axis = 'y') => { for (let y = y0; y <= y1; y++) put(12, TOP + y, z, 'bone_block', { axis }); };
for (let z = 2; z <= 7; z++) bone(z, 4, 4, 'z');
bone(1, 2, 3); bone(1, 5, 6); bone(3, 2, 6); bone(5, 1, 7); bone(7, 2, 6); bone(8, 3, 5);
put(12, TOP + 5, 7, 'coal_block'); // the eye
// at the other end the spoon, standing in a stone
const spoon = 2 * MID - 4, wood = (y, z) => put(12, TOP + y, z, 'stripped_oak_wood', { axis: 'y' });
for (let y = 2; y <= 8; y++) wood(y, spoon);
for (let y = 7; y <= 11; y++) for (const v of [-1, 0, 1]) if (v === 0 || (y > 7 && y < 11)) wood(y, spoon + v);
fill(11, TOP + 1, spoon - 1, 13, TOP + 1, spoon + 1, (x, y, z) => put(x, y, z, 'quartz_bricks'));
// candles that nobody lit
both((m) => { for (const [z, c] of [[2, '3'], [6, '4'], [10, '2']]) put(14, TOP + 1, m(z), 'purple_candle', { candles: c, lit: 'false', waterlogged: 'false' }); });

saveStructure(path.join(out, 'src/main/resources/data/mythicweapons/structures/hunger_god.nbt'), SIZE, blocks);
