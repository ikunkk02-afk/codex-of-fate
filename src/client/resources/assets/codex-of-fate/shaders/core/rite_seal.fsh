#version 150

in vec2 uv;
uniform sampler2D Sampler0; // engraved strokes, penumbra, jewels
uniform vec4 Rite;          // tick, raised band, book halo, flash strength
uniform float FirstPillar;
out vec4 fragColor;

const float TAU=6.2831853;
const vec3 ruby=vec3(1.0,.023,.049);
const vec3 brass=vec3(1.0,.48,.095);
const vec3 ivory=vec3(1.0,.88,.54);

float stroke(float d, float w, float aa) {
    return (1.0-smoothstep(.4*w,w+aa,abs(d)))*min(1.0,2.3*w/aa);
}

vec3 script(float u, float v, float band, vec2 footprint) {
    if (v<=0.0 || v>=1.0) return vec3(0);
    vec2 p=vec2(u,(band+v)*.5);
    vec2 dx=vec2(min(.003,footprint.x*.33),0);
    vec2 dy=vec2(0,min(.03,footprint.y*.17));
    vec3 ink=(texture(Sampler0,p+dx+dy).rgb+texture(Sampler0,p-dx+dy).rgb
             +texture(Sampler0,p+dx-dy).rgb+texture(Sampler0,p-dx-dy).rgb)*.25;
    return ink;
}

vec3 illuminate(vec3 mark, vec3 metal) {
    return mark.r*metal*1.34+mark.g*mix(ruby,metal,.36)*1.26+mark.b*ivory*1.8;
}

// The acute points of two nested squares inscribed in a moving wheel.
float octagram(float turn, float r) {
    vec2 p=abs(vec2(cos(TAU*turn),sin(TAU*turn)))*r;
    return min(abs(max(p.x,p.y)-.472),abs((p.x+p.y)*.707107-.472));
}

float shock(float age, float radius, float aa) {
    float u=clamp(age/22.0,0.0,1.0);
    float d=radius-1.14*u*(2.0-u);
    return (1.0-u)*smoothstep(0.0,.08,u)*(1.24*stroke(d,.009,aa)+.5*stroke(d+.052,.004,aa)
           +exp(-33.0*abs(d)));
}

