#version 150
uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform mat4 Unproject;
uniform vec3 eye;
in vec2 uv;
out vec4 fragColor;
uniform mat4 HeadsA, HeadsB;
uniform mat4 TailsA, TailsB;
vec4 head(int i) { return i<4?HeadsA[i]:HeadsB[i-4]; }
vec4 tail(int i) { return i<4?TailsA[i]:TailsB[i-4]; }

float field(vec3 p) {
    vec3 grid=floor(p), f=fract(p);
    f=f*f*(3.-2.*f);
    vec2 texel=grid.xy+vec2(37,17)*grid.z+f.xy;
    vec2 n=textureLod(Sampler1,fract((texel+.5)/256.),0.).rg;
    return mix(n.x,n.y,f.z);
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
    vec3 heat=mix(vec3(.30,.026,.017),vec3(1.,.136,.009),smoothstep(.12,.45,k));
    heat=mix(heat,vec3(1.41,.58,.042),smoothstep(.42,.69,k));
    return mix(heat,vec3(1.56,1.26,.72),smoothstep(.65,.98,k));
}


vec4 eruption(vec3 camera, vec3 ray,float limit,float t) {
    float g=1.-exp(-t*.17);
    float lift=11.+56.*(1.-exp(-t*.022))+.11*t;
    float drift=.0026*t*t;
    float spread=16.+11.*g+.142*t;
    float thickness=10.+4.*g+.042*t;
    float wave=6.+47.*(1.-exp(-t*.047));
    float extent=max(wave+14.,1.37*spread+drift);
    float top=lift+1.58*thickness;
    // Intersect the finite volume first, and stop marching at the terrain depth.
    vec3 a=(vec3(-extent,-9.,-extent)-camera)/ray;
    vec3 b=(vec3(extent,top,extent)-camera)/ray;
    vec3 lo=min(a,b), hi=max(a,b);
    float nearD=max(.25,max(lo.x,max(lo.y,lo.z)));
    float farD=min(limit,min(hi.x,min(hi.y,hi.z)));
    if(farD<=nearD) { return vec4(0); }

    float stepD=(farD-nearD)/40.;
    float jitter=fract(52.982*fract(dot(gl_FragCoord.xy,vec2(.06711056,.00583715))));
    float travel=nearD+jitter*stepD;
    vec4 sum=vec4(0);
    float cover=1.-smoothstep(46.,93.,t);
    float chill=1.-smoothstep(16.,72.,t);
    float pulse=1.-smoothstep(2.,22.,t);
    float skirtLife=smoothstep(1.,13.,t)*(1.-smoothstep(44.,89.,t));
    float neck=1.45*smoothstep(32.,75.,t);
    for(int i=0;i<40;i++,travel+=stepD) {
        vec3 p=camera+ray*travel;
        float up=clamp(p.y/lift,0.,1.);
        p.x-=up*up*drift;
        float r=length(p.xz);
        float h=p.y-lift;
        // A rolling lip folds over a domed central cap. The hot neck
        // pinches off as the crown rises, opening a view into the bowl.
        float lip=1.-length(vec2((r-.55*spread)/(.435*spread),h/thickness));
        float dome=1.-length(vec2(r/(.65*spread), (h-.23*thickness)/thickness));
        float cap=max(lip,dome);
        float stem=1.-r/(6.+17.*(1.-up)*(1.-up)+10.*up*up);
        stem-=max(0.,h)*.15+neck*(1.-up);
        float skirt=1.-length(vec2((r-wave)/10.,(p.y-2.-.066*t)/7.));
        float form=max(max(cap,stem),skirt);
        if(form<-.37) continue;
        float dust=step(max(cap,stem),skirt);
        // Advect the texture with the rising plume and curl the outer layer
        // back underneath it. The pressure front rolls independently.
        vec3 q=p*.256;
        q.y-=mix(.256*lift+1.03*sin(.19*r-.066*t),.08*t,dust);
        q.xz+=p.xz/max(1.,r)*mix(.84*sin(.18*h+.067*t),-.125*wave,dust);
        float swirl=field(q*.52+71.);
        vec3 cell=q+vec3(1.33,1.06,-1.17)*swirl;
        float detail=cloud(cell);
        float knots=field(2.8*cell+vec3(detail,t*.051,swirl));
        float density=smoothstep(-.07,.52,form+(detail-.51)*1.53+.48*(swirl-.5)+.24*(knots-.5));
        density*=smoothstep(-9.,-.5,p.y)*mix(cover,skirtLife,dust);
        if(density<.002) continue;

        // A single displaced noise sample picks out the side-lit lobes.
        // Thin fissures expose the hotter gas behind the dense ash shell.
        float light=field(cell+vec3(-.37,.33,.21));
        float lit=clamp(.38+1.62*(detail-light)+.31*smoothstep(-9.,14.,h),0.,1.);
        float belly=1.-smoothstep(-.78,.66,h/thickness);
        float coal=.07+.14*pulse+.32*belly+.40*form+.22*(1.-up);
        float vein=1.-smoothstep(.035,.21,abs(detail-.47+.38*(swirl-.5)));
        float k=(coal+.46*vein-.63*swirl-.56*dust+.37*(knots-.47))*chill;
        vec3 ash=mix(vec3(.037,.021,.033),vec3(.52,.45,.42),lit*lit);
        ash+=vec3(.39,.091,.013)*chill*(belly*.38+.57*dust)*lit;
        vec3 color=mix(ash,fire(k),smoothstep(.12,.36,k));
        float alpha=1.-exp(-stepD*density*(.51-.38*dust));
        // Nearby dust should sweep past the lens without erasing the entire scene.
        alpha*=smoothstep(.0,11.,travel);
        sum+=(1.-sum.a)*vec4(color*alpha,alpha);
        if(sum.a>.988) break;
    }

    return sum;
}


void main() {
    float depth=texture(Sampler0,uv).r;
    vec4 v=Unproject*vec4(2.*uv-1.,2.*depth-1.,1);
    vec3 ray=normalize(v.xyz);
    float limit=depth>.999999 ? 1400. : length(v.xyz)/max(v.w,.00001);
    vec4 smoke=vec4(0);
    for (int i=0;i<7;i++) {
        float dt=-tail(i).w;
        float age=dt*(i==0?21.:39.);
        if(dt<0.||age>=101.) continue;
        float scale=i==0?2.36:.37;
        vec3 origin=i==0?vec3(0):head(i).xyz-vec3(0,head(i).w,0);
        vec4 ash=eruption((eye-origin)/scale,ray,limit/scale,age);
        ash*=1.-smoothstep(79.,101.,age);
        smoke=smoke*(1.-ash.a)+ash;
    }
    fragColor=smoke;
}
