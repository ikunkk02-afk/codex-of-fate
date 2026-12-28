// Draw at native resolution, then render and validate with mc-asset 0.7.
// Run from the project root with node art/spellbook.mjs.
import {execFileSync} from 'node:child_process';
import {mkdirSync, writeFileSync, existsSync} from 'node:fs';
import {join} from 'node:path';

const cli = [process.env.MC_ASSET_JS, 'node_modules/mc-asset/bin/mc-asset.js',
  join(process.env.APPDATA || '', 'npm/node_modules/mc-asset/bin/mc-asset.js'),
  'build/mc-tools/node_modules/mc-asset/bin/mc-asset.js'].find(p => p && existsSync(p));
if (!cli) throw Error('Install mc-asset or set MC_ASSET_JS to its bin/mc-asset.js');
const run = (...args) => execFileSync(process.execPath,[cli,...args],{stdio:'inherit'});
const out = 'src/client/resources/assets/codex-of-fate/textures/restore';
const work = 'build/spell-pixels';
for (const path of [out, work, 'art/spellbook']) mkdirSync(path,{recursive:true});

// Ink, shadow, enamel, mineral tones, edge light, three brass tones, gold, ivory.
const cool = {D:'101931',S:'123549',B:'13565c',T:'11847c',J:'21c49b',M:'6af6ba',
              I:'c5ffe1',R:'733c31',O:'c37736',G:'ffbe49',Y:'fff09c',W:'fff8da'};
const hot = {D:'1b1029',S:'411633',B:'672135',T:'a52531',J:'e33c28',M:'ff7837',
             I:'ffb55d',R:'874330',O:'d8772b',G:'ffbd37',Y:'fff18c',W:'fff8da'};
let grid;
function canvas(w,h) {grid = Array.from({length:h},()=>Array(w).fill('.'))}
function put(x,y,v) {
  if (!grid[y] || grid[y][x]===undefined) throw Error('Out of bounds '+[x,y]);
  if(v!=='.') grid[y][x]=v;
}
function stamp(x,y,rows,fx=1,fy=1) {
  rows.forEach((row,i)=>[...row].forEach((v,j)=>put(x+fx*j,y+fy*i,v)));
}
function save(name,palette) {
  const src='art/spellbook/'+name+'.grid', png=out+'/'+name+'.png';
  const colors=Object.entries(palette).map(([k,c])=>k+' = #'+c).join('\n');
  writeFileSync(src,'[palette]\n. = transparent\n'+colors+'\n\n[grid]\n'+grid.map(l=>l.join('')).join('\n')+'\n');
  run('render',src,'--output',png,'--force');
  run('validate',png,'--profile','minecraft:gui','--min-colors','8','--max-colors','12');
  run('preview',png,'--scale','8','--output',work+'/'+name+'.png','--force');
}

// Four independent 97x97 layers share a center texel. The tree's negative
// spaces separate the leaves, the suspended seed and the fork of the trunk.
canvas(194,194);
const c=48;
const mirror = (x,y,rows) => {
  stamp(c+x,c+y,rows);
  stamp(c-x,c+y,rows,-1);
};
mirror(0,-5,[
 '.........OYG....','.....OY..OG.....','.....YG.OYG.....','....OYGOGG..GO..',
 '...OYGYGG.OYG...','..OYGGGGOOGG....','..YGGGGGGGO.....','.YGGGOOO........',
 'YGGGO...........','YGGOR...........','GGOR............','GGGO...OOO......',
 'GGYGGGGGGYGGO...','GOOOGGGO..OGYG..','O..OYGO......GO.','...YGO..........',
 '..OGG..OGG......','..GGGGGGO.......','..GO..GO........','..O....O........']);
stamp(c-2,c-3,['..W..','.IWI.','IMYMI','JMIMJ','.TMT.','..J..']);
stamp(c-1,c+4,['YW.','YG.','YG.','YG.','GO.','GO.','YG.','YG.','YYG','IYJ','.I.','.J.']);
stamp(c-1,c-17,['.I.','IMJ','MJT','.T.']);
stamp(c-2,c-12,['..Y..','.YWG.','GYWGO','.YGO.','..O..']);
mirror(4,-9,['..G.....GO','..YG...GO.','...YGGGO..','...YGO....','..YG......']);
mirror(10,-3,['...OG','..OG.','.OG..','GG...']);
const crown=[
 '....II....','..IIMMMJ..','.IMMJJJJT.','IMJJJMMMTB','MJJMTJJJTT',
 'JTTJTTTBB.','.TB..BB...'];
const limb=[
 '...IIIJJ..','.IIMMMJJT.','IMMMJJJTTB','MJJJJTTBB.','JJTTTBB...','.BB.......'];
