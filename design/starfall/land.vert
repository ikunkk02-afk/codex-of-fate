#version 330 core
layout(location=0) in vec4 corner;
layout(location=1) in vec3 size;
uniform mat4 VP;
out vec3 pos;
flat out vec3 tint;
flat out vec3 n;
out vec3 unit;
const int tri[6]=int[6](0,1,2,2,3,0);
const vec3 axis[3]=vec3[3](vec3(1,0,0),vec3(0,1,0),vec3(0,0,1));
void main() {
    int f=gl_VertexID/6;
    int ax=f/2;
    int k=tri[gl_VertexID%6];
    float u=(k==1||k==2)?1.:0.;
    float v=(k>=2)?1.:0.;
    bool neg=(f%2)==1;
    vec3 a=axis[ax], b=axis[(ax+1)%3], c=axis[(ax+2)%3];
    n=neg?-a:a;
    unit=(neg?0.:1.)*a+(neg?1.-u:u)*b+v*c;
    pos=corner.xyz+unit*size;
    int rgb=int(corner.a);
    tint=vec3(rgb>>16,(rgb>>8)&255,rgb&255)/255.;
    gl_Position=VP*vec4(pos,1);
    if(size.y==0.&&f!=2) gl_Position=vec4(-2.,-2.,-2.,1.);
}
