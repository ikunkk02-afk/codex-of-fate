#version 330 core

in vec2 uv;
out vec4 color;
uniform float time;
uniform mat4 invVP;
uniform vec3 eye;

const float PI = 3.14159265;
const float TAU = 6.28318531;
const vec3 altar = vec3(0.0, 181.0, -130.0);
const vec3 normal = vec3(0.0, -.55958, .82878);
const vec3 tangent = vec3(0.0, .82878, .55958);
const vec3 gold = vec3(1.65, 1.04, .36);
const vec3 pearl = vec3(1.90, 1.72, 1.01);
const vec3 carmine = vec3(1.12, .103, .043);
const mat2 octave = mat2(1.655, 1.235, -1.235, 1.655);

float sat(float x) { return clamp(x, 0.0, 1.0); }
float sq(float x) { return x*x; }
mat2 turn(float r) { return mat2(cos(r), sin(r), -sin(r), cos(r)); }
float hash(float n) {
    n = fract(n*.1031);
    n *= n+33.33;
    return fract(n*(n+n));
}
vec4 lattice(ivec3 cell) {
    uvec4 h = uvec4(cell.x*157 + cell.y*113 + cell.z*983) + uvec4(0,157,113,270);
    h = (h^(h>>16u))*0x7feb352du;
    h = (h^(h>>15u))*0x846ca68bu;
    return vec4(h^(h>>16u)) * (1.0/4294967296.0);
}
float field(vec3 p) {
    ivec3 cell = ivec3(floor(p));
    vec3 f = fract(p);
    f = f*f*(3.0-2.0*f);
    vec4 h = mix(lattice(cell), lattice(cell+ivec3(0,0,1)), f.z);
    vec2 l = mix(h.xz, h.yw, f.x);
    return mix(l.x, l.y, f.y);
}
float fractal(vec3 p) {
    float a = .535*field(p);
    p = vec3(octave*p.xy, p.z*2.03)+11.7;
    a += .263*field(p);
    p = vec3(octave*p.xy, p.z*2.17)+7.3;
    a += .135*field(p);
    return a + .067*field(vec3(octave*p.xy, p.z*1.96));
}
float jag(float x) {
    float i = floor(x);
    return mix(hash(i),hash(i+1.0),fract(x))-.5;
}

// The cloud layer follows a curved shell. The lower scud and upper anvils have
// independent velocities, and their illumination comes from the opening below.
vec3 firmament(vec3 ray, float storm, float fire, float flash, float ash) {
    float altitude = smoothstep(-.05,.64,ray.y);
    vec3 sun = normalize(vec3(-.59,.139,-1.0));
    float sunward = max(0.0,dot(ray,sun));
    float sunset = pow(sunward,9.0);
    vec3 horizon = mix(vec3(.82,.49,.43),vec3(1.16,.73,.39),sunset);
    vec3 dusk = mix(horizon,vec3(.125,.188,.337),pow(altitude,.38));
    dusk += vec3(1.25,.69,.25)*pow(sunward,218.0);
    dusk += vec3(1.6,1.36,.84)*smoothstep(.99978,.99985,sunward);
    vec3 murk = mix(vec3(.34,.245,.335),vec3(.068,.060,.133),pow(altitude,.44));
    vec3 sky = mix(dusk,murk,storm);
    sky += vec3(.41,.104,.021)*ash*(1.0-altitude);

    // The same world-space dome is visible from the ground and from above.
    vec3 base = eye + vec3(0.0,2240.0,130.0);
    float b = dot(base,ray), h = dot(base,base);
    float low = b*b-h+2390.0*2390.0;
    float high = b*b-h+2524.0*2524.0;
    float coverage = smoothstep(-.085,.16,ray.y);
    if (high>0.0 && coverage>0.0) {
        float start = max(0.0,-b+sqrt(max(0.0,low)));
        float stop = max(0.0,-b+sqrt(high));
        if (h>2390.0*2390.0 && b<0.0 && low>0.0) {
            start = max(0.0,-b-sqrt(high));
            stop = max(0.0,-b-sqrt(low));
        }
        const int STEPS = 32;
        // Interleave the samples between neighbouring rays. A single fixed
        // slice phase otherwise draws horizontal layers near the horizon.
        float phase=.04+.92*fract(52.982*fract(dot(gl_FragCoord.xy,vec2(.06711056,.00583715))));
        float stepLen = min(600.0,stop-start)/float(STEPS);
        float pass = 1.0;
        vec3 air = vec3(0.0);
        float wind = time*.043;
        for (int i=0; i<STEPS; ++i) {
            vec3 p = eye+ray*(start+(float(i)+phase)*stepLen);
            vec3 rel = p-altar;
            float height = sat((length(base+p-eye)-2390.0)/134.0);
            vec2 q = rel.xz+vec2(0.0,.32*rel.y);
            float radius = length(q);
            float shear = exp(-.0038*radius);
            q = turn(storm*shear*(2.76+time*.173)-.38*height*shear)*q;
            vec3 f = vec3(q*.0124+vec2(wind,-.47*wind),height*1.12+wind*.23);
            f.xy += .36*vec2(field(f*.88),field(f*.88+22.69));
            float n = fractal(f);
            float billow = n-.585+.195*storm-.60*sq(height-.46);
            billow -= .42*fire*(1.0-smoothstep(48.0,137.0,radius));
            float density = sat(5.6*billow);
            if (density<=.001) continue;
            float rim = sat(1.16-density*1.01);
            float side = sat(.56+2.35*(n-field(f+vec3(-.18,.05,.195))));
            float lit = sat(.27*side+.27*height+.53*rim);
            vec3 duskCloud = mix(vec3(.209,.175,.283),vec3(.86,.536,.46),lit);
            duskCloud += vec3(.79,.44,.22)*sunset*(.24+.76*rim);
            vec3 bank = mix(vec3(.016,.012,.046),vec3(.281,.242,.385),lit*lit);
            vec3 cloud = mix(duskCloud,bank,storm);
            float apron = exp(-abs(radius-111.0)*.0105);
            cloud += vec3(.74,.106,.041)*fire*apron*(.16+.55*rim+.33*side);
            cloud += vec3(1.18,.49,.165)*flash*exp(-.003*length(p.xz))*(.76+.53*rim);
            cloud += vec3(.21,.098,.048)*ash*exp(-.005*length(p.xz));
            float opacity = 1.0-exp(-.075*density*stepLen);
            air += cloud*pass*opacity;
            pass *= 1.0-opacity;
            if (pass<.018) break;
        }
        sky = mix(sky,air+pass*sky,coverage);
    }
    return sky;
}

