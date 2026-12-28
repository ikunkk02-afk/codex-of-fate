import java.util.ArrayList;
import java.util.Arrays;

/** Two snapshots of one valley. Every feature is seeded by its coordinates, never by build order. */
final class Valley {
    private static final int EDGE=512, WIDTH=2*EDGE, ROCK=-132;
    private static final int[][] SCARS={{-66,91,11,8},{49,114,9,7},{-104,-29,10,7},{108,18,11,8}};
    private static final double[] FLOWS={-2.77,-2.01,-1.19,-.37,.22,1.42,2.35};
    private static final int[] STRATA={0x915845,0x9a7960,0x54494b,0x94756a,0x493b46,
            0x706465,0x3e383c,0x835644,0x3a373d,0x594650,0x2d2b33,0x553840,0x292832};
    private static final int[] BED={0x131319,0x3d3b42,0x202027,0x555259,0x0e0d13,0x686469,0x292931};
    private record Cell(int x,int z,int size,int y) {}
    private final Scene out;
    private final boolean crater;
    private final int[] height=new int[WIDTH*WIDTH];
    private final ArrayList<Cell> cells=new ArrayList<>();

    static void build(Scene out,boolean crater) {
        Valley v=new Valley(out,crater);
        for(int z=-EDGE;z<EDGE;z+=16) for(int x=-EDGE;x<EDGE;x+=16) v.tile(x,z,16);
        for(var cell:v.cells) v.land(cell);
        v.forest();
        v.castle();
        v.village();
        v.altar();
    }
    private Valley(Scene out,boolean crater) { this.out=out;this.crater=crater; }

    private void box(double x,double y,double z,double w,double h,double d,int color) {
        out.box((float)x,(float)y,(float)z,(float)w,(float)h,(float)d,color);
    }
    private void top(double x,double y,double z,double w,double d,int color) {
        out.top((float)x,(float)y,(float)z,(float)w,(float)d,color);
    }
    private static int hash(int x,int z) {
        int i=x*0x7feb352d ^ z*0x9e3779b9 ^ 0x375136e5;
        i=(i ^ (i>>>16))*0x7feb352d;
        i=(i ^ (i>>>15))*0x846ca68b;
        return (i ^ (i>>>16)) & 0x7fffffff;
    }
    private static double rnd(int x,int z) { return hash(x,z)/2147483648.; }
    private static double clamp(double a) { return Math.max(0,Math.min(1,a)); }
    private static double smooth(double t) { t=clamp(t); return t*t*(3-2*t); }
    private static double mix(double a,double b,double w) { return a+(b-a)*w; }
    private static double n(double x,double z,double scale) {
        x=x/scale+17.345; z=z/scale-71.014;
        int i=(int)Math.floor(x),j=(int)Math.floor(z);
        double a=smooth(x-i),b=smooth(z-j);
        return 2*mix(mix(rnd(i,j),rnd(i+1,j),a),mix(rnd(i,j+1),rnd(i+1,j+1),a),b)-1;
    }
    private static int tint(int c,double light) {
        return (int)Math.min(255,(c>>16)*light)<<16 | (int)Math.min(255,((c>>8)&255)*light)<<8
                | (int)Math.min(255,(c&255)*light);
    }
    private static double river(double z) { return 160+19*Math.sin(z*.018)+7*Math.sin(z*.038); }
    private static double shore(double x,double z) {
        return Math.abs(x-river(z))-(11+4*Math.cos(z*.042)+2*n(x,z,20));
    }
    private static double ridge(double x,double z,double cx,double cz,double width) {
        return Math.max(0,1-Math.hypot(x-cx,z-cz)/width);
    }
    private static double plateau(double x,double z) {
        double dx=Math.max(0,Math.abs(x+136)-30),dz=Math.max(0,Math.abs(z+74)-24);
        return 1-smooth(Math.hypot(dx,dz)/(23+5*n(x,z,17)));
    }
    private static double ground(double x,double z) {
        double r=Math.hypot(x,z);
        double h=(4*n(x,z,38)+2*n(x,z,14)+.9*n(x,z,5))*smooth(r/38);
        double outer=smooth((Math.max(Math.abs(x),Math.abs(z))-185)/211);
        double mountain=44+52*n(x,z,88)+31*n(x,z,40)+17*n(x,z,20)+43*(1-Math.abs(n(x,z,71)));
        mountain+=96*ridge(x,z,-224,-386,130)+78*ridge(x,z,96,-355,115)
                +90*ridge(x,z,352,-265,140)+86*ridge(x,z,-396,126,150);
        h+=outer*Math.max(15,mountain);
        h+=21*ridge(x,z,202,12,73)+14*ridge(x,z,-169,83,77);
        h=mix(h,34,plateau(x,z));
        double town=Math.max(Math.abs(x-87)-35,Math.abs(z+124)-29);
        h=mix(h,3,1-smooth(town/20));
        h=mix(-3,h,smooth(shore(x,z)/14));
        if(z>0 && z<232 && Math.abs(x)<35) h=Math.min(8,h);
        for(int[] scar:SCARS) h*=smooth((Math.hypot(x-scar[0],z-scar[1])-3)/10);
        return h;
    }

