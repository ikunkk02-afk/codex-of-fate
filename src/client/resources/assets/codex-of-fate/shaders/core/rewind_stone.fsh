#version 150
uniform sampler2D Sampler0;
in vec2 uv;
in vec2 corner;
in vec4 light;
out vec4 fragColor;
void main() {
    vec3 rock=texture(Sampler0,uv).rgb;
    vec3 albedo=rock*rock*1.08+rock*.47;
    vec2 p=abs(corner);
    float border=1.-max(p.x,p.y);
    float aa=min(.18,fwidth(border));
    float hot=step(.5,light.a);
    float power=(light.a*255.-hot*128.)/126.;
    vec3 glint=mix(vec3(.08,.97,.97),vec3(1.,.62,.15),hot);
    float rim=(1.-smoothstep(.0,.024+aa*.5,border))*(.16+.72*min(p.x,p.y));
    float seam=exp(-10.*border)*(.08+.28*albedo.r);
    vec3 day=albedo*light.rgb;
    vec3 blue=day*vec3(.57,.88,1.12)+glint*(.08+rim+seam)+.12*rim;
    fragColor=vec4(mix(day,blue,power),1.);
}
