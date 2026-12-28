// Holy Water (item/HolyWaterItem), three sizes, 16x16: the user's three pictures (a vial with a cross on a cord, a round
// bottle, a jug) drawn again on the small grid in their own colours.
// Usage (from the project root): node tools/gen-holy-water.mjs <outDir>     (outDir "." = this project)
import fs from 'node:fs';
import path from 'node:path';
import { png, hex } from './png.mjs';

const out = process.argv[2];
if (!out) throw new Error('outDir required');
const C = {
  n: '#6f4334', c: '#a07050', C: '#dda466',                               // cork
  w: '#f7fafc', g: '#c4d9e4', G: '#8aacc1', k: '#cfe4ee',                 // glass, k: nothing in it, you see through
  d: '#46739a', a: '#4a9ed6', A: '#54bbe1', b: '#8cf0f6',                 // water, dark to bright
  o: '#d09334', y: '#f6ce5f', Y: '#fdf0b0',                               // gold
  r: '#7a4c38', R: '#af7648', s: '#9a9498', S: '#5b5058',                 // the cord, the grey cross
  h: '#c8e2e1', t: '#a2c8ca', T: '#7eaab1', v: '#5f8997', V: '#48657b',   // the jug, light to dark
};
const SEE_THROUGH = { k: 70 }; // alpha, the rest is solid
const ART = {
  small: [
    '....cCCc........',
    '....nCcn........',
    '..wwggggGG......',
    '...GnccnG.......',
    '...gnccnGrr.....',
    '...wkkkkG..r....',
    '...wkwkkG..R....',
    '...gbwbbG..y....',
    '...gawbAG.yYo...',
    '...gawaAG..y....',
    '...gaaAbG..o....',
    '...gaabbG.......',
    '...gAabbG.......',
    '...GaAbbG.......',
    '....GAbG........',
    '.....GG.........',
  ],
  medium: [
    '......CcCn......',
    '......nccn......',
    '.....wnccnG.....',
    '.....gwgggG.....',
    '......GkkG......',
    '......wnnG......',
    '.....wkkkkG.....',
    '....wwkkkkgG....',
    '...wSkkkkkkSG...',
    '..wdbSbbbbSbdG..',
    '.wdabbSbbSbbadG.',
    '.gdaaAASSAbAadG.',
    '.gdaaAsssSAbadG.',
    '.GdaaAAsSAbbadG.',
    '..GdaaAsSbbadG..',
    '...GGGGGGGGGG...',
  ],
  large: [
    '.....cCcCcn.....',
    '.....nCcccn.....',
    '....hyYyyooV....',
    '..ht.vTTTTv.hT..',
    '.h..VTttTTvV..T.',
    '.tT.vttttTTv.vv.',
    '..TohhttttTTov..',
    '..TtyywyyooovV..',
    '..VThtttTTTvvV..',
    '..VThttyotTTvV..',
    '..VTttyYyoTvvV..',
    '...VTttyoTTvV...',
    '...VvTtyoTvvV...',
    '....VoTTTvoV....',
    '.....yYyyoo.....',
    '....VTtTvvvV....',
  ],
};
for (const [size, rows] of Object.entries(ART)) {
  const img = Buffer.alloc(16 * 16 * 4);
  if (rows.length !== 16) throw new Error(size + ': ' + rows.length + ' rows');
  rows.forEach((row, y) => {
    if (row.length !== 16) throw new Error(`${size} row ${y}: ${row.length}`);
    [...row].forEach((ch, x) => {
      if (ch === '.') return;
      if (!C[ch]) throw new Error('colour ' + ch);
      img.set([...hex(C[ch]), SEE_THROUGH[ch] ?? 255], (y * 16 + x) * 4);
    });
  });
  fs.writeFileSync(path.join(out, `src/main/resources/assets/mythicweapons/textures/item/holy_water_${size}.png`), png(16, 16, img));
}
// the water in a holy cauldron: grey, the game colours it (HolyCauldronBlock.Water); 16 frames that join, soft waves of light
{
  const F = 16, T = Math.PI * 2, GREYS = [204, 220, 232, 244, 255], img = Buffer.alloc(16 * 16 * F * 4);
  for (let f = 0; f < F; f++) for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) {
    const u = x / 16 * T, v = y / 16 * T, w = f / F * T;
    const h = Math.sin(u + v + w) + Math.sin(2 * u - v - w + 1.3) * 0.8 + Math.sin(u - 2 * v + w + 0.6) * 0.8 + Math.sin(3 * v + u - 2 * w) * 0.35;
    const g = GREYS[Math.max(0, Math.min(4, Math.floor((h + 2.2) / 4.4 * 5)))];
    img.set([g, g, g, 255], ((f * 16 + y) * 16 + x) * 4);
  }
  const block = path.join(out, 'src/main/resources/assets/mythicweapons/textures/block/holy_cauldron_water.png');
  fs.writeFileSync(block, png(16, 16 * F, img));
  fs.writeFileSync(block + '.mcmeta', JSON.stringify({ animation: { frametime: 3, interpolate: true } }) + '\n');
}
console.log('ok');
