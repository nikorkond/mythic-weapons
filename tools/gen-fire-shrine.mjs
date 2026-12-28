// The place of Xiuhtecuhtli, the god of fire (LesserGod, GodScene): a small stepped pyramid with a great fire on top.
// Writes data/mythicweapons/structures/fire_god.nbt (Minecraft 1.20.1). It stands in until the user builds their own:
// saving a structure as fire_god replaces it, so do not run this again after that.
// Usage (from the project root): node tools/gen-fire-shrine.mjs <outDir>
import path from 'node:path';
import { saveStructure } from './structure.mjs';

const out = process.argv[2];
if (!out) throw new Error('outDir required');
const C = 10, SIZE = [23, 15, 21]; // the middle at x 10, z 10; the stairs come down towards +x
const blocks = new Map();
const put = (x, y, z, name, props) => blocks.set([x, y, z].join(), { pos: [x, y, z], state: JSON.stringify([`minecraft:${name}`, props ?? {}]) });
const square = (y, half, f) => { for (let u = -half; u <= half; u++) for (let v = -half; v <= half; v++) f(C + u, y, C + v, Math.max(Math.abs(u), Math.abs(v)) === half, Math.abs(u) === half && Math.abs(v) === half); };

// four steps, two blocks each: dark bricks below, a red edge above, golden corners
[[0, 10], [2, 8], [4, 6], [6, 4]].forEach(([y, half]) => {
  square(y, half, (x, h, z) => put(x, h, z, 'polished_blackstone_bricks'));
  square(y + 1, half, (x, h, z, edge, corner) => put(x, h, z, corner ? 'gold_block' : edge ? 'red_nether_bricks' : 'polished_blackstone_bricks'));
  for (const u of [-half, half]) for (const v of [-3, 3]) { put(C + u, y, C + v, 'magma_block'); put(C + v, y, C + u, 'magma_block'); }
});
// a small fire on every corner of the lower three steps
for (const [y, half] of [[2, 10], [4, 8], [6, 6]]) for (const u of [-half, half]) for (const v of [-half, half]) put(C + u, y, C + v, 'campfire', { facing: 'east', lit: 'true', signal_fire: 'false', waterlogged: 'false' });
// the stairs, three wide, between red borders
for (let y = 0; y <= 7; y++) for (let v = -2; v <= 2; v++) {
  const x = C + 12 - y, side = Math.abs(v) === 2;
  for (let h = 0; h < y; h++) put(x, h, C + v, 'polished_blackstone_bricks');
  if (side) put(x, y, C + v, 'red_nether_bricks');
  else put(x, y, C + v, 'polished_blackstone_brick_stairs', { facing: 'west', half: 'bottom', shape: 'straight', waterlogged: 'false' });
}
// the bowl and the heap of fire
square(8, 3, (x, y, z) => put(x, y, z, 'gilded_blackstone'));
square(9, 4, (x, y, z, edge) => put(x, y, z, edge ? 'gold_block' : 'netherrack'));
const fire = { age: '0', east: 'false', north: 'false', south: 'false', up: 'false', west: 'false' };
for (let k = 0; k < 4; k++) {
  square(10 + k, 3 - k, (x, y, z) => put(x, y, z, 'fire', fire));
  if (k < 3) square(10 + k, 2 - k, (x, y, z) => put(x, y, z, 'netherrack'));
}

saveStructure(path.join(out, 'src/main/resources/data/mythicweapons/structures/fire_god.nbt'), SIZE, blocks);
