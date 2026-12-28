#version 330 core
layout(location=0) in vec3 Position;
uniform float scale;
uniform vec3 eye;
uniform mat4 Transform;
uniform mat4 Spin;
uniform vec3 Center;
out vec3 stone;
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
void main() {
    vec3 p=Position;
    float radius=19.2 + (field(p*2.6+17.1)-.5)*4.5 + (field(p*6.8)-.5)*2.9 + (field(p*16.0)-.5)*1.35;
    stone=radius*p*vec3(1.04,.98,1.0);
    local=mat3(Spin)*stone*scale;
    toEye=eye-Center-local;
    gl_Position=Transform*vec4(Center+local,1);
    gl_Position.z=min(gl_Position.z,gl_Position.w*.999997);
}
