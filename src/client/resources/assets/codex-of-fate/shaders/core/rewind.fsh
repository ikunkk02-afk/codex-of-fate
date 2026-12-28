#version 150
uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform mat4 Unproject;
uniform vec3 Eye;
uniform vec4 Clock;  // server ticks, shot, intensity, flash intensity
uniform vec4 Ground; // local rift centre, available terrain radius
in vec2 uv;
out vec4 fragColor;

const float TAU=6.2831853;
const vec3 jade=vec3(.09,1.,.82);
const vec3 ice=vec3(.36,.84,1.);
const vec3 honey=vec3(1.,.56,.116);
const vec3 ivory=vec3(1.,.9,.56);
float sat(float x){return clamp(x,0.,1.);}
float bell(float x,float w){return exp2(-x*x/(w*w));}
float hash(vec2 p){
    vec3 q=fract(p.xyx*vec3(.1031,.11369,.13787));
    q+=dot(q,q.yzx+19.19);
    return fract((q.x+q.y)*q.z);
}
float noise(vec2 p){
    vec2 i=floor(p),f=fract(p);
    f=f*f*(3.-2.*f);
    return mix(mix(hash(i),hash(i+vec2(1,0)),f.x),mix(hash(i+vec2(0,1)),hash(i+1.),f.x),f.y);
}
mat2 rot(float a){float c=cos(a),s=sin(a);return mat2(c,s,-s,c);}
float mist(vec2 p){
    mat2 m=mat2(1.59,1.16,-1.16,1.59);
    return .53*noise(p)+.27*noise(m*p+11.)+.135*noise(m*m*p+39.)+.066*noise(m*m*m*p-7.);
}
float stroke(float d,float s,float pixel){
    return (1.-smoothstep(max(0.,s-.55*pixel),s+.85*pixel,abs(d)))*min(1.,1.9*s/pixel);
}
vec2 sector(float a,float r,float spokes){
    float t=(fract(a*spokes/TAU+.5)-.5)*TAU/spokes;
    return vec2(sin(t),cos(t))*r;
}
float lozenge(vec2 p,vec2 radii){
    return (dot(abs(p),1./radii)-1.)*min(radii.x,radii.y);
}
float segment(vec2 p,vec2 a,vec2 b){
    vec2 v=b-a;
    return length(p-a-v*sat(dot(p-a,v)/dot(v,v)));
}