mirror(3,-14,crown);
mirror(8,-8,limb);
mirror(12,-2,['..IMMJ','IMMMJT','MJJTT.','JTTB..','.B....']);
stamp(c-5,c-18,['....II.....','..IIMMMJ...','.IMMJJMMJT.','IMJJMMJJJTT','MJJTJJTTTBB','JTTBTTTBB..']);
mirror(1,-10,['....G','...YG','...YO','..YG.','.YGO.','.GO..']);
mirror(10,4,['...IJ','.IMJ.','JJT..']);
mirror(8,10,['.M','JM','T.']);
for(const s of [-1,1]) {
  for(const [x,y] of [[15,-9],[6,-5],[16,4],[7,14]])put(c+s*x,c+y,'Y');
}

// Octants use authored step lengths. No antialiasing or thin vector strokes.
function ring(cx,cy,r,steps,lit,shade) {
  let u=0,v=r;
  for(const count of steps) {
    for(let i=0;i<count;i++,u++) for(const [a,b] of [[u,v],[v,u]]) {
      for(const dx of [-a,a]) for(const dy of [-b,b]) put(cx+dx,cy+dy,dx+dy<0?lit:shade);
    }
    v--;
  }
}
const r21=[5,3,2,2,1,1,1,1], r29=[6,4,2,2,2,2,1,1,1,1];
const r31=[6,4,3,2,2,1,2,1,1,1],r39=[7,4,3,3,2,2,2,1,2,1,1,1,1];
const r40=[7,4,3,3,2,2,2,2,1,1,1,1,1];
ring(145,c,21,r21,'J','T');
ring(145,c,29,r29,'M','J');
const star=['..Y..','.GYG.','YWWWY','.GYG.','..G..'];
const crystal=['...Y...','..YIG..','.YIMJG.','YIMMJTO','.GMJTO.','..GTO..','...O...'];
for(const [x,y] of [[0,25],[18,18],[25,0],[-18,18],[0,-25],[-18,-18],[-25,0],[18,-18]]) {
  stamp(145+x-3,c+y-3,crystal);
}
for(const [x,y] of [[10,23],[23,10]])for(const a of [-1,1])for(const b of [-1,1])
  stamp(145+a*x-2,c+b*y-2,star);

ring(c,145,31,r31,'Y','G');
ring(c,145,39,r39,'M','J');
ring(c,145,40,r40,'T','B');
// Four glyphs on each arc, with room for the four compass points.
const glyphs=[
 ['..I..','.IMJ.','IJ.JJ','..M..','..J..'],
 ['I...M','I.M.J','.M.J.','..J..','..J..'],
 ['IIMMJ','I...J','.M.J.','..M..','..J..'],
 ['I.M.J','I.M.J','.MMM.','..J..','..J..'],
 ['..I..','.M.M.','I...M','.M.J.','..J..'],
 ['I.M..','I.M..','IMMMJ','..M.J','..J.J']];
const arc=[[8,-34],[16,-31],[31,-16],[34,-8]];
function quarter(x,y,rows,n,ox,oy) {
  rows.forEach((row,i)=>[...row].forEach((v,j)=>{
    let a=x+j,b=y+i;
    for(let k=0;k<n;k++) [a,b]=[-b,a];
    put(ox+a,oy+b,v);
  }));
}
for(let q=0;q<4;q++) {
  arc.forEach(([x,y],i)=>quarter(x-2,y-2,glyphs[(q+i)%6],q,c,145));
  quarter(-4,-47,[
    '....W....','...YWG...','...YIG...','..YIMJG..','.YIMMJTG.',
    'YIMWMJJTO','GMMIJJTTO','.GJJTTTO.','..GTTTO..','...GTO...','....G....',
    '....Y....','...GYG...','....G....'],q,145,145);
  for(const s of [-1,1]) {
    quarter(s===1?5:-12,-44,s===1?['YY......','..GGG...','.....GOO']:['......YY','...GGG..','OOG.....'],q,145,145);
  }
  quarter(20,-30,['......I....','.....IMJ...','..Y.IMMJ...','..YGMMJT...','...YMJTBG..',
    '..GMJTB.GG.','.YIMJTO....','..GTO......','...O.......'],q,145,145);
  quarter(22,-24,['.G.','GIG','.O.'],q,145,145);
}
save('engraving',cool);

// Each surface has its own miniature. A spread is two 28x36 leaves, with
// one 16x16 illuminated initial and three lines of broken script per side.
const sword=[
 '............GGGY','...........GIWWG','..........GIWYIG','.........GIWYMG.',
 '........GIWYMG..','.......GIWYMG...','..G...GIWYMG....','..YG.GIWYMG.....',
 '..GYGIWYMG......','...GYGIMG.......','....GMGG........','...OGMGGYG......',
 '..OGG...GGG.....','.OGO............','YGO.............','GO..............'];
const split=[
 '.........GI.....','..M.....GY......','..J....GY....M..','.....MGY...G....',
 '.IIIMGYWYGMIIIM.','IYGGYIIIWGYGGGGM','GGOMTBMYGBTMTOOO','OTBTDBGYTDDTBBTR',
 'TTDBBGYJ..BTDDTB','BB..MYWGGO..S.BB','.S.BTGIIYM.D..S.','....DBGIMB...S..',
 '..J..MYG..M.....','.....GY...J.....','....GY..........','...MG...........'];
