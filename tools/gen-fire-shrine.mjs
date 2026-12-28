// The place of Xiuhtecuhtli, the god of fire (LesserGod, GodScene): a small stepped pyramid with a great fire on top.
// Writes data/mythicweapons/structures/fire_god.nbt (Minecraft 1.20.1). It stands in until the user builds their own:
// saving a structure as fire_god replaces it, so do not run this again after that.
// Usage (from the project root): node tools/gen-fire-shrine.mjs <outDir>
import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';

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

// ---------- NBT ----------
const str = (s) => { const b = Buffer.from(s), n = Buffer.alloc(2); n.writeUInt16BE(b.length); return Buffer.concat([n, b]); };
const int = (v) => { const b = Buffer.alloc(4); b.writeInt32BE(v); return b; };
const tag = (type, name, payload) => Buffer.concat([Buffer.from([type]), str(name), payload]);
const list = (type, items) => Buffer.concat([Buffer.from([items.length ? type : 0]), int(items.length), ...items]);
const END = Buffer.from([0]), compound = (...tags) => Buffer.concat([...tags, END]);
const all = [];
for (let x = 0; x < SIZE[0]; x++) for (let y = 0; y < SIZE[1]; y++) for (let z = 0; z < SIZE[2]; z++) all.push(blocks.get([x, y, z].join()) ?? { pos: [x, y, z], state: '["minecraft:air",{}]' });
if (blocks.size !== all.filter((b) => !b.state.includes(':air')).length) throw new Error('a block outside the size');
const palette = [...new Set(all.map((b) => b.state))];
const root = compound(
  tag(3, 'DataVersion', int(3465)),
  tag(9, 'size', list(3, SIZE.map(int))),
  tag(9, 'entities', list(10, [])),
  tag(9, 'palette', list(10, palette.map((s) => {
    const [name, props] = JSON.parse(s), keys = Object.keys(props);
    return compound(tag(8, 'Name', str(name)), ...(keys.length ? [tag(10, 'Properties', compound(...keys.map((k) => tag(8, k, str(props[k])))))] : []));
  }))),
  tag(9, 'blocks', list(10, all.map((b) => compound(tag(9, 'pos', list(3, b.pos.map(int))), tag(3, 'state', int(palette.indexOf(b.state))))))));
const file = path.join(out, 'src/main/resources/data/mythicweapons/structures/fire_god.nbt');
fs.writeFileSync(file, zlib.gzipSync(Buffer.concat([Buffer.from([10]), str(''), root])));
console.log('ok', file, blocks.size, 'blocks');