// Polar coordinates are measured in turns so that the first and last glyphs
// meet exactly. The brush width is a physical size with a screen-space floor.
float ink(float d, float width, float px) {
    float aa = .70*px;
    return (1.0-smoothstep(max(0.0,width-aa),width+aa,abs(d)))*min(1.0,1.8*width/px);
}
float pen(vec2 p, vec2 a, vec2 b) {
    vec2 v = b-a;
    return length(p-a-v*sat(dot(p-a,v)/dot(v,v)));
}
float wedge(float a, float count) { return fract(a*count+.5)-.5; }

// An engraved alphabet built from a stem, angled ligatures, an open bowl and
// crossing strokes. All strokes share the baseline, unlike random noise.
float runes(float a, float r, float count, float center, float unit, float px) {
    if (abs(r-center)>1.4*unit) return 0.0;
    int ch = int(mod(floor(a*count+.5),count));
    int code = (ch*37 + (ch*ch+5)*17 + ch/3) % 13;
    vec2 q = vec2(wedge(a,count)*TAU*r/count,r-center)/unit;
    if ((ch&1)==1) q.x = -q.x;
    q.x += .085*q.y;
    float d = pen(q,vec2(-.34,-.85),vec2(-.34,.85));
    if (code==0 || code==3 || code==9 || code==10)
        d = min(d,pen(q,vec2(.34,-.85),vec2(.34,.85)));
    if (code==1 || code==6 || code==8 || code==12) {
        d = min(d,pen(q,vec2(-.34,.79),vec2(.42,.26)));
        d = min(d,pen(q,vec2(.42,.26),vec2(-.34,-.14)));
    }
    if (code==0 || code==2 || code==5 || code==7 || code==11)
        d = min(d,pen(q,vec2(-.34,.01),vec2(.44,.76)));
    if (code==0 || code==3 || code==5 || code==6 || code==10)
        d = min(d,pen(q,vec2(-.34,.12),vec2(.43,-.72)));
    if (code==4 || code==7 || code==9 || code==11) {
        d = min(d,pen(q,vec2(-.34,-.8),vec2(.38,-.18)));
        d = min(d,pen(q,vec2(.38,-.18),vec2(.05,.23)));
    }
    if (code==2 || code==3 || code==4 || code==8 || code==12)
        d = min(d,pen(q,vec2(-.58,-.50),vec2(.20,-.31)));
    if ((code&2)==0) d=min(d,pen(q,vec2(-.57,.90),vec2(-.06,.7)));
    return ink(d*unit,.084*unit,px);
}