const flame=[
 '.........G......','........GI......','.......GIM......','......GIYM...M..',
 '...M..GIYIM..J..','..IM.MGYYIM.MJ..','..GIJIYYIGMIMJ..','.MIYIYYYGMIIMJT.',
 '.MIYYWYYGIYYIMT.','JMIYWYIIGIYYIMJT','JMGYWIMMGGYYGMMT','.MGYIG..MYYIGMT.',
 '.JMGYM..MIYIMJT.','..JMGIYYIYIMJT..','...TJMIIIMJJT...','....BTTJJTTB....'];
const sprout=[
 '...........IIIIM','.........IIMMMJT','........IMMMJJT.','.......IMJJJJT..',
 '.......MJIMTT...','IMMMJ..IMJT.....','MIMMMJ.IM.......','.JIMMJYM........',
 '..JJTJY.........','.....YG...M.....','..M..YG..IM.....','....IYYG.M......',
 '..JMGYYGGJJMM...','.IMJYGOGGGJTTJ..','..GYGO..OGG.....','..GO......OG....'];
const jewel=[
 '.......YW.......','......YIIG......','.....YIMMJG.....','....YIMMMJJG....',
 '...YIMMIJMJTO...','..YIMMIWIMJTTO..','.YIMMIWWIMJJTTO.','YWIMMIWWIMJJTTBG',
 'GYMMJIWIMJJTTTBO','.GMJJIMMJTTTTBO.','..GJJMMJTTTTBO..','...GJJJTTTTBO...',
 '....GJJTTTBO....','.....GJTTBO.....','......GTBO......','.......GO.......'];
const bud=[
 '.......II.......','......IMMJ......','......MJJT......','.......JT.......',
 '..IMMJ.YG.IMMM..','...MMJ.YG.MJT...','....TJ.YG.JT....','......IYYI......',
 '.GI..IMYYMJ..IG.','..YMIMJGGTMJMY..','...GJJMYYMJTG...','....GJMYYMTG....',
 '.....GGIIGG.....','......IYYM......','.......IM.......','.......JT.......'];
const bolt=[
 '.........IIWYYG.','........IIWYYG..','.......IIWYYG...','......IIWYYG....',
 '.....IIWYYG.....','....IIWYYG......','...IIWYYYYYYYGG.','..IIWWYYYYYGGO..',
 '.IIWWYYYYGGGO...','......GYWYG.....','.....GYWY.......','....GYWY........',
 '...GYWY.........','..GYW...........','.GY.............','G...............'];
const rune=[
 '.......MM.......','......MIIM......','.....MIYYIM.....','....MIY..GIM....',
 '...MIY.MM.GIM...','..MIY.IGYJ.GIM..','.MIY.IGYYGJ.GIM.','MIY.IGY..YGJ.GIM',
 'MIY.JGY..YGT.GIM','.MJY.JGYYGT.GIM.','..MJY.JGYT.GIM..','...MJY.JJ.GIM...',
 '....MJY..GIM....','.....MJGGIM.....','......MJJM......','.......MM.......'];
const runes=['JJJ.JJ.J...JJ.JJJJ','J.J.J..J.J.JJ...J.','MM..J.JJJ.JJ.J.JJJ',
             'JJ.JJJ..JJJJ.JJ..J','..JJ.J..J..J.JJJ..','..J..JJJ..JJ.JJ...'];
function pages(name,palette,icons) {
  canvas(56,108);
  icons.forEach((icon,i)=>{
    const x=i%2*28, y=Math.floor(i/2)*36;
    for(let v=0;v<36;v++)for(let u=0;u<28;u++){
      let p = v<3 || u<3 ? 'B' : u>24 || v>32 ? 'D' : 'S';
      if(v===1 || u===1)p='G';
      if(v===34 || u===26)p='O';
      if(v===0 || u===0)p='O';
      if(v===35 || u===27)p='R';
      put(x+u,y+v,p);
    }
    for(const a of [1,-1]) for (const b of [1,-1]) {
      stamp(x+(a===1?1:26),y+(b===1?1:34),['YGGGG','GYOO.','GOJ..','GO...','G....'],a,b);
    }
    stamp(x+8,y+3,['..GG.YY.GG..','....GWWG....','.....GG.....']);
    stamp(x+6,y+7,icon);
    stamp(x+5,y+24,['OOOOOO.GYYG.OOOOOO']);
    for(let k=0;k<3;k++)stamp(x+5,y+26+2*k,[runes[(i+2*k)%6]]);
    stamp(x+11,y+32,['GGYYGG']);
  });
  save(name,palette);
}
// North and south faces in model order. Leaf 1 back + leaf 2 front stay open.
pages('leaves',cool,[bud,jewel,rune,jewel,sprout,bud]);
pages('rift_leaves',hot,[flame,rune,bolt,sword,split,flame]);
