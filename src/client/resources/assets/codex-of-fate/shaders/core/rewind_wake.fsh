#version 150
in vec2 uv;
in vec4 light;
out vec4 fragColor;
void main(){
    vec3 color=light.rgb;
    if(uv.x>2.) {
        vec2 p=abs(uv-vec2(4.,0.));
        float star=1.-smoothstep(.01,.085,min(p.x,p.y)+.1*max(p.x,p.y));
        color=color*exp2(-7.*dot(p,p))+.75*star;
    } else {
        float d=abs(uv.x);
        float core=1.-smoothstep(.01,.22,d);
        color=(color*(.32*exp2(-5.*d*d)+.72*core)+.18*core)*pow(max(0.,1.-uv.y),1.55);
    }
    fragColor=vec4(color*light.a,0.);
}