// Roman hour marks engraved in the stationary chapter ring.
float glyph(vec2 p,int symbol){
    float x=abs(p.x), y=abs(p.y);
    float stem=symbol==0 ? x : symbol==1 ? abs(x-.33*(p.y+.5)) : abs(x-.61*y);
    return min(max(stem,y-.5), max(abs(y-.49),x-(symbol==0 ? .18 : .36)));
}
float number(vec2 p,int n){
    // I=0, V=1, X=2. Keep a narrow gap for the I next to a wider V or X.
    int first=n>=9 ? 2 : n>=4 ? 1 : 0;
    if(n==4||n==9) return min(glyph(p+vec2(.394,0),0),glyph(p-vec2(.225,0),first));
    int count=n>=10 ? n-10 : n>=5 ? n-5 : n-1;
    float gap=first==0 ? .48 : .65;
    p.x+=float(count)*.25;
    float v=glyph(p,first);
    if(count>=1)v=min(v,glyph(p-vec2(gap,0),0));
    if(count>=2)v=min(v,glyph(p-vec2(gap+.48,0),0));
    if(count>=3)v=min(v,glyph(p-vec2(gap+.96,0),0));
    return v;
}
vec3 hand(vec2 p,float a,float lengthScale,float px,vec3 ink){
    // Positive time must move the tip from XII towards XI when seen from above.
    p=rot(a)*p/lengthScale;
    px/=lengthScale;
    float shaft=max(abs(p.x),max(-.21-p.y,p.y-.61));
    float tip=lozenge(p-vec2(0,.595),vec2(.036,.154));
    float weight=lozenge(p+vec2(0,.197),vec2(.047,.081));
    float line=min(shaft,min(abs(tip),abs(weight)));
    float vein=stroke(line,.005,px)+.47*stroke(shaft,.011,px);
    float glow=exp(-48.*abs(line));
    return ink*(vein+.4*glow)+ivory*.73*(stroke(line,.0025,px)+bell(length(p-vec2(0,.59)),.024));
}
vec3 dial(vec2 p,float angle,float px,float detail){
    float r=length(p);
    if(r>1.24)return vec3(0);
    float a=atan(p.x,-p.y);
    float b=a+angle*.108;
    vec2 h=sector(a,r,12.);
    vec2 tooth=sector(b,r,120.);
    vec2 star=sector(b,r,12.);
    float edge=min(abs(r-.951),abs(r-.765));
    float rings=stroke(edge,.0031,px)+.61*stroke(min(abs(r-.976),abs(r-.742)),.0018,px);
    float band=stroke(r-.995,.0026,px)+.65*stroke(r-.686,.0018,px);
    float ticks=stroke(tooth.x,.0024,px)*smoothstep(.95,.961,r)*(1.-smoothstep(.983,.991,r));
    float pin=lozenge(star-vec2(0,.995),vec2(.037,.134));
    float pin2=lozenge(star-vec2(0,1.029),vec2(.013,.066));
    float sparks=stroke(pin,.0036,px)+.6*stroke(pin2,.005,px)+bell(length(star-vec2(0,.997)),.036);
    float seam=segment(star,vec2(0,1.092),vec2(.185,.972));
    seam=min(seam,segment(star,vec2(0,1.092),vec2(-.185,.972)));
    float radial=bell(edge,.021)+.3*bell(r-.86,.112);
    vec3 ink=honey*(1.05*rings+.29*radial+.81*sparks)+ivory*(.44*rings+.34*sparks);
    ink+=jade*(.82*band+.78*ticks+.20*bell(r-1.,.044)+.57*stroke(seam,.0022,px));
    if(r>.77&&r<.95){
        int n=int(mod(floor(a*12./TAU+.5)+11.,12.))+1;
        float num=number((h-vec2(0,.853))/.106,n)*.106;
        float gem=lozenge(sector(a+TAU/24.,r,12.)-vec2(0,.849),vec2(.012,.041));
        ink+=ivory*(stroke(num,.0041,px)+.43*bell(num,.012)) + jade*stroke(gem,.004,px);
    }
    vec2 spokes=sector(a-angle*.173,r,8.);
    float rib=abs(length(spokes-vec2(0,.319))-.366);
    float compass=abs(lozenge(spokes-vec2(0,.419),vec2(.069,.293)));
    float fine=stroke(min(rib,compass),.0018,px)*.52;
    fine+=.59*stroke(min(abs(r-.246),abs(r-.152)),.002,px);
    fine+=.59*stroke(sector(a-angle*.21,r,64.).x,.003,px)*bell(r-.677,.017);
    ink+=ice*(fine+.21*exp(-76.*rib))*.92;
    float boss=min(abs(r-.079),abs(r-.104));
    ink+=honey*(stroke(boss,.005,px)+.82*bell(r,.18))+ivory*1.26*bell(r,.054);
    if(detail>.1) {
        // After 6.5 turns, both tips meet over XII (the negative Z axis).
        ink+=hand(p,angle,1.,px,honey)+hand(p,angle*.28+.68*TAU,.68,px,jade);
        float sweep=fract((a+angle)/TAU+.5);
        ink+=honey*.27*exp(-32.*sweep)*(1.-smoothstep(.46,.74,r));
    }
    return ink;
}