vec4 floorSeal(vec2 p) {
    float t=Rite.x;
    float r=length(p);
    float a=atan(p.y,p.x+.000001)/TAU;
    float aa=max(.0007,.66*fwidth(r));
    vec2 width=vec2(fwidth(a),fwidth(r));
    if (r>1.18) return vec4(0);
    float wake=smoothstep(5.0,43.0,t);
    float drain=smoothstep(337.0,405.0,t);
    float forge=smoothstep(412.0,448.0,t);
    float front=.18+.97*wake-r;
    float alpha=smoothstep(-.03,.062,front)*smoothstep(0.0,13.0,t)
               *(1.0-smoothstep(522.0,546.0,t+18.0*r));
    float spin=.00091*t+.081*drain+.14*forge;
    float b=a+spin, c=a-1.48*spin;
    vec3 outer=script(b,(r-.754)/.237,1.0,width/vec2(1,.237));
    vec3 inner=script(c,(r-.48)/.24,0.0,width/vec2(1,.24));
    vec3 small=script(-b,(r-.151)/.204,1.0,width/vec2(1,.204));

    // Fold all quadrants onto the actual sockets. Each pair shares a flame cue.
    vec2 q=abs(p);
    q=vec2(min(q.x,q.y),max(q.x,q.y));
    vec2 socket=vec2(dot(q,vec2(.936329,-.351123)),dot(q,vec2(.351123,.936329)));
    float tall=step(abs(p.x),abs(p.y));
    float order=p.x*p.y>0.0 ? 1.0-tall : 2.0+tall;
    float age=t-126.0-8.0*mod(order-FirstPillar,4.);
    float on=smoothstep(-4.0,1.0,age);
    float pulse=on*(1.0-smoothstep(1.0,12.0,age));
    float well=length(socket-vec2(0,1));
    float beacon=stroke(well-.121,.008,aa)+stroke(well-.096,.004,aa)
                 +2.0*exp(-17.0*well);
    float vein=stroke(abs(socket.x)-.014,.0034,aa)*(1.0-smoothstep(.73,.99,r));
    float spoke=stroke(socket.x,.004,aa)+.21*exp(-52.0*abs(socket.x));
    float current=fract(.39-t*.033-socket.y+age*.005);
    float flow=(vein+spoke)*(1.0+1.75*exp(-8.0*current))*smoothstep(.16,.34,r);
    float d=octagram(c+.0625,r);
    float star=stroke(d,.006,aa)+.64*stroke(d-.023,.0027,aa);
    float petal=abs(length(vec2(socket.x,socket.y-.43))-.29);
    float lace=stroke(petal,.003,aa)+.48*stroke(petal-.021,.002,aa);
    float ring=stroke(r-.732,.006,aa)+stroke(r-.71,.0026,aa)+stroke(r-.991,.004,aa)
              +stroke(r-.386,.005,aa)+stroke(r-.172,.006,aa);
    float glow=exp(-28.0*abs(r-.843))+exp(-29.0*abs(r-.25))+.6*exp(-65.0*d);
    float compass=abs(fract(c*8.0)-.5)*.45+abs(r-.4);
    float cuts=stroke(compass-.073,.005,aa)+exp(-38.0*compass);
    float wave=.72*shock(t-12.0,r,aa)+shock(t-42.0,r,aa)+.63*shock(t-149.0,r,aa)+shock(t-442.0,r,aa);
    float beat=.5+.5*cos(50.26548*b-.062*t);
    vec3 fire=mix(ruby,brass,.72*forge);
    vec3 color=illuminate(outer,brass)+illuminate(inner,fire)+illuminate(small,brass);
    color+=fire*(.43*glow+star+.26*lace+.42*flow+1.5*exp(-36.0*abs(front)));
    color+=brass*(ring+cuts+.39*lace+.36*flow*on+on*beacon*(.68+pulse));
    color+=ivory*(.46*ring*beat+pulse*beacon+.57*cuts+wave*(.4+.7*Rite.w));
    float base=1.0-smoothstep(.94,1.065,r);
    float coverage=clamp(.69*base+ring+glow*.41+on*beacon+flow*.58+star+wave,0.0,1.0);
    color*=(.81+.19*beat+.24*drain)*(1.0-.55*smoothstep(437.0,460.0,t));
    // Premultiplied ink over the floor keeps the design visible even over snow.
    return vec4((vec3(.055,.002,.019)*coverage+color)*alpha,coverage*alpha);
}

vec4 aureole(vec2 p) {
    float t=Rite.x-150.0;
    float r=length(p);
    float a=atan(p.y,p.x+.000001)/TAU;
    float aa=max(.00065,.7*fwidth(r));
    vec2 width=vec2(fwidth(a),fwidth(r));
    float b=a+.00138*t+.067*smoothstep(338.0,354.0,t);
    float c=a-.0021*t;
    vec3 brasswork=script(b,(r-.734)/.33,1.0,width/vec2(1,.33));
    vec3 points=script(c,(r-.50)/.28,0.0,width/vec2(1,.28));
    float arc=abs(fract(16.0*c+.5)-.5);
    float tips=arc*.52+abs(r-1.02);
    float needles=stroke(tips-.114,.006,aa)+stroke(arc,.023,aa)*smoothstep(.97,1.01,r)
                  *(1.0-smoothstep(1.04,1.38,r));
    float glow=exp(-12.0*abs(r-.79));
    float flare=pow(.5+.5*cos(8.0*TAU*c),28.0)*exp(-7.0*abs(r-.97));
    float rays=pow(.5+.5*cos(80.0*TAU*b),4.0)*exp(-7.0*abs(r-.94));
    float shockwave=shock(t-350.0,r,aa)*Rite.w;
    vec3 color=illuminate(brasswork,brass)+illuminate(points,vec3(1.0,.22,.04));
    color+=brass*(.51*glow+needles+.37*rays)+ivory*(2.2*flare+shockwave);
    float backing=1.0-smoothstep(.58,1.09,r);
    float coverage=clamp(.91*backing+.49*glow+brasswork.r+.45*needles,0.0,1.0);
    float dim=smoothstep(303.0,322.0,t)+.35*smoothstep(342.0,353.0,t);
    return vec4(vec3(.056,.008,.034)*backing+color*(1.0-.29*dim),coverage)*Rite.z;
}

