#version 150
in vec3 point;
in vec2 uv;
in vec3 tint;
flat in int kind;
out vec4 fragColor;

void main() {
    float edge = abs(uv.y);
    if (kind == 2) {
        float r = abs(uv.x)+edge;
        float a = 1.-smoothstep(.25,.82,r);
        fragColor = vec4(tint*(a+exp(-r*4.)),a);
    } else if (kind == 3) {
        float roll = sin(uv.x*3.14159);
        float taper = .5+.24*sin(13.*uv.x)+.15*sin(27.*uv.x);
        float a = (1.-smoothstep(.06,.98,edge))*roll;
        vec3 smoke = vec3(.011,.007,.046) + tint*.08*edge;
        float seam = abs(uv.y-taper);
        smoke += tint*(.84*exp(-seam*17.)+.17*exp(-seam*4.));
        fragColor = vec4(smoke*roll*(1.-smoothstep(.76,1.,edge)),a*.9);
    } else {
        float a = (1.-smoothstep(.12,1.,edge))*sin(3.14159*uv.x);
        vec3 ink = vec3(.014,.009,.055)*a;
        if (kind == 1) ink += tint*a*(.13 + .84*exp(-abs(uv.y-.46)*14.));
        fragColor = vec4(ink,a*.95);
    }
}
