#version 330 core
in vec2 uv;
uniform sampler2D frame;
uniform sampler2D glow;
uniform float time;
uniform int mode;
out vec4 color;
void main() {
    vec2 pixel=1./vec2(textureSize(frame,0));
    if(mode==0) {
        vec3 b=vec3(0.);
        for(int i=-2;i<=2;i++)for(int j=-2;j<=2;j++) {
            vec3 c=texture(frame,uv+vec2(i,j)*pixel*2.1).rgb;
            b+=min(c,2.1)*smoothstep(.74,1.15,max(c.r,max(c.g,c.b)));
        }
        color=vec4(b/25.,1.);
        return;
    }
    vec3 c=texture(frame,uv).rgb;
    vec2 g=1./vec2(textureSize(glow,0));
    vec3 b=vec3(0.);
    for(int i=1;i<=16;i++) {
        float a=2.39996*float(i);
        vec2 d=vec2(cos(a),sin(a))*g;
        b+=texture(glow,uv+d*(.25+float(i)*.36)).rgb;
        b+=.67*texture(glow,uv+3.1*d*sqrt(float(i))).rgb;
    }
    c+=.17*texture(glow,uv).rgb+b*.013;
    float flash=smoothstep(11.95,12.05,time)*(1.-smoothstep(12.08,12.49,time));
    c=mix(c,vec3(1.2,1.07,.91),flash);
    vec2 p=(uv-.5)*vec2(1.12,1.);
    c*=1.-.31*dot(p,p);
    c=(c-.02)*1.043;
    c=min(c,vec3(.79))+.22*(1.-exp(-max(vec3(0.),c-.79)*4.5));
    c+=.010*(fract(52.98*fract(dot(gl_FragCoord.xy+floor(30.*time),vec2(.06711056,.00583715))))-.5);
    c*=smoothstep(-.02,.18,time)*(1.-smoothstep(23.43,24.,time));
    color=vec4(c,1.);
}