// Two counter-rotating plates: a toothed calendar and a tracery rose. The
// angular sweeps are staggered so the engraving visibly writes itself.
vec3 calendar(vec2 p, float px, float t) {
    float r = length(p);
    if (r>1.24 || r<.56) return vec3(0);
    float angle = atan(p.y,p.x)/TAU;
    float a = angle+.022*t+.069*(1.0-smoothstep(1.7,3.7,t));
    float b = angle-.035*t;
    float draw = smoothstep(1.62,2.99,t)*1.16;
    float head = draw-abs(wedge(a,4.0))*2.0;
    float ready = smoothstep(-.01,.13,head);
    float glint = exp(-78.0*abs(head-.055));
    float rim = ink(r-.990,.004,px)+.67*ink(r-1.006,.0015,px);
    rim += .92*ink(r-.871,.0037,px)+.58*ink(r-.859,.0017,px);
    float d = abs(wedge(a,144.0))*TAU*r/144.0;
    float lengthTick = abs(wedge(a,24.0))<.082?.037:.015;
    float teeth = ink(d,.0024,px)*(1.0-smoothstep(lengthTick,lengthTick+px,abs(r-1.014)));
    float glyph = runes(a,r,52.0,.929,.047,px);
    float studs = length(vec2(wedge(a,52.0)*TAU*r/52.0,r-.975));
    float fill = 1.0-smoothstep(.046,.058,abs(r-.93));
    vec3 c = gold*(rim+.62*teeth+glyph*1.02)+pearl*ink(studs,.0045,px);
    c += vec3(.22,.027,.015)*fill + carmine*(.39*exp(-64.0*abs(r-.99))+.27*exp(-57.0*abs(r-.87)));
    c += glint*pearl*1.1*exp(-13.0*abs(r-.94));
    // A ring of eight long gilded finials, flanked by smaller ruby points.
    float k = wedge(b,8.0);
    vec2 f = r*vec2(sin(k*TAU/8.0),cos(k*TAU/8.0));
    float lance = abs(f.x)+.31*abs(f.y-1.013);
    float diamond = ink(lance-.054,.0034,px)+ink(lance-.029,.002,px);
    float point = exp(-74.0*lance);
    float pin = abs(wedge(b,16.0))*TAU*r/16.0+.65*abs(r-1.009);
    c += gold*(diamond+.82*ink(pin-.027,.0026,px))+pearl*3.4*point;
    c += carmine*.64*exp(-24.0*lance);
    return c*ready;
}

vec3 tracery(vec2 p, float px, float t) {
    float r=length(p), a=atan(p.y,p.x+.000001)/TAU;
    float spin = t*.036+.072*(1.0-smoothstep(1.87,3.74,t));
    float b=a-spin;
    float gate=smoothstep(1.82,3.39,t);
    float head=gate*1.22-2.0*abs(wedge(b,6.0));
    float show=smoothstep(0.0,.18,head);
    float circ=ink(r-.826,.0024,px)+ink(r-.443,.004,px)+.58*ink(r-.429,.0016,px);
    float u = wedge(b,12.0)*TAU/12.0;
    vec2 rose=r*vec2(cos(u),abs(sin(u)));
    float arch = abs(length(rose-vec2(.566,-.095))-.265);
    float petal=ink(arch,.003,px)+.48*ink(arch-.016,.0019,px);
    petal *= smoothstep(.443,.454,r)*(1.0-smoothstep(.819,.831,r));
    float facet=abs(rose.x-.661)*.55+rose.y;
    float gems=ink(facet-.063,.0025,px)+.83*ink(facet-.039,.0016,px);
    float rays=ink(rose.y,.0018,px)*(1.0-smoothstep(.79,.806,r))*smoothstep(.45,.53,r);
    vec2 q=abs(turn(-spin*TAU)*p);
    float oct = min(abs(max(q.x,q.y)-.568),abs(.707107*(q.x+q.y)-.568));
    float braces=ink(oct,.0037,px)+.55*ink(oct-.014,.0015,px);
    float center=ink(r-.338,.003,px)+.66*ink(r-.351,.0015,px);
    float script=runes(a+t*.061,r,28.0,.390,.034,px);
    vec3 c = gold*(circ+.73*petal+.69*gems+.43*rays+center+.86*script);
    c += vec3(1.41,.45,.083)*braces+pearl*1.62*exp(-72.0*facet);
    c += carmine*(.21*exp(-67.0*arch)+.22*exp(-48.0*oct)+.21*exp(-48.0*abs(r-.443)));
    return c*show;
}

