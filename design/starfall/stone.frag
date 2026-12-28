#version 330 core
in vec3 stone;
in vec3 local;
in vec3 toEye;
uniform vec3 Gate;
uniform vec3 Center;
uniform vec4 Fall; // time, centre height, heat, range visibility
out vec4 fragColor;

vec3 hash(vec3 p) {
    p=fract(p*vec3(.1031,.1030,.0973));
    p+=dot(p,p.yxz+33.33);
    return fract((p.xxy+p.yzz)*p.zyx);
}
float strata(vec3 p) {
    vec3 a=floor(p), f=fract(p);
    f=f*f*(3.0-2.0*f);
    vec3 i=vec3(1,0,0);
    vec3 k=mix(mix(mix(hash(a),hash(a+i.xyz),f.x),mix(hash(a+i.zxy),hash(a+i.xxy),f.x),f.y),
               mix(mix(hash(a+i.yzx),hash(a+i.xyx),f.x),mix(hash(a+i.zxx),hash(a+1.),f.x),f.y),f.z);
    return k.x;
}
// Two nearest basalt plates. Their distance difference measures the hot exposed seam.
vec2 plates(vec3 p) {
    vec3 cell=floor(p), f=fract(p);
    float d=10., second=10.;
    for(int x=-1;x<=1;x++) for(int y=-1;y<=1;y++) for(int z=-1;z<=1;z++) {
        vec3 off=vec3(x,y,z);
        vec3 v=off+.11+.78*hash(cell+off)-f;
        float r=dot(v,v);
        second=min(second,max(r,d));
        d=min(d,r);
    }
    return vec2(sqrt(second)-sqrt(d),d);
}

void main() {
    float t=Fall.x, speed=Fall.z;
    vec3 axis=normalize(local);
    vec3 n=normalize(cross(dFdx(local),dFdy(local)));
    vec3 view=normalize(toEye);
    float f=strata(stone*.63);
    float chips=strata(stone*1.83);
    float sand=strata(stone*4.6);
    float grit=.54*f+.31*chips+.15*sand;
    float base=dot(Center+local-Gate,normalize(vec3(0,-.56,.83)))+(grit-.5)*2.3;
    float emerge=smoothstep(-.8,.7,base);
    if(emerge<.005) discard;
    vec3 p=stone*.146+vec3(.13,-.21,.24)*(grit-.5)+.09*(strata(stone*.28)-.5);
    vec2 large=plates(p);
    vec2 small=plates(p*2.35+11.6);
    float deep=strata(stone*.216+3.1);
    float r=large.x+.047*(grit-.5);
    float crack=min(r,small.x*.62+.035+.086*(deep-.4));
    float heat=smoothstep(.23,.84,deep+.31*(.5-grit)-.13*axis.y+.21*speed);
    float core=1.-smoothstep(.008,.024+.025*heat,r);
    float vein=1.-smoothstep(.014,.062,crack);
    float edge=exp(-11.*abs(crack));
    float pulse=.90+.10*sin(t*.13+f*7.+chips*3.);
    float incidence=clamp(dot(n,normalize(vec3(-.68,.35,-.7)))*.5+.5,0.,1.);
    float fresnel=pow(1.-abs(dot(axis,view)),2.2);
    vec3 rock=mix(vec3(.026,.015,.033),vec3(.235,.187,.198),smoothstep(.18,.87,grit)*incidence);
    rock*=.57+smoothstep(.34,.65,chips*.54+sand*.23+f*.23)*.76;
    rock+=vec3(.22,.086,.034)*(.3+speed)*max(0.,-n.y)*grit;
    vec3 glow=vec3(1.,.118,.006)*edge*(.08+heat*.88);
    glow+=vec3(1.,.28,.024)*vein*heat*(.31+grit);
    glow+=vec3(1.,.85,.29)*core*(.27+.91*heat)*pulse;
    float wind=clamp(.24-axis.y*.83,0.,1.);
    float gas=smoothstep(.32,.84,strata(local*.32+vec3(0,-t*.21,0)));
    rock+=vec3(.99,.185,.026)*fresnel*(.46+speed*1.8+gas);
    rock+=vec3(1.,.285,.042)*speed*(.13+gas*.23)*wind;
    rock+=vec3(1.,.64,.22)*pow(fresnel,3.)*(.35+gas+speed);
    vec3 color=rock+glow;
    color=mix(vec3(1.,.39,.092),color,.45+.55*emerge);
    fragColor=vec4(color,1.);
}