    // The bowl has wind-eroded shoulders and offset faults. The inner floor is solid bedrock.
    private static double rim(double x,double z) {
        double a=Math.atan2(z,x);
        return 86+4.1*n(x,z,29)+2.8*n(x,z,11)+1.5*n(x,z,4)+2*Math.sin(a*7+.3)+1.2*Math.sin(a*15);
    }
    private static double flow(double x,double z) {
        double r=Math.hypot(x,z);
        if(r<12 || r>93) return 99;
        double d=99;
        for(int i=0;i<FLOWS.length;i++) {
            double a=FLOWS[i]+.071*Math.sin(r*.106+i)+.115*Math.cos(.083*r+i*2.7);
            double c=Math.cos(a),s=Math.sin(a);
            if(x*c+z*s<=0 || r<13+i%4 || r>76+i%3*5) continue;
            double w=.81+.35*(i%3)+.38*Math.sin(.37*r+i)+Math.max(0,22-r)*.32;
            double cross=x*s-z*c+.49*Math.sin(.73*r+i);
            // The flow spreads over a ledge halfway down, then separates around a basalt spur.
            int shelf=33+hash(i,18)%27;
            double side=i%2==0 ? 1 : -1;
            w+=1.7*smooth(1-Math.abs(r-shelf)*.29);
            d=Math.min(d,Math.abs(cross)-w);
            if(i%3!=0 && r>shelf-20 && r<shelf+6) {
                double p=(r-shelf+20)/26;
                double branch=side*(4.2+i*.63)*Math.sin(p*Math.PI);
                d=Math.min(d,Math.abs(cross+branch)-.89);
            }
            if(r>shelf+3 && r<shelf+17 && i%2==1) {
                double p=(r-shelf-3)/14;
                d=Math.min(d,Math.abs(cross+side*(10*p+Math.sin(p*4)))-1+p*.6);
            }
        }
        return d;
    }
    private static double cut(double x,double z,double y) {
        double r=Math.hypot(x,z);
        if(r<105) {
            double m=rim(x,z),floor=19+2*n(x,z,10)+n(x,z,4);
            if(r<=floor) return ROCK;
            if(r<m) {
                double t=(r-floor)/(m-floor);
                double fault=8*n(x,z,16)+3*n(x,z,7)+1.5*n(x,z,3);
                double valley=mix(ROCK,y,Math.pow(t,.77)) + fault*Math.sin(t*Math.PI);
                if(flow(x,z)<0) valley-=1.5;
                return Math.max(ROCK+1,valley);
            }
            y+=smooth(1-(r-m)/9)*(2.5+2*n(x,z,5));
        }
        for(int[] s:SCARS) {
            double t=(Math.hypot(x-s[0],z-s[1])+n(x,z,3))/s[2];
            if(t<1) return y-s[3]*(1-t*t);
            if(t<1.23) y+=smooth((1.23-t)/.23);
        }
        return y;
    }
    private int at(int x,int z) {
        if(x< -EDGE || z< -EDGE || x>=EDGE || z>=EDGE) return -140;
        return height[(z+EDGE)*WIDTH+x+EDGE];
    }
    private void tile(int x,int z,int size) {
        double cx=x+size*.5,cz=z+size*.5,r=Math.hypot(cx,cz),d=Math.max(Math.abs(cx),Math.abs(cz));
        boolean split=size>8 && d<368 || size>4 && d<240 || size>2 && r<136
                || size>2 && Math.abs(cx)<45 && Math.abs(cz-207)<35
                || size>2 && Math.abs(shore(cx,cz))<8 && Math.abs(cz)<216
                || size>1 && (r<23 || flow(cx,cz)<1.7);
        if(split) {
            int half=size/2;
            tile(x,z,half); tile(x+half,z,half); tile(x,z+half,half); tile(x+half,z+half,half);
            return;
        }
        double y=ground(cx,cz);
        if(crater && r<140) y=cut(cx,cz,y);
        Cell c=new Cell(x,z,size,(int)Math.round(y));
        cells.add(c);
        for(int i=0;i<size;i++) {
            int p=(z+EDGE+i)*WIDTH+x+EDGE;
            Arrays.fill(height,p,p+size,c.y);
        }
    }

