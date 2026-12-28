#version 330 core
in vec3 pos;
in vec3 unit;
flat in vec3 tint;
flat in vec3 n;
uniform vec3 eye;
uniform vec3 star;
uniform float time;
out vec4 color;
float hash(vec3 p){
    p=fract(p*vec3(.1031,.1030,.0973));
    p+=dot(p,p.yzx+33.33);
    return fract((p.x+p.y)*p.z);
}
void main() {
    float t=time;
    float d=distance(eye,pos);
    float night=smoothstep(.76,1.56,t)*(1.-.39*smoothstep(14.,21.,t));
    float grain=mix(.5,.65*hash(floor(pos*4.+n*.03))+.35*hash(floor(pos*9.+n*.03)),1.-smoothstep(80.,280.,d));
    float sun=max(0.,dot(n,normalize(vec3(-.71,.68,-.48))));
    vec3 base=tint*(.84+.32*grain);
    vec3 lambert=vec3(.63,.65,.74)*(.80+.2*n.y)+vec3(1.,.72,.37)*sun*.77;
    vec3 cool=vec3(.39,.425,.605)*(.91+.17*n.y)+sun*vec3(.14,.13,.13);
    vec3 rock=base*mix(lambert,cool,night);
    float floorLight=1.-smoothstep(5.,138.,-pos.y);
    rock*=.6+.40*floorLight;
    rock+=vec3(.043,.026,.043)*(1.-floorLight);
    vec3 hot=vec3(1.7,.63,.18);
    float awaken=smoothstep(1.88,6.,t);
    float blast=smoothstep(11.82,12.15,t)*(1.-smoothstep(12.22,15.1,t));
    float pre=1.-smoothstep(12.,12.5,t);
    vec3 source=star+vec3(0.,-8.,0.);
    vec3 diff=source-pos;
    float light=.35+.65*max(0.,dot(n,normalize(diff)));
    float warm=awaken*pre*(.12+2.6/(1.+.00044*dot(diff,diff)))*light;
    rock+=hot*(base+.08)*warm;
    rock+=hot*(base+.19)*blast*2.7*exp(-.004*length(pos));
    if (t>12.) {
        float r=length(pos.xz);
        float wave=abs(r-145.*(t-12.));
        rock+=vec3(.75,.37,.15)*exp(-wave*.08)*(1.-smoothstep(13.2,14.,t));
        rock+=vec3(.33,.084,.014)*(.44+.22*grain)*exp(-abs(pos.y+124.)*.07);
    }
    bool lava=tint.r>.946&&tint.b<.39&&tint.g>.16;
    if(lava) rock=tint*(1.19+.25*grain+.08*sin(t*4.+.6*pos.y));
    float ground=smoothstep(-24.,27.,pos.y);
    float fog=(1.-exp(-.0026*max(0.,d-31.)))*(.56+.44*ground);
    vec3 haze=mix(vec3(.87,.67,.51),vec3(.25,.235,.322),night);
    haze+=vec3(.274,.08,.025)*awaken*(1.-smoothstep(12.,17.,t))+.45*blast;
    rock=mix(rock,haze,min(.92,fog));
    color=vec4(rock,1.);
}
