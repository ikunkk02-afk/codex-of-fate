#version 150
in vec3 stone;
in vec3 crust;
in vec3 local;
in vec3 toEye;
uniform float Scale;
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
float plates(vec3 p) {
    vec3 cell=floor(p), f=fract(p);
    float d=10., second=10.;
    for(int x=-1;x<=1;x++) for(int y=-1;y<=1;y++) for(int z=-1;z<=1;z++) {
        vec3 off=vec3(x,y,z);
        vec3 v=off+.11+.78*hash(cell+off)-f;
        float r=dot(v,v);
        second=min(second,max(r,d));
        d=min(d,r);
    }
    return sqrt(second)-sqrt(d);
}

void main() {
    float t=Fall.x, speed=Fall.z;
    vec3 axis=normalize(local);
    vec3 view=normalize(toEye);
    float f=strata(stone*.63);
    float chips=strata(stone*1.83);
    float sand=strata(stone*4.6);
    float grit=.54*f+.31*chips+.15*sand;
    float base=dot(Center+local-Gate,normalize(vec3(0,-.56,.83)))+(grit-.5)*2.3;
    float emerge=smoothstep(-.8,.7,base);
    vec3 p=crust+vec3(.105,-.129,.19)*(grit-.5);
    float large=plates(p);
    float small=plates(p*2.71+11.6);
    float deep=strata(stone*.216+3.1);
    float r=max(0.,large+.052*(grit-.5));
    float aa=min(.08,.38*length(fwidth(crust)));
    // Smaller fractures break up the sides of the plates. Use their relief
    // for shading without displacing the coarse mesh a second time.
    float bevel=smoothstep(.0,.19,r);
    float relief=.39*bevel+.21*smoothstep(.0,.17,small)+.38*grit;
    vec3 face=local+axis*Scale*relief;
    vec3 n=normalize(cross(dFdx(face),dFdy(face)));
    if(emerge<.005) discard;
    vec3 flight=normalize(mix(vec3(0,-.56,.83),vec3(0,-.82,.57),speed));
    float wind=max(0.,dot(axis,flight));
    float heat=smoothstep(.20,.88,deep+.37*(.5-grit)+.17*wind+.09*speed);
    float width=.013+.045*heat*heat;
    float core=(1.-smoothstep(width*.45-aa,width+aa,r))*width/(width+.33*aa);
    float vein=(1.-smoothstep(.005-aa,.046+aa,small))*smoothstep(.29,.76,heat+.39*(.5-chips));
    float edge=exp(-12.*r);
    float pool=1.-smoothstep(.013,.089+.055*heat,r);
    float incidence=max(0.,dot(n,normalize(vec3(-.65,.61,-.48))));
    vec3 rock=mix(vec3(.021,.013,.025),vec3(.19,.17,.20),smoothstep(.17,.89,grit)*(.32+.94*incidence));
    rock*=.52+.62*bevel+.33*smoothstep(.34,.65,chips*.54+sand*.23+f*.23);
    float reflection=max(0.,dot(n,flight));
    rock+=vec3(.39,.086,.021)*(.29+speed)*reflection*reflection*grit;
    vec3 glow=vec3(1.,.082,.008)*(edge+.25*exp(-10.*small))*(.15+.68*heat);
    glow+=vec3(1.,.23,.012)*(pool*(.22+.61*heat)+vein*(.32+grit));
    glow+=vec3(1.,.88,.39)*core*(.55+.83*heat)+vec3(.7,.4,.13)*vein*heat*heat;
    // The plasma washes back across the spinning crust in the flight frame.
    // Keep the shock brightest under the nose, with a thin rim on the lee side.
    float fresnel=pow(max(0.,1.-abs(dot(axis,view))),2.1);
    vec3 stream=local-flight*(.77*dot(local,flight)-t*(.054+.21*speed));
    float gas=smoothstep(.28,.85,strata(stream*.49));
    float pressure=speed*(.21+wind)*(.47+.93*gas);
    rock+=vec3(1.,.17,.019)*fresnel*(.54+1.74*pressure+gas);
    rock+=vec3(1.,.265,.036)*pressure*(.09+.22*reflection);
    rock+=vec3(1.,.67,.29)*fresnel*fresnel*(.29+gas+1.25*pressure);
    vec3 color=rock+glow;
    color=mix(vec3(1.,.39,.092),color,.45+.55*emerge);
    fragColor=vec4(color,emerge*Fall.w);
}