    private static int lava(int x,int z,int y) {
        double heat=n(x+1.4*y,z-.72*y,5)+.45*rnd(x-y,z);
        return heat<-.43 ? 0xf83a09 : heat<.25 ? 0xff6311 : heat<.73 ? 0xff9621 : 0xffd355;
    }
    private static int rock(int x,int z,int y) {
        double fold=10*n(x,z,24)+3*n(x,z,7)+2.1*Math.sin(x*.18+z*.21);
        int layer=Math.floorMod((int)Math.floor((-y+fold)/10),STRATA.length);
        double light=.84+.22*rnd(x+13*y,z)+.21*n(x,z,7);
        return tint(STRATA[layer],light);
    }
    private static double burn(double x,double z) {
        double a=Math.atan2(z,x),r=Math.hypot(x,z);
        double rays=n(93*Math.sin(a),93*Math.cos(a),5)+.44*Math.sin(a*69);
        double t=(115+16*rays+6*n(x,z,9)-r)/22;
        for(int[] s:SCARS) t=Math.max(t,(s[2]*1.75-Math.hypot(x-s[0],z-s[1]))/9);
        return smooth(t);
    }
    private void land(Cell c) {
        int x=c.x,z=c.z,s=c.size,y=c.y;
        double u=x+.5*s,v=z+.5*s,r=Math.hypot(u,v),a=rnd(x,z);
        int low=y;
        for(int i=0;i<s;i++) {
            low=Math.min(low,Math.min(at(x+i,z-1),at(x+i,z+s)));
            low=Math.min(low,Math.min(at(x-1,z+i),at(x+s,z+i)));
        }
        if(crater && r<110 && (r<rim(u,v) || y< -6)) {
            if(y==ROCK) {
                top(x,y,z,s,s,BED[hash(x,z)%BED.length]);
                for(int i=0;i<2;i++) {
                    int k=hash(x+193*i,z-7);
                    top(x+((k>>6)&1)*.5,y+.023,z+i*.5,.5,.5,BED[k%BED.length]);
                }
                if(flow(u,v)<-.4) top(x,y+.05,z,1,1,lava(x,z,y));
                return;
            }
            double d=flow(u,v);
            int base=low;
            while(base<y) {
                int h=Math.min(y-base,2+hash(x+base,z)%5);
                int color=d<0 ? lava(x,z,base) : rock(x,z,base);
                if(d>=0 && d<1) color=tint(0x882e20,.85+.33*a);
                box(x,base,z,s,h,s,color);
                base+=h;
            }
            int color=d<0 ? lava(x,z,y) : d<1 ? 0x982e18 : rock(x,z,y);
            top(x,y+.019,z,s,s,color);
            if(d>1 && y> -106 && y< -4 && a<.88) {
                double angle=Math.atan2(v,u)*23+.6*n(u,v,7)+.05*y;
                if(Math.sin(angle)>.91 && n(u,v,13)>.14)
                    top(x+s*.3,y+.057,z+.06,s*.41,s*.78,0xf8390a);
            }
            if(d>=0 && y>ROCK+4 && a<.055)
                box(x+.13,y,z+.1,.58*s,.5+rnd(x,z-2)*1.7,.67*s,tint(color,.82));
            return;
        }
        double water=shore(u,v),snow=101+15*n(u,v,42)+10*n(u,v,15);
        double scorch=crater && r<156 ? burn(u,v) : 0;
        double grass=n(u,v,32)+.51*n(u,v,10);
        int cap=grass<-.48 ? 0x64803d : grass<.08 ? 0x779348 : grass<.5 ? 0x8aa34b : 0x929c49;
        int wall=0x745d49;
        if(y>snow) { cap=0xd1e2e5;wall=0x7d8993; }
        else if(y>51+grass*11) { cap=0x838384; wall=0x62666e; }
        else if(y>18) { cap=0x617b49; wall=0x756f67; }
        if(water<=0) cap=0x358096;
        else if(water<4) cap=0xb2a075;
        if(scorch>.05) {
            double b=scorch+.21*a;
            cap=b<.37 ? 0x80603f : b<.75 ? 0x69412f : b<1.04 ? 0x4a302b : 0x31272b;
            wall=0x372a2c;
            if(b>.92 && Math.abs(n(u,v,11))<.08 && a<.76) cap=lava(x,z,y);
        }
        if(low<y) box(x,low,z,s,y-low,s,tint(wall,.87+.23*a));
        top(x,y+.022,z,s,s,tint(cap,.91+.16*a));
        if(water< -1 && a<.25) top(x+.17*s,y+.049,z+.2*s,.67*s,.27*s,0x6aa7b0);
        if(scorch>.5 && a<.12) box(x+.12,y,z+.16,.65*s,.35+a*9,.58*s,tint(wall,.73+.42*a));
    }

