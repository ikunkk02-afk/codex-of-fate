#version 150
uniform sampler2D Sampler0; // opaque depth
uniform sampler2D Sampler1; // two-packed noise slices
uniform sampler2D Sampler2; // opaque scene
uniform sampler2D Sampler3; // foliage atlas
uniform sampler2D Sampler4; // low-res cloud volume
uniform sampler2D Sampler5; // low-res eruption volumes
uniform mat4 Project;
uniform mat4 Unproject;
uniform vec3 eye;
uniform vec4 Fall; // seconds, motion, visibility, caster view
uniform vec2 Forward;
uniform float ViewRadius;
uniform vec4 BirthA, BirthB; // body start times in seconds, then the crater radius
in vec2 uv;
out vec4 fragColor;

uniform mat4 HeadsA, HeadsB;
uniform mat4 TailsA, TailsB;
vec4 head(int i) { return i<4?HeadsA[i]:HeadsB[i-4]; }
vec4 tail(int i) { return i<4?TailsA[i]:TailsB[i-4]; }

const float PI = 3.14159265;
const float TAU = 6.28318531;
const float gateRadius = 132.;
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
float field(vec3 p) {
    vec3 grid=floor(p), f=fract(p);
    f=f*f*(3.-2.*f);
    vec2 texel=grid.xy+vec2(37,17)*grid.z+f.xy;
    vec2 n=textureLod(Sampler1,fract((texel+.5)/256.),0.).rg;
    return mix(n.x,n.y,f.z);
}

float fractal(vec3 p) {
    float a = .535*field(p);
    p = vec3(octave*p.xy, p.z*2.03)+11.7;
    a += .263*field(p);
    p = vec3(octave*p.xy, p.z*2.17)+7.3;
    a += .135*field(p);
    return a + .067*field(vec3(octave*p.xy, p.z*1.96));
}
float hash(float n) {
    n = fract(n*.1031);
    n *= n+33.33;
    return fract(n*(n+n));
}
float jag(float x) {
    float i = floor(x);
    return mix(hash(i),hash(i+1.0),fract(x))-.5;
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
    float arc=smoothstep(3.5,4.1,t)*(1.-smoothstep(7.65,9.8,t));
    float surge=exp(-sq((t-6.16-.36*hash(seed)) * 3.2));
    float glow=.34+.39*hash(seed)+.20*sin(5.2*t+id)+arc*(.28+surge*Fall.y);
    float branch=ink(fork,.0017,px)*(1.0-split)*.49;
    float stroke=ink(channel,.0029,px)+branch;
    return on*glow*(vec3(1.5,.84,.39)*stroke+carmine*(.76*exp(-171.0*abs(channel))+.34*exp(-25.0*abs(channel))));
}

