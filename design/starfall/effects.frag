#version 330 core
in vec2 uv;
uniform sampler2D scene, depthMap, Sampler1;
uniform vec4 heads[7],tails[7]; // nucleus and trajectory over the preceding half second
uniform float birth[7],time;
uniform vec3 eye;
uniform mat4 invVP;
out vec4 color;

float field(vec3 p) {
    vec3 grid=floor(p), f=fract(p);
    f=f*f*(3.-2.*f);
    vec2 texel=grid.xy+vec2(37,17)*grid.z+f.xy;
    vec2 n=textureLod(Sampler1,(texel+.5)/256.,0.).rg;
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
    vec3 heat=mix(vec3(.28,.036,.026),vec3(1.,.205,.019),smoothstep(.09,.47,k));
    heat=mix(heat,vec3(1.29,.59,.062),smoothstep(.4,.75,k));
    return mix(heat,vec3(1.49,1.21,.66),smoothstep(.65,1.02,k));
}


vec4 eruption(vec3 camera, vec3 ray,float limit,float t) {
    float g=1.-exp(-t*.17);
    float lift=11.+83.*(1.-exp(-t*.016))+.106*t;
    float drift=.0042*t*t;
    float top=lift+26.+t*.074;
    // Intersect the finite volume first, and stop marching at the terrain depth.
    vec3 a=(vec3(-54.,-3.,-54.)-camera)/ray;
    vec3 b=(vec3(54.+drift,top,54.)-camera)/ray;
    vec3 lo=min(a,b), hi=max(a,b);
    float nearD=max(.25,max(lo.x,max(lo.y,lo.z)));
    float farD=min(limit,min(hi.x,min(hi.y,hi.z)));
    if(farD<=nearD) { return vec4(0); }

    float stepD=(farD-nearD)/45.;
    float jitter=fract(52.982*fract(dot(gl_FragCoord.xy,vec2(.06711056,.00583715))));
    float travel=nearD+jitter*stepD;
    vec4 sum=vec4(0);
    float cover=1.-smoothstep(50.,101.,t);
    float chill=1.-smoothstep(9.,51.,t);
    float spread=16.+17.*g+.065*t;
    float wave=8.+34.*(1.-exp(-t*.058));
    for(int i=0;i<45;i++,travel+=stepD) {
        vec3 p=camera+ray*travel;
        float up=clamp(p.y/lift,0.,1.);
        p.x-=up*up*drift;
        float r=length(p.xz);
        float h=p.y-lift;
        // A buoyant torus rolling outward at the top, a narrower turbulent
        // stem and a fast, low dust front that cools well before the crown.
        float cap=1.-length(vec2((r-.36*spread)/(.66*spread),h/(16.+6.*g+t*.041)));
        float stem=1.-r/(10.+13.*(1.-up)*(1.-up)+6.*up*up);
        stem-=max(0.,h)*.12+smoothstep(22.,81.,t)*(1.-up)*1.7;
        float skirt=1.-length(vec2((r-wave)/9.,(p.y-2.-.07*t)/7.))-smoothstep(22.,64.,t);
        float form=max(max(cap,stem),skirt);
        if(form<-.41) continue;
        vec3 q=vec3(p.x,p.y-t*.58,p.z)*.10;
        q.y-=.75*sin(.16*r-.067*t);
        q.xz*=1.+.17*sin(h*.16+t*.042);
        float swirl=field(q*.69+71.);
        float detail=cloud(q+1.61*swirl);
        float density=smoothstep(-.08,.58,form+(detail-.52)*1.45)*cover;
        if(density<.002) continue;
        float dust=step(max(cap,stem),skirt);
        float burn=(.34+.53*form+1.14*(detail-.45)+.30*swirl-.23*up)*chill;
        burn-=dust*.42;
        float k=clamp(burn,0.,1.);
        vec3 ash=mix(vec3(.059,.042,.061),vec3(.43,.376,.386),.29+.24*swirl+.31*detail+.16*up);
        ash*=.5+.6*(1.-density)+.54*smoothstep(-6.,20.,h);
        ash+=vec3(.35,.123,.029)*chill*detail;
        vec3 color=mix(ash,fire(k),smoothstep(.08,.42,k));
        float alpha=1.-exp(-stepD*density*(.41-.23*dust));
        // Nearby dust should sweep past the lens without erasing the entire scene.
        alpha*=smoothstep(.0,8.,travel);
        sum+=(1.-sum.a)*vec4(color*alpha,alpha);
        if(sum.a>.988) break;
    }

    return sum;
}

