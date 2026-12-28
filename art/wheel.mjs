// Run from the project root with mc-asset 0.7.0 installed as for spellbook.mjs.
import {execFileSync} from 'node:child_process';
import {existsSync, mkdirSync} from 'node:fs';
import {join} from 'node:path';

const cli = [process.env.MC_ASSET_JS, 'node_modules/mc-asset/bin/mc-asset.js',
  join(process.env.APPDATA || '', 'npm/node_modules/mc-asset/bin/mc-asset.js'),
  'build/mc-tools/node_modules/mc-asset/bin/mc-asset.js'].find(p => p && existsSync(p));
if (!cli) throw Error('Install mc-asset or set MC_ASSET_JS to its bin/mc-asset.js');
const run = (...args) => execFileSync(process.execPath,[cli,...args],{stdio:'inherit'});
const dir = 'src/client/resources/assets/codex-of-fate/textures/gui';
const work = 'build/wheel-pixels';
for (const path of [dir, work]) mkdirSync(path, {recursive:true});
for (const name of ['judgment', 'rift', 'restore', 'meteor', 'severance', 'shadow', 'passage', 'crystal']) {
  const png = dir+'/'+name+'.png';
  run('render','art/wheel/'+name+'.grid','--output',png,'--force');
  run('validate',png,'--profile','minecraft:gui','--min-colors','5','--max-colors','12');
  run('preview',png,'--scale','12','--output',work+'/'+name+'.png','--force');
}