// A final echo of the celestial eye on the book's moving cover.
vec4 iris(vec2 p) {
    float t=Rite.x-150.0;
    float awake=smoothstep(350.0,354.0,t)*(1.0-smoothstep(367.0,385.0,t));
    float flash=Rite.w*(1.0-smoothstep(354.0,361.0,t));
    vec2 eye=p*vec2(4.3,2.0);
    eye.y/=max(.03,awake);
    float r=length(eye);
    float a=atan(eye.y,eye.x+.00001);
    float rim=exp(-17.0*abs(r-.86));
    float fire=.55+.24*sin(23.0*a+r*8.0)+.2*cos(49.0*a-3.0*r);
    float slit=abs(eye.x)-(.12+.07*flash)*max(0.0,1.0-eye.y*eye.y);
    float mask=1.0-smoothstep(.82,1.04,r);
    vec3 heat=ruby*(.53+fire*.58)+brass*(.4*fire+rim+.95*exp(-12.0*abs(slit)));
    vec3 color=mask*heat*smoothstep(-.02,.06,slit);
    color+=ivory*1.6*exp(-18.0*length(eye-vec2(.29,.31)));
    color+=ruby*.64*exp(-r*1.24)+brass*.76*rim;
    color+=flash*vec3(1.0,.34,.061)*exp(-22.0*abs(p.y)-2.5*abs(p.x));
    return vec4(color,mask*.8)*awake*(1.0-smoothstep(.68,1.0,max(abs(p.x),abs(p.y))));
}

// First the orbit contracts to a hot core. Its outward wave uncovers
// the physical cover. Suppress the glint with reduced lightning flashes.
vec4 bindHeart(vec2 p) {
    float t=Rite.x, r=length(p);
    float aa=max(.00065,.65*fwidth(r));
    float gather=smoothstep(417.,441.,t);
    float release=smoothstep(441.,465.,t);
    float arc=atan(p.y,p.x+.00001);
    float shell=.46*(1.-gather)+.026;
    float collapse=abs(r-shell);
    float segments=pow(.5+.5*cos(8.*arc-t*.35),3.);
    float filigree=(.42+.58*segments)*(stroke(collapse,.004,aa)+.45*exp(-63.*collapse));
    float rings=filigree*gather*(1.-smoothstep(439.,442.,t));
    float wave=shock(t-441.,r,aa)*(1.-smoothstep(.74,.99,r))*.78;
    float hot=smoothstep(433.,441.,t)*(1.-smoothstep(442.,452.,t));
    float core=exp(-r*16.)+exp(-abs(p.y)*145.-abs(p.x)*6.)*.87;
    vec3 col=(brass+.3*ruby)*rings+mix(brass,ivory,.44)*wave;
    col+=ivory*hot*core*(.38+2.1*Rite.w);
    return vec4(col,clamp(.24*rings+.16*wave,0.,.8))*(1.-release);
}

void main() {
    if (uv.x>18.0) {
        fragColor=bindHeart(uv-vec2(20,0));
    } else if (uv.x>14.0) {
        float d=abs(uv.x-16.0);
        vec3 edge=uv.y<0.0 ? brass : ruby;
        float core=stroke(d,.082,max(.012,.62*fwidth(d)));
        vec3 light=edge*(1.4*exp(-5.6*d)+.26*exp(-2.75*d))+ivory*core;
        fragColor=vec4(light,core*.81)*abs(uv.y);
    } else if (uv.x>10.0) {
        fragColor=iris(uv-vec2(12,0));
    } else if (uv.x>7.0) {
        float u=uv.x-8.0;
        vec3 ink=script(u+.00155*Rite.x,uv.y,1.0,fwidth(uv));
        float heat=.46+.33*cos(8.0*TAU*u-Rite.x*.19);
        fragColor=vec4(illuminate(ink,brass),ink.r*.8)*Rite.y*(.59+heat);
    } else if (uv.x>2.0) {
        fragColor=aureole(uv-vec2(4,0));
    } else {
        fragColor=floorSeal(uv);
    }
}
