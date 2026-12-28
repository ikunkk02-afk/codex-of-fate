// Original sprite grids for the blood sky. Coordinates are native texels.
import {writeFileSync,mkdirSync} from 'node:fs';
import {execFileSync} from 'node:child_process';
const out='src/main/resources/assets/codex-of-fate/textures/judgment';
mkdirSync(out,{recursive:true});
mkdirSync('art/eclipse',{recursive:true});
const palette=`[palette]
. = transparent
D = #210c22
V = #440d27
B = #850e28
R = #da1128
F = #ff4235
A = #ff8738
G = #ffcc58
Y = #fff09a
W = #fff9e1
`;
let grid;
function sprite(name,n,draw){
 grid=Array.from({length:n},()=>Array(n).fill('.'));
 draw();
 const src='art/eclipse/'+name+'.grid';
 writeFileSync(src,palette+'\n[grid]\n'+grid.map(row=>row.join('')).join('\n')+'\n');
 execFileSync('node',['build/mc-tools/node_modules/mc-asset/bin/mc-asset.js','render',src,'--output',out+'/'+name+'.png','--force']);
}
function dot(x,y,c){
 let k=grid.length/2;
 x=Math.round(x)+k;y=Math.round(y)+k;
 if(grid[y] && x>=0 && x<grid.length)grid[y][x]=c;
}
const {abs,sin,cos,PI,hypot}=Math;
function line(x,y,u,v,c){
 const n=Math.ceil(Math.max(abs(x-u),abs(y-v)))||1;
 for(let i=0;i<=n;i++)dot(x+(u-x)*i/n,y+(v-y)*i/n,c);
}
function ring(r,w,c){
 for(let y=-r-w;y<=r+w;y++)for(let x=-r-w;x<=r+w;x++)
 if(abs(hypot(x,y)-r)<=w/2)dot(x,y,c);
}
function diamond(x,y,w,h,c){
 for(let j=-h;j<=h;j++){
  const dx=Math.round(w*(1-abs(j/h)));
  line(x-dx,y+j,x+dx,y+j,c);
 }
}
for(let f=0;f<5;f++)sprite('eye'+f,128,()=>{
 for(let s of [-1,1]){
  for(let k=0;k<4;k++){
   let x=60-k*5, y=-20+k*10;
   for(let j=0;j<6;j++)line(s*(32-k*2),j-3,s*x,y+Math.round(j/3),['G','A','D','D','V','R'][j]);
   diamond(s*(x+1),y,2,3,'G');
  }
  for(let i=0;i<5;i++){
   let x=i*7,h=32-i*4;
   diamond(x*s,-h+7,4,9,'D');diamond(x*s,-h+6,2,6,'A');diamond(x*s,-h+5,1,4,'Y');
   diamond(x*s,h-7,3,7,'D');diamond(x*s,h-7,1,4,'R');
  }
 }
 for(let x=-44;x<=44;x++){
  const h=Math.round([0,3,9,15,17][f]*(1-(abs(x)/44)**1.65));
  for(let y=-h-6;y<=h+5;y++){
   let d=h-abs(y),r=hypot(x,y);
   let c=d<0?['D','D','V','R','A','G','D'][-d]:y<-h+4?'B':y>h-4?'F':'R';
   if(d>=0){
    if(r<17)c='D';
    if(r<15)c='G';
    if(r<14)c='B';
    if(r<12)c=y<0?'R':'F';
    if(r<10)c=y<0?'F':'A';
    if(r<9 && (x+y)%4===0)c='G';
    if(abs(x)*2.7+abs(y)<14)c='D';
    if(abs(x)<1 && abs(y)<8)c='W';
    if(hypot(x+6,y+6)<2.7 || hypot(x-7,y-6)<1.7)c='W';
    if(abs(x)>19 && abs(y-Math.round(sin(x*.36)*3))===0)c='F';
   }
   if(!f&&d===0)c='A';
   dot(x,y,c);
  }
 }
 diamond(0,-27,4,7,'D');diamond(0,-27,2,5,'G');diamond(0,-27,1,2,'W');
});
const runes=['101101111010010','010111010101010','100111101111001','111010111010101','010101111101101','101010111010111','111101010101111','110010111010011'];
sprite('wheel',128,()=>{
 for(let [r,w,c] of [[58,5,'B'],[60,1,'G'],[57,2,'F'],[47,2,'A'],[44,1,'Y']])ring(r,w,c);
 for(let i=0;i<32;i++){
  let a=i*PI/16;
  const p=(x,y,c)=>dot(cos(a)*y-sin(a)*x,sin(a)*y+cos(a)*x,c);
  if(i%4===0){
   diamond(Math.round(53*cos(a)),Math.round(53*sin(a)),5,7,'R');
   diamond(Math.round(53*cos(a)),Math.round(53*sin(a)),3,5,'Y');
   diamond(Math.round(53*cos(a)),Math.round(53*sin(a)),1,3,'B');
  }else for(let j=0;j<15;j++)if(runes[i%8][j]==='1')
   for(let v=0;v<2;v++)p(j%3*2-2+v,50+Math.floor(j/3),i%2?'Y':'A');
 }
});
sprite('star',128,()=>{
 for(let i=0;i<8;i++){
  let a=i*PI/4,b=a+3*PI/4;
  for(let r=57;r<=59;r++)line(cos(a)*r,sin(a)*r,cos(b)*r,sin(b)*r,r===58?'W':'R');
  diamond(Math.round(48*cos(a)),Math.round(48*sin(a)),3,4,'G');
 }
 ring(40,1,'G'); ring(24,3,'R'); ring(21,1,'Y');
 diamond(0,0,16,16,'A');diamond(0,0,12,12,'R');diamond(0,0,4,11,'W');
});
sprite('beam',32,()=>{
 for(let y=-16;y<16;y++)for(let x=-15;x<=15;x++){
  let t=abs(x)+Math.round(sin(y*1.8+x)*1.2);
  if(t<14)dot(x,y,t<3?'W':t<5?'Y':t<7?'A':t<10?'F':t<12?'R':'B');
 }
});
sprite('spark',16,()=>{diamond(0,0,3,7,'R');diamond(0,0,2,5,'G');diamond(0,0,1,3,'W')});

