// Alyg's blindfold (item/BlindfoldItem): the 16x16 icon, the cloth's texture and the band worn over the eyes.
// Usage (from the project root): node tools/gen-blindfold.mjs <outDir>
import fs from 'node:fs';
import path from 'node:path';
import { png, hex } from './png.mjs';

const out = process.argv[2];
if (!out) throw new Error('outDir required');
const A = path.join(out, 'src/main/resources/assets/mythicweapons');
const write = (file, data) => fs.writeFileSync(path.join(A, file), data);
const C = { k: '#0c0b10', d: '#1b1920', m: '#2c2933', l: '#423d4c', h: '#5e576b', g: '#c98f2b', y: '#f2c65a' };

// a black cloth tied in a ring, its two ends hanging; a closed eye in gold thread on the front
const ICON = [
  '................',
  '................',
  '.....kkkkkk.....',
  '...kkdddddmkk...',
  '..kddkkkkkkdmk..',
  '.kdkk......kkmk.',
  '.kdk........kmk.',
  '.kmmkk....kkmlk.',
  '.klmmmkkkkmmlhk.',
  '.klmygmmmmgylhk.',
  '..klmyggggymlkkk',
  '...kklmmmmlkkmlk',
  '.....kkkkkk.kdmk',
  '...........kdmk.',
  '..........kdmk..',
  '..........kkk...',
];
const img = Buffer.alloc(16 * 16 * 4);
ICON.forEach((row, y) => {
  if (row.length !== 16) throw new Error(`row ${y}: ${row.length}`);
  [...row].forEach((ch, x) => { if (ch !== '.') img.set([...hex(C[ch]), 255], (y * 16 + x) * 4); });
});
write('textures/item/blindfold.png', png(16, 16, img));

// the cloth: long folds; rows 0-3 the band with the closed eye in the middle, below it plain cloth for the ends
const cloth = Buffer.alloc(16 * 16 * 4), folds = 'ldmmddmlmmddmmdl';
for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) {
  let c = y < 4 ? [...'hmdk'][y] : folds[(x + (y >> 2)) % 16];
  if (y === 1 && (x === 4 || x === 11)) c = 'y';
  if (y === 2 && x > 4 && x < 11) c = x === 5 || x === 10 ? 'y' : 'g';
  cloth.set([...hex(C[c]), 255], (y * 16 + x) * 4);
}
write('textures/item/blindfold_cloth.png', png(16, 16, cloth));

// worn: a band around the head (one skin pixel = 1.6 here), the knot and the ends behind
const face = (u0, v0, u1, v1) => ({ uv: [u0, v0, u1, v1], texture: '#cloth' }), BAND = face(0, 0, 16, 4), END = face(2, 5, 6, 15);
const box = (from, to, front) => ({ from, to, faces: Object.fromEntries(['north', 'south', 'east', 'west', 'up', 'down'].map((s) => [s, s === 'north' ? front : s === 'up' || s === 'down' ? face(0, 5, 16, 6) : front === BAND ? face(0, 12, 16, 16) : front])) });
write('models/item/blindfold_worn.json', JSON.stringify({
  textures: { cloth: 'mythicweapons:item/blindfold_cloth', particle: 'mythicweapons:item/blindfold_cloth' },
  elements: [box([0.4, 5.4, 0.4], [15.6, 9.8, 15.6], BAND), box([6.2, 5.8, 15.6], [9.8, 9.4, 17.2], face(4, 6, 8, 10)),
    box([4.6, -1.5, 15.9], [7, 6.4, 16.7], END), box([9, -3.5, 15.8], [11.4, 6.4, 16.6], END)],
}, null, 1) + '\n');
write('models/item/blindfold.json', JSON.stringify({
  loader: 'forge:separate_transforms', gui_light: 'front',
  base: { parent: 'minecraft:item/generated', textures: { layer0: 'mythicweapons:item/blindfold' } },
  perspectives: { head: { parent: 'mythicweapons:item/blindfold_worn' } },
}, null, 1) + '\n');
console.log('ok');