    private void forest() {
        for(int i=-440;i<440;i+=5) for(int j=-440;j<440;j+=5) {
            int x=i+hash(i,j)%5,z=j+hash(j,i+19)%5,y=at(x,z);
            double r=Math.hypot(x,z),a=rnd(x,z+86);
            if(Math.hypot(x-49,z-114)<4) continue;
            if(y>70 || shore(x,z)<6 || plateau(x,z)>.18 || r<24
                    || (x>25 && x<185 && z< -82 && z> -175)
                    || (z>0 && z<240 && Math.abs(x)<27) || (x< -119 && x> -151 && z< -10 && z> -75)) continue;
            if(n(x,z,31)+.59*n(x,z,10) < .03+.0013*r || a>.67) continue;
            int h=6+hash(z,x+53)%10;
            if(crater && r<152) {
                if(r<93 || y< -5) continue;
                if(burn(x,z)>.22) {
                    box(x-.5,y-1,z-.5,1,2+a*5,1,0x2d201f);
                    continue;
                }
            }
            int color=tint(y>46 ? 0x304e45 : a<.22 ? 0x254b39 : a<.51 ? 0x315940 : 0x436741,
                    .89+.2*rnd(x,z-54));
            box(x-.53,y-1,z-.53,1.06,h,1.06,0x4a3427);
            int tiers=r>310 ? 3 : 4;
            for(int k=0;k<tiers;k++) {
                double f=k/(double)(tiers-1),width=h*(.42-.3*f),base=y+h*(.2+.62*f);
                box(x-width*.5,base,z-width*.5,width,h*(.31-.11*f),width,tint(color,.85+.32*f));
            }
            if(r<188) box(x-.38,y+h,z-.38,.76,1.23,.76,tint(color,1.25));
        }
        for(int i=0;i<2300;i++) {
            int x=hash(i,12)%303-151,z=hash(i,145)%350-127,y=at(x,z);
            if(y>12 || y< -2 || shore(x,z)<5 || Math.abs(x)<12 && z>193
                    || crater && burn(x,z)>.05 || z< -92 && x>20) continue;
            double h=.27+rnd(i,139)*.6;
            box(x+.2,y,z+.21,.5,h,.49,hash(i,z)%12==0 ? 0xe9c97b : 0x729034);
        }
    }

    private void flag(int x,int y,int z,int dir) {
        box(x-.17,y,z-.17,.34,10,.34,0x49372c);
        box(x-.41,y+9.9,z-.41,.82,.9,.82,0xeac467);
        for(int i=0;i<10;i++) {
            double wave=Math.sin(.68*i),xx=x+dir*i-(dir<0?1:0);
            int trim=Math.max(0,i-6);
            box(xx,y+8.5-3+.3*wave+.27*trim,z+.45*wave,1.03,3-.54*trim,.35,
                    i==2 ? 0xe8b84e : i<5 ? 0xb62c30 : 0x9c242d);
        }
    }