vec3 insignia(vec2 p, float px, float t) {
    float r=length(p);
    if (r>.41) return vec3(0.0);
    float a=atan(p.y,p.x+.000001)/TAU;
    float angle = wedge(a+.045*t,6.0)*TAU/6.0;
    float star = abs(cos(PI/3.0-abs(angle))*r-.157);
    float inner = ink(star,.004,px)+.60*ink(star-.013,.0022,px);
    float corona = ink(r-.292,.0016,px)+ink(r-.323,.0028,px);
    vec2 e=abs(p);
    float lid=length(e+vec2(0,.092))-.189;
    float pupil=e.x+.30*e.y-.024;
    float bloom=(1.0-smoothstep(3.78,4.34,t));
    vec3 c=gold*(corona+inner)+carmine*.40*exp(-51.0*star);
    c += pearl*(ink(lid,.005,px)+.68*ink(lid-.016,.0021,px)+ink(r-.066,.004,px));
    c += carmine*exp(-18.0*abs(lid)) + pearl*1.66*(1.0-smoothstep(-px,px,pupil));
    c += vec3(1.05,.57,.18)*exp(-14.0*r);
    return c*bloom*smoothstep(1.5,1.92,t);
}

// Beyond the metalwork, radial faults propagate ahead of the advancing rim.
// Anchors stay fixed while the corona and the star field rotate independently.
vec3 fractures(vec2 p, float px, float t) {
    float r=length(p);
    if (r<.83 || r>2.45) return vec3(0);
    const float sectors=15.0;
    float turns=atan(p.y,p.x)/TAU+.007;
    float id=mod(floor(turns*sectors+.5),sectors);
    float seed=id*43.0+2.3;
    float along=r-1.0;
    float side=wedge(turns,sectors)*TAU*r/sectors;
    float shift=.112*jag(seed+7.6*r)+.064*jag(seed+19.7*r)+.027*jag(seed+51.0*r)+.013*jag(seed+103.0*r);
    float channel=side+shift;
    float split=fract(4.2*r+seed);
    float fork=channel+sign(jag(seed+floor(4.2*r+seed)))*split*(.11+.053*jag(seed+r*92.0));
    float front=smoothstep(2.75,4.39,t+.42*hash(seed));
    float reach=(.22+1.07*hash(seed+.7))*front;
    float on=smoothstep(.83,1.11,r)*(1.0-smoothstep(reach-.16,reach,along));
    float glow=.34+.39*hash(seed)+.20*sin(5.2*t+id);
    float branch=ink(fork,.0017,px)*(1.0-split)*.49;
    float stroke=ink(channel,.0029,px)+branch;
    return on*glow*(vec3(1.37,.54,.164)*stroke+carmine*(.76*exp(-171.0*abs(channel))+.34*exp(-25.0*abs(channel))));
}

// The smaller bodies pierce fixed points on the plane, while both plates
// continue to rotate. Entries are (along, high, radius, birth) in Starfall.breach.
vec3 vents(vec2 p, vec3 plate, float t) {
    const vec4 sites[6]=vec4[6](
        vec4(-53,-24,9,4.47), vec4(62,20,7.5,4.97), vec4(-75,24,10,5.54),
        vec4(77,-19,9,5.92), vec4(17,67,6,6.12), vec4(-13,-62,5,6.49)
    );
    for (int i=0; i<6; i++) {
        float age=t-sites[i].w;
        float life=smoothstep(-.11,.56,age)*(1.0-smoothstep(1.43,2.55,age));
        vec2 v=(p*110.0-sites[i].xy)/sites[i].z;
        float r=length(v);
        if (life<.001 || r>2.25) continue;
        float n=fractal(vec3(v*2.8,age*.86+float(i)));
        float edge=r-1.16*life+.43*(n-.47);
        float inside=1.0-smoothstep(-.15,.09,edge);
        plate=mix(plate,vec3(.076,.006,.019),life*inside);
        plate+=life*(.48+.75*n)*(vec3(1.46,.29,.026)*exp(-6.6*abs(edge))+
            vec3(1.09,.54,.11)*exp(-21.0*abs(edge)));
    }
    return plate;
}