// The smaller bodies pierce fixed points on the plane, while both plates
// continue to rotate. Entries are (along, high, radius, birth) in StarfallPath.
vec3 vents(vec2 p, vec3 plate, float t) {
    const vec4 sites[6]=vec4[6](
        vec4(-64,-29,9,4.47), vec4(74,24,7.5,4.97), vec4(-90,29,10,5.54),
        vec4(92,-23,9,5.92), vec4(20,80,6,6.12), vec4(-16,-74,5,6.49)
    );
    for (int i=0; i<6; i++) {
        float age=t-sites[i].w;
        float life=smoothstep(-.11,.56,age)*(1.0-smoothstep(1.43,2.55,age));
        vec2 v=(p*gateRadius-sites[i].xy)/sites[i].z;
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
    vec2 q=vec2(rel.x,dot(rel,tangent))/gateRadius;
    float radius=length(q);
    if (radius>2.52) return sky;
    float close=1.0-smoothstep(8.78,10.59,t);
    float reveal=smoothstep(1.5,3.36,t);
    float size=.095+.905*(1.0-sq(1.0-reveal))+.19*(1.0-close);
    float footprint=clamp(angular*dist/(gateRadius*max(.09,abs(cosine))),.00018,.08);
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
        float maw=r-open*(1.12*head(0).w/gateRadius)+.112*(v-.48)+.083*(n-.5);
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
    // On commitment the broken seal sends a ripple out through the clouds.
    // It travels in the same inclined plane as the engraved plates.
    if (t>5.98 && t<7.6) {
        float pulse=smoothstep(5.98,6.15,t)*(1.-smoothstep(6.64,7.6,t));
        float wave=radius-.35-1.45*(t-6.)+.054*jag(37.*radius+46.*q.y);
        float filaments=fractal(vec3(q*8.,t));
        col+=pulse*(.25+filaments)*vec3(1.36,.45,.13)*
            (exp(-abs(wave)*37.)+.31*exp(-abs(wave)*7.))*(.36+.64*Fall.y);
    }
    if (t>4.32 && t<9.08) col=vents(q,col,t);
    return col;
}

float cloud(vec3 p) {
    float a=field(p);
    p=p.yzx*2.12+43.7;
    a+=.52*field(p);
    p=p.zxy*2.04+8.3;
    a+=.25*field(p);
    return (a+.13*field(p*2.07))*.526;
}

vec3 fire(float k) {
    vec3 heat=mix(vec3(.28,.036,.026),vec3(1.,.205,.019),smoothstep(.09,.47,k));
    heat=mix(heat,vec3(1.29,.59,.062),smoothstep(.4,.75,k));
    return mix(heat,vec3(1.49,1.21,.66),smoothstep(.65,1.02,k));
}


vec3 plume(vec3 ray,float cutoff,int i,float time) {
    float r=head(i).w;
    float age=time-(i<4?BirthA[i]:BirthB[i-4]);
    float arrival=tail(i).w;
    if(age<=.05||arrival<=0.)return vec3(0);
    vec3 center=head(i).xyz-eye;
    float d=dot(center,ray);
    float speed=1.-smoothstep(0.,4.65,arrival);
    vec3 delta=tail(i).xyz;
    vec3 path=(delta+vec3(0,1,-1))*(i==0?5.25:3.65);
    vec3 edge=ray*d-center;
    float h=length(edge)/r;
    float trans=smoothstep(.12,.74,age);
    float rim=abs(h-1.05);
    float vis=smoothstep(-.88,.15,(cutoff-d)/r)*smoothstep(0.,1.4,d/r);
    float halo=exp(-3.6*max(0.,h-1.))*vis;
    vec3 light=vec3(.98,.22,.02)*(.34+.44*speed)*halo;
    light+=vec3(1.2,.43,.05)*exp(-21.*rim)*vis;
    if(i==0 && h<1.86 && age>1.3) {
        // Compress the air at the leading face, peel turbulent sheets off its sides.
        vec3 wake=normalize(path);
        float leading=dot(-wake,edge)/r;
        float billow=cloud(edge*.094+3.8*time*wake);
        float hot=h-1.17+.26*(billow-.5);
        float shell=exp(-abs(hot)*15.)+.43*exp(-abs(hot-.075)*45.);
        light+=vec3(1.51,.68,.18)*vis*shell*(.63+billow)*speed*smoothstep(-.64,.54,leading);
    }
    if(age<1.3||speed<.005)return light*trans;
    vec3 travel=path-ray*dot(path,ray);
    float k=clamp(dot(edge,travel)/max(.001,dot(travel,travel)),0.,1.);
    float axis=length(edge-travel*k)/r;
    // Keep the part of the trail still in front of us when the head passes
    // the lens. Culling on the head alone cuts a sharp diagonal across the sky.
    float depth=d+dot(path,ray)*k;
    if(axis>1.91||k>.995||depth>cutoff+.08*r||depth<0.)return light*trans;
    vec3 rel=(edge-travel*k)/r;
    vec3 q=3.6*rel+normalize(path)*(k*9.1-time*5.);
    float noise=cloud(q);
    float eddy=axis+.79*k+1.02*(noise-.55);
    float plasma=(1.-smoothstep(.08,1.42,eddy))*(1.-smoothstep(.39,.99,k));
    if(i==0) {
        float flame=cloud(q*2.15+2.1*noise+time);
        float roll=abs(eddy-.96+.37*(flame-.5));
        plasma+=exp(-roll*6.)*(.28+flame)*(1.-smoothstep(.12,.88,k));
    }
    float visible=smoothstep(-.07,.34,(cutoff-depth)/r)*smoothstep(.42,2.,depth/r);
    light+=fire(plasma)*plasma*(1.21+.62*noise)*visible*speed;
    return light*trans;
}


// Bend only flexible vegetation at the advancing gust. Texture coordinates
// follow the world's XZ axes even when the shot looks diagonally at the site.
vec3 bend(vec3 point, float radius, float t, vec3 color) {
    vec2 world=mat2(-Forward.y,Forward.x,-Forward.x,-Forward.y)*point.xz;
    vec2 plant=texture(Sampler3,(world+40.5)/80.).rg*255.;
    float h=point.y-(plant.x-64.);
    if(plant.y>.5 && h>0. && h<plant.y+.05) {
        float front=t-.0065*radius;
        float gust=smoothstep(10.1,12.,front)*(1.-smoothstep(12.,13.,front));
        float tilt=gust*(.8+.2*sin(t*14.4+radius*.42))*smoothstep(0.,plant.y,h);
        vec2 move=point.xz/max(1.,radius)*tilt*min(.55,.25*plant.y);
        vec4 source=Project*vec4(point-eye-vec3(move.x,-.12*tilt,move.y),1.);
        vec3 sampleColor=texture(Sampler2,.5+.5*source.xy/source.w).rgb;
        float w=smoothstep(0.,.16,tilt)*(1.-smoothstep(33.,39.,radius));
        return mix(color,sampleColor,w);
    }
    return color;
}

// A rolling bank of dust hugs the outer valley as the camera crosses the
// render-distance boundary. Anchor the noise in space, not to the screen.
vec3 valley(vec3 color, vec3 ray, vec3 point, bool sky, float t) {
    if(Fall.w<.5 || ray.y>.27) return color;
    if(t<7.78) {
        // Haze on the casting ledge hides the far edge of recently streamed terrain.
        float edge=smoothstep(.5*ViewRadius,.94*ViewRadius,length(point-eye));
        float veil=edge*(1.-smoothstep(-.18,.064,ray.y));
        vec3 haze=mix(vec3(.65,.73,.91),vec3(.122,.087,.162),smoothstep(.72,1.51,t));
        return mix(color,haze,veil);
    }
    float distanceToGround=max(75.,eye.y+24.)/sqrt(.053+ray.y*ray.y);
    vec3 p=eye+ray*min(450.,distanceToGround);
    // The section grid is centered on the landing site from the tracking
    // shot at nine chunks, from the wide at seven, or on the camera below that.
    float flight=ViewRadius>=131.?0.:ViewRadius>=99.?1.-step(9.45,t):1.;
    float distanceToEdge=length(point.xz-eye.xz*flight);
    float extent=min(mix(156.,194.,flight),ViewRadius);
    float edge=sky?1.:smoothstep(min(extent*.86,max(extent*.71,BirthB.w)),extent,distanceToEdge);
    if(t>=9.45 && t<14.65) {
        // Keep the near ledge and treeline clear in the low-angle shot.
        float layer=length(point-eye)/max(94.,length(eye));
        edge*=smoothstep(.36,.95,layer);
    }
    edge*=1.-smoothstep(-.085,.27,ray.y);
    edge*=smoothstep(13.,53.,length(point-eye));
    if(edge<=.001) return color;
    vec3 q=p*.018+vec3(-.123*t,.09*t,.063*t);
    float mass=cloud(q+field(q*.71+7.31));
    float textureDetail=cloud(q*2.7+mass);
    float lit=smoothstep(.26,.82,.73*mass+.27*textureDetail);
    float blast=smoothstep(11.89,12.37,t)*(1.-smoothstep(13.6,17.9,t));
    float dawn=smoothstep(16.,24.,t);
    vec3 shade=mix(vec3(.084,.063,.112),vec3(.36,.287,.38),lit);
    shade+=dawn*mix(vec3(.059,.067,.079),vec3(.18,.158,.115),lit);
    shade+=blast*vec3(.34,.118,.031)*(.37+lit);
    shade+=vec3(.21,.067,.014)*exp(-.008*length(p.xz))*(.37+mass);
    return mix(color,shade,edge);
}

float heat(vec3 rgb) {
    return smoothstep(.62,.91,rgb.r)*smoothstep(.18,.38,rgb.g)*(1.-smoothstep(.08,.24,rgb.b));
}

vec3 terrain(vec3 point, float reach, vec3 source, float t) {
    float r=length(point.xz);
    vec3 base=source;
    if(t>=10.1 && t<13.3 && r<39. && reach>2.) base=bend(point,r,t,source);
    float night=smoothstep(.76,1.56,t)*(1.-smoothstep(14.,22.,t));
    vec3 col=mix(base,base*vec3(.39,.425,.605)+vec3(.03,.017,.04),night);
    float awaken=smoothstep(1.88,6.,t)*(1.-smoothstep(12.,12.5,t));
    float blast=smoothstep(11.82,12.15,t)*(1.-smoothstep(12.22,15.1,t));
    vec3 diff=head(0).xyz-point-vec3(0,8,0);
    float shadow=1.-smoothstep(.5*head(0).w,1.25*head(0).w+head(0).y*.13,r);
    col*=1.-.36*shadow*awaken;
    vec3 hot=vec3(1.7,.63,.18);
    col+=hot*(base+.08)*awaken*(.10+2.07/(1.+.00044*dot(diff,diff)));
    col+=hot*(base+.095)*blast*1.03*exp(-.008*length(point))*mix(.27,1.,Fall.y);
    float edge=abs(r-BirthB.w);
    float mark=(exp(-edge*1.8)+.31*exp(-edge*.37))*smoothstep(.49,1.76,t)*(1.-smoothstep(10.5,11.8,t));
    col+=vec3(1.,.33,.055)*mark*(1.-smoothstep(16.,48.,abs(point.y)));
    if(t>=12.) {
        float wave=abs(r-145.*(t-12.));
        col+=vec3(.75,.37,.15)*exp(-wave*.08)*(1.-smoothstep(13.2,14.,t));
        // Glints and a small halo on incandescent lava texels, restricted
        // to the bowl. Only the inward-facing shot pays for the extra taps.
        if(r<BirthB.w+7. && point.y<24. && t>12.8) {
            vec2 px=1./vec2(textureSize(Sampler2,0));
            float halo=0.;
            for(int i=0;i<8;i++) {
                float a=float(i)*2.39996;
                vec2 offset=vec2(cos(a),sin(a))*(1.6+.97*float(i))*px;
                halo+=heat(texture(Sampler2,uv+offset).rgb);
            }
            float vein=heat(base);
            float ripple=1.+.125*sin(4.*t+.37*point.y+point.x*.18);
            float intensity=smoothstep(12.8,14.7,t)*ripple;
            col+=intensity*(vein*vec3(.91,.45,.069)+halo*vec3(.089,.022,.004));
        }
        // Warm bounce light reflected upward from the exposed lava seams.
        float pit=smoothstep(4.,79.,-point.y)*(1.-smoothstep(.45*BirthB.w,BirthB.w+3.,r));
        col*=mix(vec3(1),vec3(.66,.62,.79),pit*(1.-heat(base)));
        col+=vec3(.066,.018,.009)*pit;
        // Smoky depth between the floor and the far wall, without obscuring the bedrock.
        float ash=pit*smoothstep(39.,171.,reach)*(1.-smoothstep(20.,23.,t));
        col+=vec3(.18,.069,.032)*ash;
    }
    return col;
}

void main() {
    float t=Fall.x;
    vec2 lens=uv;
    float waveLight=0.;
    // Refract the real scene through the tangent of an expanding hemisphere,
    // including the ash volume. The camera itself is not displaced by this pass.
    if(t>12.09 && t<13.66 && Fall.y>0.) {
        vec3 axis=vec3(0.,5.,0.)-eye;
        vec3 sight=normalize((Unproject*vec4(uv*2.-1.,1.,1.)).xyz);
        float ahead=dot(axis,sight);
        vec3 offset=sight*ahead-axis;
        float radius=103.*(t-12.);
        float delta=length(offset)-radius;
        vec4 projected=Project*vec4(axis,1.);
        if(projected.w>0. && ahead>0. && abs(delta)<21.) {
            vec2 radial=uv-(.5+.5*projected.xy/projected.w);
            float strength=Fall.y*smoothstep(-4.,9.,offset.y)*smoothstep(12.09,12.28,t)
                           *(1.-smoothstep(13.1,13.66,t))*(1.-smoothstep(15.,21.,abs(delta)));
            lens-=radial*strength*.078*exp(-sq(delta*.14));
            waveLight=strength*(.78*exp(-abs(delta)*1.32)+.18*exp(-abs(delta)*.16));
        }
    }
    float z=texture(Sampler0,lens).r;
    vec4 q=Unproject*vec4(lens*2.-1.,z*2.-1.,1.);
    vec3 ray=normalize(q.xyz);
    float reach=z>.999999?1400.:length(q.xyz)/max(.00001,q.w);
    vec3 point=eye+ray*reach;
    float angular=max(length(dFdx(ray)),length(dFdy(ray)));
    vec3 source=texture(Sampler2,lens).rgb;
    vec3 c;
    if(z>.999999) {
        vec3 layer=texture(Sampler4,lens).rgb*4.;
        c=mix(source,layer,smoothstep(.65,1.45,t)*(1.-smoothstep(17.,23.5,t)));
    } else c=terrain(point,reach,source,t);
    c=valley(c,ray,point,z>.999999,t);
    if(z>.999999) c=summoning(c,ray,angular,t);

    if(t>3.90 && t<12.4) {
        for(int i=0;i<7;i++) c+=plume(ray,reach,i,t);
    }
    if(t>=10.5 && t<17.) {
        // Keep a low bank of ash inside the lip while the newly exposed
        // sections stream in. The crown and fragments remain in front.
        if(Fall.w>.5 && t>13.5 && ray.y<-.01 && eye.y>0.) {
            float dist=eye.y/(-ray.y);
            vec2 ground=eye.xz+ray.xz*dist;
            float r=length(ground)/BirthB.w;
            if(dist<reach && r<1.15) {
                float billow=cloud(vec3(ground*.034,t*.45));
                float curtain=smoothstep(13.5,14.38,t)*(1.-smoothstep(15.42,16.58,t+.46*(billow-.5)));
                float cover=1.-smoothstep(.70,1.14,r+.24*(billow-.5));
                vec3 ash=mix(vec3(.089,.046,.065),vec3(.49,.27,.18),billow*billow);
                ash+=vec3(.56,.099,.014)*(1.-smoothstep(.0,.68,r))*billow;
                c=mix(c,ash,cover*curtain);
            }
        }
        vec4 smoke=texture(Sampler5,lens);
        c=c*(1.-smoke.a)+smoke.rgb;
        c+=vec3(1.,.71,.43)*waveLight;
        for(int i=0;i<7;i++) {
            float dt=-tail(i).w;
            if(dt<0.||dt>2.1) continue;
            float scale=i==0?2.36:.37;
            vec3 origin=i==0?vec3(0):head(i).xyz-vec3(0,head(i).w,0);
            float range=length(point.xz-origin.xz);
            float radius=scale*(5.+76.*dt);
            float wave=abs(range-radius)/scale;
            float crossing=abs(radius-length(eye.xz-origin.xz));
            c+=vec3(1.28,.68,.18)*exp(-1.32*wave)*(1.-smoothstep(4.,25.,abs(point.y-origin.y)))*(1.-smoothstep(1.5,2.1,dt));
            c+=vec3(.23,.13,.06)*exp(-.085*crossing)*(1.-smoothstep(1.56,1.93,dt))*Fall.y;
        }
    }
    // A blast front travelling at 145 blocks/s reaches other players at
    // different times. The cut back to the casting ledge has a fixed cue.
    float arrival=mix(12.+length(eye.xz)/145.,13.61,Fall.w);
    float gust=smoothstep(-.17,0.,t-arrival)*(1.-smoothstep(0.,.60,t-arrival));
    if(gust>0. && t>=12. && t<17.) {
        float dust=cloud(ray*4.+t*3.);
        c=mix(c,vec3(.61,.33,.17)*(.58+dust),gust*(.16+.39*dust)*Fall.y);
    }
    float flash=smoothstep(12.,12.066,t)*(1.-smoothstep(12.11,12.36,t))*Fall.y;
    c=mix(c,vec3(1.2,1.07,.91),flash);
    c=min(c,vec3(.79))+.22*(1.-exp(-max(vec3(0.),c-.79)*4.5));
    float opacity=Fall.z*smoothstep(.60,.81,t)*(1.-smoothstep(22.5,23.95,t)*(1.-Fall.w));
    fragColor=vec4(mix(source,c,opacity),1.);
}
