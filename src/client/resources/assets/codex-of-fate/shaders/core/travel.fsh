#version 150
#moj_import <codex_of_fate/wayfaring.glsl>
uniform sampler2D Sampler0;
uniform vec4 Phase; // amount of occlusion, seconds, motion
uniform vec4 Focus;
in vec2 uv;
out vec4 fragColor;

void main() {
    // A brief match cut through the dark between the two skins of the doorway.
    // Never sample the (possibly empty) main target on the chunk loading screen.
    vec2 p = (uv-Focus.xy)*vec2(Focus.w/Focus.z,1.);
    float t = Phase.y;
    float haze = noise(p*4.+vec2(0.,t*.04));
    float light = exp(-abs(p.x-.12*p.y)*5.);
    float glints = dust(vec2(p.x,p.y*31.-t*.82),61.,90.);
    vec3 night = vec3(.009,.008,.036)+vec3(.031,.038,.12)*haze;
    night += (vec3(.45,.63,1.)*glints+ICE*.08*light*haze)*Phase.z;
    if (Phase.x < 1.) {
        float u = Phase.x;
        float cover = smoothstep(0.,1.,u + u*(1.-u)*(.41-haze+.57*p.x)*Phase.z);
        night = mix(texture(Sampler0,uv).rgb,night,cover);
    }
    fragColor = vec4(night,1.);
}