vec3 summoning(vec3 sky, vec3 ray, float angular, float t) {
    if (t<1.46 || t>10.63) return sky;
    float cosine=dot(ray,normal);
    if (abs(cosine)<.0001) return sky;
    float dist=dot(altar-eye,normal)/cosine;
    if (dist<0.0) return sky;
    vec3 rel=eye+ray*dist-altar;
    vec2 q=vec2(rel.x,dot(rel,tangent))/110.0;
    float radius=length(q);
    if (radius>2.52) return sky;
    float close=1.0-smoothstep(8.78,10.59,t);
    float reveal=smoothstep(1.5,3.36,t);
    float size=.095+.905*(1.0-sq(1.0-reveal))+.19*(1.0-close);
    float footprint=clamp(angular*dist/(110.0*max(.09,abs(cosine))),.00018,.08);
    float px=footprint/size;
    vec2 p=q/size;
    float r=length(p);
    float door=smoothstep(1.54,2.18,t)*close;
    float open=smoothstep(3.68,4.94,t)*(1.0-smoothstep(8.53,10.06,t));
    vec3 col=sky;
    if (r<1.65) {
        vec2 swirl=turn(.16*t+.81*r)*p;
        vec3 f=vec3(swirl*4.1,t*.24);
        float n=fractal(f);
        float v=fractal(vec3(swirl*11.7+n,-t*.39));
        float edge=r-1.072+.158*(n-.5)+.115*(v-.5);
        float plate=1.0-smoothstep(-.077,.082,edge);
        vec3 ground=vec3(.069,.014,.046)+vec3(.21,.028,.021)*n*v;
        col=mix(col,ground,door*plate*.89);
        col+=door*vec3(.67,.035,.005)*exp(-13.0*abs(edge))*(.27+1.13*v);
        col+=door*vec3(1.18,.24,.026)*exp(-94.0*abs(edge))*(.23+1.06*n);
        float maw=r-open*.37+.112*(v-.48)+.083*(n-.5);
        float voidMask=(1.0-smoothstep(-.014,.008,maw))*open;
        col=mix(col,vec3(.038,.002,.017),voidMask);
        col+=open*(vec3(1.47,.215,.032)*exp(-24.0*abs(maw))+
                   vec3(1.39,.65,.22)*exp(-162.0*abs(maw)))*(.37+.91*v);
        float flare=exp(-sq((t-3.86)*5.2));
        col+=flare*(vec3(1.36,.67,.31)*exp(-8.1*r)+vec3(.76,.186,.016)*exp(-69.0*abs(r-.985)));
    }
    // The middle plate sits a little in front of the outer calendar.
    vec2 parallax=vec2(ray.x,dot(ray,tangent))/cosine;
    float lift=.058*smoothstep(2.09,3.94,t);
    vec3 metal=calendar(p,px,t)+tracery(p+lift*parallax,px,t)+insignia(p,px,t);
    col += close*min(metal,vec3(2.08,1.83,1.18))*(1.0-.82*open*(1.0-smoothstep(.23,.46,r)));
    col += close*fractures(q,footprint,t);
    if (t>4.32 && t<9.08) col=vents(q,col,t);
    return col;
}

void main() {
    vec4 point=invVP*vec4(uv*2.0-1.0,1.0,1.0);
    vec3 ray=normalize(point.xyz-point.w*eye);
    float angular=max(length(dFdx(ray)),length(dFdy(ray)));
    float t=time;
    float storm=smoothstep(.79,1.45,t)*(1.0-.65*smoothstep(14.0,24.0,t));
    float fire=smoothstep(1.52,3.94,t)*(1.0-smoothstep(8.64,11.42,t));
    float after=max(0.0,t-12.0);
    float flash=smoothstep(11.995,12.10,t)*(1.42*exp(-after*2.74)+.56*exp(-after*.55));
    float ash=smoothstep(12.0,13.57,t)*(1.0-smoothstep(14.82,24.0,t));
    vec3 sky=firmament(ray,storm,fire,flash,ash);
    sky=summoning(sky,ray,angular,t);
    vec3 impact=vec3(0.0,9.0,0.0)-eye;
    float toward=sat(dot(ray,impact)/max(.1,length(impact)));
    sky+=vec3(1.11,.63,.27)*flash*(.18+pow(toward,5.0));
    sky+=vec3(1.07,.96,.74)*flash*.44*exp(-after*4.3);
    color=vec4(max(sky,vec3(0)),1.0);
}