    private void tower(int x,int y,int z,int r,int h,boolean spire,boolean banner) {
        int roof=y+h;
        int stone=0xb2a99a;
        box(x-r,y,z-r+1,r*2,h,r*2-2,stone);
        box(x-r+1,y,z-r,r*2-2,h,r*2,stone);
        for(int k=0;k<4;k++) {
            double f=k%2==0 ? 1 : -1;
            for(int level=roof-5;level>y+4;level-=7) {
                if(k<2) box(x-.5,level,z+f*r-.17,1,2.9,.34,0x353238);
                else box(x+f*r-.17,level,z-.5,.34,2.9,1,0x353238);
            }
        }
        for(int i=1;i<=3;i++) {
            double w=r+.34*i;
            box(x-w,roof-3+i,z-w,2*w,.98,2*w,i==1 ? 0x615b5c : i==2 ? 0x908980 : 0x746a65);
        }
        int b=r+1;
        if(spire) {
            for(int i=0;i<=b;i++) {
                int rad=b-i;
                box(x-rad-.5,roof+1+2*i,z-rad-.5,rad*2+1,2.06,rad*2+1,
                        tint(0x304561,.85+(.22*((i+1)%2))+.035*i));
            }
            roof+=3+2*b;
        } else {
            for(int i=-b;i<=b;i+=2) {
                box(x+i-.5,roof,z-b-.5,1.08,2,1.12,stone);
                box(x+i-.5,roof,z+b-.5,1.08,2,1.12,stone);
                if(i==-b || i==b) continue;
                box(x-b-.5,roof,z+i-.5,1.12,2,1.08,stone);
                box(x+b-.5,roof,z+i-.5,1.12,2,1.08,stone);
            }
        }
        if(banner) flag(x,roof,z,x<0 ? -1 : 1);
        else if(spire) box(x-.25,roof,z-.25,.5,2,.5,0xe2bf64);
    }

    private void curtain(int x,int z,int w,int d) {
        box(x,34,z,w,10,d,0x93897d);
        box(x-.24,43,z-.24,w+.48,.6,d+.48,0x645c58);
        for(int i=0;i<Math.max(w,d);i+=3) {
            box(x+(w>d?i:0),44,z+(d>w?i:0),w>d?1.75:w,1.6,d>w?1.75:d,0xb6aa99);
            if(i%6==0)
                box(x+(w>d?i:-.28),34,z+(d>w?i:-.28),w>d?1.6:w+.56,7,d>w?1.6:d+.56,0x7f786f);
        }
    }

    private void castle() {
        box(-167,26,-99,62,8.2,50,0x756d67);
        box(-167.5,33,-99.5,63,1.2,51,0xa19586);
        curtain(-162,-96,52,3);
        curtain(-162,-55,22,3); curtain(-132,-55,22,3);
        curtain(-163,-96,3,44); curtain(-112,-96,3,44);
        tower(-162,34,-96,4,24,true,false);
        tower(-110,34,-96,5,21,true,true);
        tower(-162,34,-53,5,19,false,true);
        tower(-110,34,-53,5,19,false,false);
        box(-149,34,-88,27,24,23,0xa49582);
        box(-150,55,-89,29,3,25,0x5b5552);
        for(int i=0;i<10;i++) {
            box(-151,58+i,-90+i,31,1.07,27-i*2,tint(0x343d54,1+i*.024));
            if(i%3==0) box(-152,58+i,-90+i,1,1.3,27-i*2,0xaea390);
        }
        for(int i=0;i<5;i++) {
            box(-146+i*5,48,-65.25,1.75,5,.51,0x38323b);
            box(-146+i*5,49,-64.85,1.75,.45,.36,0xe0b562);
        }
        tower(-144,34,-82,7,39,true,true);
        tower(-121,34,-68,4,29,true,false);
        tower(-143,34,-53,3,14,true,false);
        tower(-129,34,-53,3,14,true,false);
        box(-140,40,-56,8,5,6,0xa09688);
        box(-140,39,-56,1,1,6,0xa09688); box(-133,39,-56,1,1,6,0xa09688);
        for(int i=0;i<5;i++) box(-139.4+1.5*i,38.1,-54,.43,2,1.2,0x3b2923);
        for(int i=0;i<39;i++) {
            int z=-49+i,h=34-Math.max(0,i-3);
            if(h<at(-136,z)) break;
            box(-139,h-2,z,6,2,1.03,i%2==0?0x877c71:0x948578);
            if(i%4==0) for(int x:new int[]{-140,-133}) {
                int base=Math.min(at(x,z)-1,h-2);
                box(x,base,z,1.3,h-base+1,1.3,0x766c62);
            }
        }
    }

    private void house(int x,int z,int w,int d,int h,int tile) {
        int floor=3;
        box(x,floor-4,z,w,5,d,0x79706a);
        box(x,floor+1,z,w,h-1,d,0xd5bc93);
        for(int i=0;i<3;i++) {
            double u=x+(w-.4)*i/2.;
            box(u-.12,floor+1,z-.19,.55,h-1,d+.38,0x5d3b29);
        }
        box(x-.31,floor+h-1,z-.31,w+.62,.6,d+.62,0x6a4730);
        for(int i=0;i<2;i++) {
            box(x+1+i*(w-3),floor+h-3.2,z+d,1.05,1.6,.22,0x443941);
        }
        box(x+w*.5-.66,floor+.9,z+d,1.31,2.2,.21,0x7e4d31);
        for(int i=0;i<=w/2;i++) {
            box(x+i-.84,floor+h+i,z-1,w-2*i+1.68,1.02,d+2,tint(tile,1+i*.055));
            if(w-2*i>2) box(x+i+1,floor+h+i,z-.16,w-2*i-2,.93,d+.32,0xbfa27d);
        }
        box(x+1,floor+h+1,z+1,1.1,4,1.1,0x67584e);
    }

