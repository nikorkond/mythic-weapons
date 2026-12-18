// Converts a structure .nbt saved in Minecraft 26.x (Fabric) into the Minecraft 1.20.1 format
// so the Forge mod can load it with /place template.
//
//   node tools/structure-26-to-1201.mjs <in.nbt> <out.nbt>
//
// What changes between the formats (seen in a 26.3 file):
// - palette entries use `id` / `properties` instead of `Name` / `Properties`;
// - some blocks are new or renamed (see BLOCKS);
// - block entity data uses newer layouts, so it is reduced to just its `id`
//   (empty containers, blank signs and plain banners look the same that way);
// - item frames store `block_pos` and lowercase item `count`.
import fs from "node:fs";
import zlib from "node:zlib";

const DATA_VERSION_1201 = 3465;

/** 26.x block id -> 1.20.1 block id (properties stay; they match for these blocks). */
const BLOCKS = {
  "minecraft:iron_chain": "minecraft:chain",
  "minecraft:waxed_lightning_rod": "minecraft:lightning_rod",
  "minecraft:copper_bulb": "minecraft:redstone_lamp",
  "minecraft:waxed_copper_bulb": "minecraft:redstone_lamp",
};
for (const age of ["", "exposed_", "weathered_", "oxidized_"]) {
  for (const wax of ["", "waxed_"]) {
    BLOCKS[`minecraft:${wax}${age}copper_trapdoor`] = "minecraft:iron_trapdoor";
    BLOCKS[`minecraft:${wax}${age}copper_door`] = "minecraft:iron_door";
    BLOCKS[`minecraft:${wax}${age}copper_bulb`] = "minecraft:redstone_lamp";
    BLOCKS[`minecraft:${wax}${age}copper_grate`] = "minecraft:iron_bars";
    BLOCKS[`minecraft:${wax}${age}chiseled_copper`] = `minecraft:${wax}${age}cut_copper`;
    BLOCKS[`minecraft:${wax}${age}lightning_rod`] = "minecraft:lightning_rod";
    BLOCKS[`minecraft:${wax}${age}copper_chain`] = "minecraft:chain";
  }
}
/** Properties a 1.20.1 block does not have, per replacement block. */
const DROP_PROPS = {
  "minecraft:redstone_lamp": ["powered"],
  "minecraft:iron_bars": [],
};
/** Items that do not exist in 1.20.1. */
const ITEMS = {
  "minecraft:music_disc_creator_music_box": "minecraft:music_disc_cat",
  "minecraft:music_disc_creator": "minecraft:music_disc_pigstep",
  "minecraft:music_disc_precipice": "minecraft:music_disc_otherside",
};

// ---- typed NBT (each value is {t: tagType, v: value}) ----
function read(buf) {
  let p = 0;
  const str = () => { const n = buf.readUInt16BE(p); p += 2; const s = buf.toString("utf8", p, p + n); p += n; return s; };
  function val(t) {
    switch (t) {
      case 1: return buf.readInt8(p++);
      case 2: { const v = buf.readInt16BE(p); p += 2; return v; }
      case 3: { const v = buf.readInt32BE(p); p += 4; return v; }
      case 4: { const v = buf.readBigInt64BE(p); p += 8; return v; }
      case 5: { const v = buf.readFloatBE(p); p += 4; return v; }
      case 6: { const v = buf.readDoubleBE(p); p += 8; return v; }
      case 7: { const n = buf.readInt32BE(p); p += 4; const v = buf.subarray(p, p + n); p += n; return v; }
      case 8: return str();
      case 9: { const et = buf[p++]; const n = buf.readInt32BE(p); p += 4; const a = []; for (let i = 0; i < n; i++) a.push({ t: et, v: val(et) }); return { et, a }; }
      case 10: { const o = new Map(); for (;;) { const tt = buf[p++]; if (tt === 0) break; const k = str(); o.set(k, { t: tt, v: val(tt) }); } return o; }
      case 11: { const n = buf.readInt32BE(p); p += 4; const a = []; for (let i = 0; i < n; i++) { a.push(buf.readInt32BE(p)); p += 4; } return a; }
      case 12: { const n = buf.readInt32BE(p); p += 4; const a = []; for (let i = 0; i < n; i++) { a.push(buf.readBigInt64BE(p)); p += 8; } return a; }
      default: throw new Error("unknown tag " + t);
    }
  }
  const t = buf[p++]; const name = str();
  return { name, root: { t, v: val(t) } };
}
function write(name, root) {
  const parts = [];
  const b = (n) => { const x = Buffer.alloc(n); parts.push(x); return x; };
  const str = (s) => { const d = Buffer.from(s, "utf8"); b(2).writeUInt16BE(d.length); parts.push(d); };
  function val(t, v) {
    switch (t) {
      case 1: b(1).writeInt8(v); break;
      case 2: b(2).writeInt16BE(v); break;
      case 3: b(4).writeInt32BE(v); break;
      case 4: b(8).writeBigInt64BE(v); break;
      case 5: b(4).writeFloatBE(v); break;
      case 6: b(8).writeDoubleBE(v); break;
      case 7: b(4).writeInt32BE(v.length); parts.push(Buffer.from(v)); break;
      case 8: str(v); break;
      case 9: { const et = v.a.length ? v.et : (v.et || 0); b(1).writeUInt8(et); b(4).writeInt32BE(v.a.length); for (const e of v.a) val(et, e.v); break; }
      case 10: for (const [k, e] of v) { b(1).writeUInt8(e.t); str(k); val(e.t, e.v); } b(1).writeUInt8(0); break;
      case 11: b(4).writeInt32BE(v.length); for (const x of v) b(4).writeInt32BE(x); break;
      case 12: b(4).writeInt32BE(v.length); for (const x of v) b(8).writeBigInt64BE(x); break;
    }
  }
  b(1).writeUInt8(root.t); str(name); val(root.t, root.v);
  return Buffer.concat(parts);
}
const S = (v) => ({ t: 8, v });
const B = (v) => ({ t: 1, v });
const I = (v) => ({ t: 3, v });
const F = (v) => ({ t: 5, v });
const compound = (entries) => ({ t: 10, v: new Map(entries) });