vec3 plume(vec3 ray,float cutoff,int i) {
    float r=heads[i].w;
    float age=birth[i];
    float arrival=tails[i].w;
    if(age<=.05||arrival<=0.)return vec3(0);
    vec3 head=heads[i].xyz-eye;
    float d=dot(head,ray);
    if(d<0.)return vec3(0);
    float speed=1.-smoothstep(0.,3.48,arrival);
    vec3 delta=tails[i].xyz;
    vec3 path=(delta+vec3(0,1,-1))*2.95;
    vec3 edge=ray*d-head;
    float h=length(edge)/r;
    float trans=smoothstep(.12,.74,age);
    float rim=abs(h-1.05);
    float vis=smoothstep(-.88,.15,(cutoff-d)/r);
    float halo=exp(-3.6*max(0.,h-1.))*vis;
    vec3 light=vec3(.98,.22,.02)*(.34+.44*speed)*halo;
    light+=vec3(1.2,.43,.05)*exp(-21.*rim)*vis;
    if(i==0)light+=vec3(.95,.75,.39)*exp(-100.*abs(h-1.17))*vis*speed;
    if(age<1.3||speed<.005)return light*trans;
    vec3 travel=path-ray*dot(path,ray);
    float k=clamp(dot(edge,travel)/max(.001,dot(travel,travel)),0.,1.);
    float axis=length(edge-travel*k)/r;
    if(axis>1.73||k>.985||d+dot(path,ray)*k>cutoff+.08*r)return light*trans;
    vec3 rel=(edge-travel*k)/r;
    float noise=cloud(2.8*rel+vec3(0,k*7.-time*5.,k*8.-time*5.));
    float eddy=axis+.93*k+.93*(noise-.55);
    float plasma=(1.-smoothstep(.16,1.32,eddy))*(1.-smoothstep(.53,.99,k));
    float visible=smoothstep(-.07,.34,(cutoff-d-dot(path,ray)*k)/r);
    light+=fire(plasma)*plasma*(1.21+.62*noise)*visible*speed;
    return light*trans;
}

void main(){
    float z=texture(depthMap,uv).r;
    vec4 q=invVP*vec4(uv*2.-1.,z*2.-1.,1.);
    vec3 point=q.xyz/q.w;
    vec3 ray=normalize(point-eye);
    float reach=z>.999999?1800.:length(point-eye);
    vec3 c=texture(scene,uv).rgb;
    for(int i=0;i<7;i++) {
        if(tails[i].w>0.) c+=plume(ray,reach,i);
        else {
            float dt=-tails[i].w;
            float scale=i==0?2.04:.37;
            float t=dt*(i==0?21.:39.);
            if(t>=101.)continue;
            vec3 origin=i==0?vec3(0):heads[i].xyz-vec3(0,heads[i].w,0);
            vec3 p=(eye-origin)/scale;
            vec4 ash=eruption(p,ray,reach/scale,t);
            c=mix(c,c*(1.-ash.a)+ash.rgb,1.-smoothstep(79.,101.,t));
            float range=length(point.xz-origin.xz);
            float radius=scale*(5.+76.*dt);
            float wave=abs(range-radius)/scale;
            float crossing=abs(radius-length(p.xz)*scale);
            c+=vec3(1.28,.68,.18)*exp(-1.32*wave)*(1.-smoothstep(4.,25.,abs(point.y)))*(1.-smoothstep(1.5,2.1,dt));
            c+=vec3(.5,.27,.12)*exp(-.085*crossing)*(1.-smoothstep(1.56,1.93,dt));
        }
    }
    float gust=smoothstep(13.36,13.61,time)*(1.-smoothstep(13.61,14.57,time));
    if(gust>0.) {
        float dust=cloud(ray*4.+time*3.);
        c=mix(c,vec3(.52,.30,.17)*(.68+dust),gust*(.69+.27*dust));
    }
    color=vec4(c,1.);
}