    private void village() {
        int[] colors={0x873d29,0x72442e,0x854435,0x4d5763};
        for(int i=0;i<5;i++) for(int j=0;j<3;j++) {
            if(i==4 && j>0 || i==2 && j==1) continue;
            int x=55+i*13+hash(i,j)%3,z=-148+18*j+hash(j,i)%4;
            house(x,z,7+hash(z,x)%3,8+hash(x,z)%4,5+hash(i,z)%4,colors[hash(z,i)%4]);
        }
        tower(112,3,-126,4,22,true,true);
        house(104,-119,10,14,9,0x43536b);
        box(111.75,37,-126,.5,4,.5,0xe0be77);
        box(110.35,39,-126,3.3,.6,.5,0xe0be77);
        for(int i=0;i<12;i++) {
            int x=32+i*2;
            for(int j=0;j<6;j++) {
                int z=-141+j*6,y=at(x,z);
                if(crater && burn(x,z)>.1) continue;
                box(x,y,z,1.65,.52,5.87,i%3==0 ? 0x95933a : 0xc7a748);
            }
        }
        box(50,3.06,-97,76,.21,4,0xa78b67);
        int riverX=(int)river(-95);
        for(int i=-28;i<=28;i++) {
            int x=riverX+i;
            int h=6-(int)Math.floor(Math.abs(i)*.14);
            int base=-7;
            if(Math.abs(i)<11) base=(int)Math.floor(3.6-i*i*.067);
            if(Math.abs(i)>14 && Math.abs(i)<21) base=-1;
            box(x,base,-98,1.01,h-base,6,0x9b9182);
            for(int z:new int[]{-98,-93}) {
                box(x,h,z,1.01,i%4==0?1.4:.85,1,0x79716b);
                if(i%12==0) box(x+.21,h+1,z+.21,.55,2,.55,0x483427);
                if(i%12==0) box(x+.03,h+3,z+.03,.9,1,.9,0xffb94d);
            }
        }
    }

    private void altar() {
        box(-10,-7,201,20,21,18,0x514c4c);
        for(int i=0;i<3;i++) box(-10-i*.45,13.5+i*.52,201-i*.45,20+i*.9,.52,18+i*.9,
                i==1 ? 0xc49248 : 0x686065);
        for(int i=-5;i<5;i++) for(int j=-4;j<4;j++) {
            double x=i*2,z=210+j*2;
            int c=tint(0x746c6c,.88+.21*rnd(i,j));
            box(x,15,z,2,1,2,c);
            top(x+.08,16.008,z+.08,1.84,1.84,tint(c,1.12));
        }
        for(int k=0;k<4;k++) {
            double r=2.4+k*.22;
            for(int s:new int[]{-1,1}) {
                top(-r,16.013,210+s*r,2*r,.09,k==0||k==3?0xcfa554:0x51433a);
                top(s*r,16.013,210-r,.09,2*r,k==0||k==3?0xcfa554:0x51433a);
            }
        }
        for(int side:new int[]{-1,1}) {
            double x=side*9.52;
            box(x-.7,15.8,201,1.4,1.1,18,0x595057);
            for(int z=201;z<218;z+=4) box(x-.8,16.9,z,1.6,1.3,2,0x887e78);
            for(int z:new int[]{206,216}) {
                double cx=side*8.6;
                box(cx-.8,-2,z-.8,1.6,20.15,1.6,0x423d41);
                box(cx-.96,17.8,z-.96,1.92,.43,1.92,0xbe8c44);
                box(cx-1.18,18.23,z-1.18,2.36,.47,2.36,0x423638);
                for(int i=0;i<11;i++) {
                    double u=rnd(z,i)-.5,v=rnd(i,z)-.5;
                    box(cx+u*1.48-.18,18.7,z+v*1.48-.18,.37,2.3-2.7*Math.hypot(u,v),.37,
                            i%3==0?0xffb932:0xff6213);
                }
            }
        }
    }
}