// ---- conversion ----
const [, , inPath, outPath] = process.argv;
if (!inPath || !outPath) { console.error("usage: node tools/structure-26-to-1201.mjs <in.nbt> <out.nbt>"); process.exit(1); }
const { name, root } = read(zlib.gunzipSync(fs.readFileSync(inPath)));
const tag = root.v;
const report = { renamed: {}, beStripped: {}, items: {}, warnings: [] };

// palette
const palette = tag.get("palette").v.a;
for (const entry of palette) {
  const m = entry.v;
  const idTag = m.get("id") ?? m.get("Name");
  let id = idTag.v;
  const props = m.get("properties") ?? m.get("Properties");
  if (BLOCKS[id]) { report.renamed[`${id} -> ${BLOCKS[id]}`] = (report.renamed[`${id} -> ${BLOCKS[id]}`] || 0) + 1; id = BLOCKS[id]; }
  if (props && DROP_PROPS[id]) for (const k of DROP_PROPS[id]) props.v.delete(k);
  const fresh = new Map([["Name", S(id)]]);
  if (props && props.v.size) fresh.set("Properties", props);
  entry.v = fresh;
}

// block entities: keep only the id; warn if a sign had text or a container had items
for (const block of tag.get("blocks").v.a) {
  const nbt = block.v.get("nbt");
  if (!nbt) continue;
  const id = nbt.v.get("id")?.v;
  const items = nbt.v.get("Items");
  if (items && items.v.a && items.v.a.length) report.warnings.push(`${id} with ${items.v.a.length} item stack(s) emptied`);
  for (const side of ["front_text", "back_text"]) {
    const msgs = nbt.v.get(side)?.v.get("messages")?.v.a ?? [];
    if (msgs.some((x) => typeof x.v === "string" ? x.v !== "" : true)) report.warnings.push(`${id}: sign text lost`);
  }
  if (nbt.v.has("patterns")) report.warnings.push(`${id}: banner pattern lost`);
  block.v.set("nbt", compound([["id", S(id)]]));
  report.beStripped[id] = (report.beStripped[id] || 0) + 1;
}

// entities: item frames (and glow item frames); other entities are kept as they are, with a warning
const entities = tag.get("entities").v.a;
for (const ent of entities) {
  const nbt = ent.v.get("nbt").v;
  const id = nbt.get("id").v;
  if (id === "minecraft:item_frame" || id === "minecraft:glow_item_frame") {
    const bp = nbt.get("block_pos");
    if (bp) {
      const [x, y, z] = bp.v;
      nbt.delete("block_pos");
      nbt.set("TileX", I(x)); nbt.set("TileY", I(y)); nbt.set("TileZ", I(z));
    }
    const fd = nbt.get("fall_distance");
    if (fd) { nbt.delete("fall_distance"); nbt.set("FallDistance", F(Number(fd.v))); }
    const item = nbt.get("Item");
    if (item) {
      const itemId = item.v.get("id").v;
      const newId = ITEMS[itemId] ?? itemId;
      if (newId !== itemId) report.items[`${itemId} -> ${newId}`] = 1;
      const count = item.v.get("count")?.v ?? item.v.get("Count")?.v ?? 1;
      nbt.set("Item", compound([["id", S(newId)], ["Count", B(Number(count))]]));
    }
  } else {
    report.warnings.push(`entity ${id} kept unchanged (may not load in 1.20.1)`);
  }
}

tag.set("DataVersion", I(DATA_VERSION_1201));
fs.writeFileSync(outPath, zlib.gzipSync(write(name, root)));

const size = tag.get("size").v.a.map((e) => e.v).join("×");
console.log(`saved ${outPath} (${size}, ${tag.get("blocks").v.a.length} blocks, ${entities.length} entities)`);
for (const [k, n] of Object.entries(report.renamed)) console.log(`  block ${k}`);
for (const k of Object.keys(report.items)) console.log(`  item  ${k}`);
console.log(`  block entities reduced to id: ${Object.entries(report.beStripped).map(([k, n]) => `${k.replace("minecraft:", "")} ${n}`).join(", ")}`);
for (const w of report.warnings) console.log(`  WARNING: ${w}`);
