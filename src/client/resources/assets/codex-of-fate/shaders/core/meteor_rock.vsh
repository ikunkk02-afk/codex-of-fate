#version 150
in vec3 Position;
uniform mat4 Transform;
uniform mat4 Spin;
uniform vec3 Center;
uniform float Scale;
out vec3 stone;
out vec3 crust;
out vec3 local;
out vec3 toEye;

float hash(vec3 p) {
    p=fract(p*vec3(.1031,.11369,.13787));
    p+=dot(p,p.zyx+19.19);
    return fract((p.x+p.y)*p.z);
}
float field(vec3 p) {
    vec3 a=floor(p), f=fract(p);
    f=f*f*(3.0-2.0*f);
    vec3 i=vec3(1,0,0);
    return mix(mix(mix(hash(a),hash(a+i.xyz),f.x),mix(hash(a+i.zxy),hash(a+i.xxy),f.x),f.y),
               mix(mix(hash(a+i.yzx),hash(a+i.xyx),f.x),mix(hash(a+i.zxx),hash(a+1.0),f.x),f.y),f.z);
}
// The same cells drive the large glowing seams in the fragment pass.
// Raising each slab separately leaves actual valleys in the rotating silhouette.
float relief(vec3 p) {
    vec3 cell=floor(p), f=fract(p);
    float d=10., second=10., height=0.;
    for(int x=-1;x<=1;x++) for(int y=-1;y<=1;y++) for(int z=-1;z<=1;z++) {
        vec3 off=vec3(x,y,z);
        vec3 h=fract((cell+off)*vec3(.1031,.1030,.0973));
        h+=dot(h,h.yxz+33.33);
        h=fract((h.xxy+h.yzz)*h.zyx);
        vec3 v=off+.11+.78*h-f;
        float r=dot(v,v);
        second=min(second,max(r,d));
        if(r<d) height=h.x;
        d=min(d,r);
    }
    return smoothstep(.0,.18,sqrt(second)-sqrt(d))*(1.3+2.5*height)-1.52;
}
void main() {
    vec3 p=Position;
    float fold=field(p*2.6+17.1)-.5;
    // Coordinates follow the original sphere, not the displaced radius. Even
    // narrow chasms keep the hot seam aligned with the groove as it turns.
    crust=p*2.15+vec3(.21,-.31,.17)*fold+vec3(1.7,5.3,-2.4)*(Scale-2.5);
    float radius=19.2 + fold*4.3 + (field(p*7.2)-.5)*2.3
                      + (field(p*16.)-.5)*1.4 + relief(crust);
    stone=radius*p*vec3(1.04,.98,1.0);
    local=mat3(Spin)*stone*Scale;
    toEye=-(Center+local);
    gl_Position=Transform*vec4(-toEye,1);
    gl_Position.z=min(gl_Position.z,gl_Position.w*.999997);
}