// Unwind the atmosphere around the axis, fading out before the normal view returns.
vec3 vault(vec3 ray,float time){
    vec2 q=ray.xz/(.34+abs(ray.y));
    q=rot(time*.079)*q;
    float clouds=mist(3.*q+vec2(time*.09,1.));
    float curl=mist(rot(1.74*clouds)*q*5.+time*.26);
    float curtain=pow(max(0.,.53+.46*sin(17.*length(q)+clouds*7.-time*1.6)),3.)*curl;
    vec3 sky=mix(vec3(.009,.019,.067),vec3(.092,.152,.253),clouds);
    sky+=vec3(.019,.32,.25)*(curtain+.48*curl*curl);
    vec2 cell=q*83.;
    float star=smoothstep(.965,1.,hash(floor(cell)))*bell(length(fract(cell)-.5),.175);
    return sky+star*ivory+.062*ice*(1.-abs(ray.y));
}
void main(){
    float t=Clock.x;
    bool farView=Clock.y>1.5;
    bool wound=Clock.y<.5;
    float end=1.-smoothstep(272.,310.,t);
    float force=Clock.z*smoothstep(0.,9.,t)*(wound?1.-smoothstep(66.,86.,t):1.);
    float sec=t*.05;
    float pulse=farView ? bell(t-52.,5.)+.36*smoothstep(274.,276.,t)*bell(t-276.,5.) : wound ? .49*bell(t-47.,4.) : bell(t-52.,6.);
    vec2 offset=uv-.5;
    vec2 lens=uv+.022*Clock.w*pulse*offset*(1.-length(offset));
    vec3 src=texture(Sampler1,lens).rgb;
    float z=texture(Sampler0,lens).r;
    vec4 un=Unproject*vec4(lens*2.-1.,2.*z-1.,1.);
    vec3 ray=normalize(un.xyz);
    float dist=z>.999999 ? 1600. : length(un.xyz)/max(.00001,un.w);
    vec3 world=Eye+ray*dist;
    float angular=max(length(dFdx(ray)),length(dFdy(ray)));
    float stretch=farView ? sat((t-120.)/154.) : sat(t/56.);
    float spread=(sqrt(.3136+1.76*(1.-stretch))-.56)/.88;
    float radius=farView ? (113.*(.7+.30*spread))*(1.-.82*smoothstep(219.,276.,t)) : 1.6+3.05*smoothstep(0.,38.,t);
    float altitude=farView ? 12.+9.*smoothstep(62.,113.,t) : .105;
    float gear=min(1.,t/274.);
    float beat=gear*34.;
    float click=smoothstep(.52,1.,fract(beat))-fract(beat);
    float angle=.78+(6.5*TAU-.78)*(.48*gear+.52*gear*gear)+.23*click;
    vec3 shade=src;
    float grade=farView ? .85*end : wound ? .29 : .56;
    float lum=dot(src,vec3(.29,.58,.13));
    // Pull warm colours back into the stone. The final pulse restores daylight.
    shade=mix(src,src*vec3(.52,.82,1.05)+vec3(.012,.027,.057)+vec3(-.035,.058,.042)*lum,grade);
    float r=length(world.xz);
    vec3 light=vec3(0);
    if(farView) {
        // Cover the finite streamed view even after the sun returns. Base its
        // edge on the ray at ground level as well as the surface below the water.
        float horizon=length(Eye.xz+ray.xz*clamp(-Eye.y/min(-.001,ray.y),0.,dist+45.));
        float circle=max(r,horizon);
        float curtain=smoothstep(.69*Ground.w,.95*Ground.w,circle);
        float reveal=smoothstep(51.,82.,t);
        curtain=max(curtain,smoothstep(.76*mix(61.,181.,reveal),mix(61.,181.,reveal),r));
        if(curtain>0.) shade=mix(shade,vault(ray,sec)+vec3(.082,.143,.137)*(1.-end),curtain);
        float front=116.*spread;
        float wave=bell(r-front,13.)+.42*bell(r-front,32.);
        float rings=smoothstep(84.,125.,t)*(1.-smoothstep(263.,281.,t));
        float height=smoothstep(-125.,-18.,world.y);
        light+=(jade*.15+honey*.154)*wave*rings*(1.-curtain)*(.38+.62*height);
        // Spiral lines traced directly over the excavated walls and the arriving ground.
        vec2 q=world.xz;
        float a=atan(q.y,q.x);
        float lines=sin(.19*r+.115*world.y+6.*a+sec*3.8);
        float embers=bell(1.-lines,.042)*bell(r-front,24.);
        light+=jade*(embers*.37+.07*wave)*rings*(1.-curtain);
        // The final wave expands across the actual restored terrain.
        float seal=max(0.,t-273.)*4.75;
        float last=smoothstep(274.,278.,t)*(1.-smoothstep(299.,318.,t))*(1.-curtain);
        light+=(honey*bell(r-seal,16.)*.45+ivory*bell(r-seal,2.)*.48+jade*.17*bell(r-seal+7.,29.))*last;
        // Light shafts seen from the walls and from below the mouth.
        float k=clamp(-dot(Eye.xz,ray.xz)/max(.0001,dot(ray.xz,ray.xz)),0.,dist);
        vec3 axis=Eye+k*ray;
        float axisD=length(axis.xz);
        float lift=smoothstep(57.,94.,t)*(1.-smoothstep(266.,285.,t));
        float breath=.5+.5*sin(axis.y*.12+sec*4.);
        float beam=bell(axisD,16.)*.135+bell(axisD,3.)*.26+bell(axisD,.47)*.61;
        light+=(ice*.7+jade*.3)*beam*lift*(.85+.15*breath)*smoothstep(0.,28.,k);
        float haze=(1.-curtain)*bell(r,105.)*smoothstep(32.,178.,dist)*end;
        light+=vec3(.018,.089,.139)*haze;
        light+=vec3(.005,.079,.072)*bell(world.y+32.,58.)*end;
    } else {
        if(!wound){
            float veil=smoothstep(36.,118.,dist)*smoothstep(0.,18.,t);
            shade=mix(shade,vault(ray,sec),veil);
        }
        float rr=length(world.xz);
        light+=jade*.24*bell(rr-radius,.74);
        if(wound) {
            float rr2=length(world-Ground.xyz);
            light+=(honey*.3+jade*.25)*bell(rr2-max(0.,t-42.)*.45,1.7);
        }
    }
    float hit=(altitude-Eye.y)/(ray.y+(ray.y>=0.?.000001:-.000001));
    if(hit>0. && hit<dist+radius*.08 && radius>.05){
        vec2 p=(Eye.xz+hit*ray.xz)/radius;
        float mask=smoothstep(-.08,.0,(dist-hit)/radius)*smoothstep(.015,.12,abs(ray.y));
        float px=clamp(angular*hit/radius,.00045,.041);
        float vis=farView ? smoothstep(53.,71.,t)*(1.-smoothstep(274.,283.,t)) : smoothstep(0.,19.,t);
        if(farView) vis*=1.-.53*smoothstep(101.,124.,t)*(1.-smoothstep(208.,229.,t));
        shade*=1.-.28*mask*vis*bell(length(p)-.86,.095);
        light+=dial(p,angle,px,1.)*mask*vis;
    }
    // Halo and a restrained lens echo at the instant the hands snap back.
    vec3 result=shade+light/(1.+.39*light);
    float rim=dot(offset,offset);
    result*=1.-.73*rim*(.46+grade*.52);
    result+=Clock.w*pulse*(ivory*.64+jade*.53)*(.34+.93*exp(-6.*rim));
    if(!wound) result=mix(result,vec3(.034,.124,.159)+.061*jade,bell(t-52.,3.6)*.88);
    fragColor=vec4(mix(src,result,force),1.);
}
