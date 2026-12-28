// The three crosses (item/CrossItem), 16x16: the user's three pictures (wood tied with rope, silver, gold with stones)
// drawn again on the small grid in their own colours.
// Usage (from the project root): node tools/gen-crosses.mjs <outDir>     (outDir "." = this project)
import fs from 'node:fs';
import path from 'node:path';
import { png, hex } from './png.mjs';

const out = process.argv[2];
if (!out) throw new Error('outDir required');
const ART = {
  wooden: [{ e: '#452a1a', m: '#6b4128', b: '#965f37', r: '#c4a364', R: '#8c663d', o: '#a77738', y: '#d5b555', Y: '#fce484' }, [
    '.....ee.ee......',
    '.....ebebe......',
    '.....ebmbe......',
    '.....ebmbe......',
    '.eeeerbmbreeree.',
    '.ebbbRrbrRbbrbe.',
    '.emmbbRrrRbmrme.',
    '.ebbbmrRbrmbrbe.',
    '.eeeerRbmrReRee.',
    '.....RrrrR..R...',
    '.....ebmbe.oyoo.',
    '.....ebmbe.yYoo.',
    '.....ebbbe..oo..',
    '.....ebmbe......',
    '.....emmbe......',
    '......eee.......',
  ]],
  silver: [{ N: '#4a566c', n: '#373f53', w: '#f4f9fb', s: '#b9c9d6', g: '#8fa1b0', G: '#6f8195' }, [
    '.......Nn.......',
    '......NwsN......',
    '.....NwGgwN.....',
    '.....NNwsNN.....',
    '......NwsN......',
    '..NN..NwsN..NN..',
    '.NNwNNNwsNNNwNN.',
    'NwsGwwwwssssGssn',
    'nggGgggsGGGGGggn',
    '.nnwnnNsGnnnsnn.',
    '..nn..NwGn..nn..',
    '......NsgN......',
    '......NsgN......',
    '.....NsGGsn.....',
    '.....nnsgnn.....',
    '.......Nn.......',
  ]],
  golden: [{ D: '#8d5121', d: '#71401a', L: '#fee595', y: '#f3c048', o: '#d79130', t: '#8ea993', T: '#3f5a6b', p: '#a06060', P: '#6e3c3c' }, [
    '.....DDDDDD.....',
    '.....DLyyoD.....',
    '......DLyD......',
    '......DtTD......',
    '.DD...DLoD...DD.',
    '.DLDDDDLyDDDDLD.',
    '.DLytTypPytTyod.',
    '.DyoyoyPPoyoyod.',
    '.DoDDDDyoDDDdod.',
    '.dd...DtTD...dd.',
    '......DyoD......',
    '......DyoD......',
    '......DyyD......',
    '......DyoD......',
    '.....DyooyD.....',
    '.....dddddd.....',
  ]],
};
for (const [kind, [C, rows]] of Object.entries(ART)) {
  const img = Buffer.alloc(16 * 16 * 4);
  if (rows.length !== 16) throw new Error(kind + ': ' + rows.length + ' rows');
  rows.forEach((row, y) => {
    if (row.length !== 16) throw new Error(`${kind} row ${y}: ${row.length}`);
    [...row].forEach((ch, x) => {
      if (ch === '.') return;
      if (!C[ch]) throw new Error(kind + ' colour ' + ch);
      img.set([...hex(C[ch]), 255], (y * 16 + x) * 4);
    });
  });
  fs.writeFileSync(path.join(out, `src/main/resources/assets/mythicweapons/textures/item/${kind}_cross.png`), png(16, 16, img));
}
console.log('ok');
