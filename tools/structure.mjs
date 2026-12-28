// Writes a Minecraft 1.20.1 structure file (.nbt) from a map of blocks; used by the gods' shrines (gen-*-shrine.mjs).
import fs from 'node:fs';
import zlib from 'node:zlib';

const str = (s) => { const b = Buffer.from(s), n = Buffer.alloc(2); n.writeUInt16BE(b.length); return Buffer.concat([n, b]); };
const int = (v) => { const b = Buffer.alloc(4); b.writeInt32BE(v); return b; };
const tag = (type, name, payload) => Buffer.concat([Buffer.from([type]), str(name), payload]);
const list = (type, items) => Buffer.concat([Buffer.from([items.length ? type : 0]), int(items.length), ...items]);
const END = Buffer.from([0]), compound = (...tags) => Buffer.concat([...tags, END]);

/** size [x, y, z]; blocks: Map 'x,y,z' -> { pos, state: JSON of ['minecraft:id', properties] }. Everything else is air. */
export function saveStructure(file, size, blocks) {
  const all = [];
  for (let x = 0; x < size[0]; x++) for (let y = 0; y < size[1]; y++) for (let z = 0; z < size[2]; z++) all.push(blocks.get([x, y, z].join()) ?? { pos: [x, y, z], state: '["minecraft:air",{}]' });
  if (blocks.size !== all.filter((b) => !b.state.includes(':air')).length) throw new Error('a block outside the size');
  const palette = [...new Set(all.map((b) => b.state))];
  const root = compound(
    tag(3, 'DataVersion', int(3465)),
    tag(9, 'size', list(3, size.map(int))),
    tag(9, 'entities', list(10, [])),
    tag(9, 'palette', list(10, palette.map((s) => {
      const [name, props] = JSON.parse(s), keys = Object.keys(props);
      return compound(tag(8, 'Name', str(name)), ...(keys.length ? [tag(10, 'Properties', compound(...keys.map((k) => tag(8, k, str(props[k])))))] : []));
    }))),
    tag(9, 'blocks', list(10, all.map((b) => compound(tag(9, 'pos', list(3, b.pos.map(int))), tag(3, 'state', int(palette.indexOf(b.state))))))));
  fs.writeFileSync(file, zlib.gzipSync(Buffer.concat([Buffer.from([10]), str(''), root])));
  console.log('ok', file, blocks.size, 'blocks');
}
