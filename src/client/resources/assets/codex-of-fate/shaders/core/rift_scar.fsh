#version 150
in vec2 uv;
in vec4 tint;
out vec4 fragColor;

void main() {
    float seed = tint.r, age = tint.g;
    vec3 hot = vec3(1., .94, .62);
    vec3 red = vec3(1., .10, .012);
    if (uv.x > 2.) {
        float d = abs(uv.x - 4.);
        float core = 1. - smoothstep(.045, .34, d + .23 * uv.y);
        float flare = core + .57 * exp2(-6. * d);
        fragColor = vec4(tint.a * mix(hot, red, uv.y) * flare * (1. - uv.y), 0.);
    } else {
        float x = uv.x + seed * 7.;
        float broken = abs(fract(x * 4.) - .5) + .32 * abs(fract(x * 13.) - .5);
        float heat = 1. - smoothstep(.06, .91, age + .16 * seed);
        float d = max(0., uv.y - .19 * broken * heat);
        float aa = min(.19, fwidth(uv.y));
        float core = 1. - smoothstep(.02, .05 + .06 * heat + aa, d);
        float halo = exp2(-5. * d) * (1. - uv.y);
        vec3 light = mix(red, hot, heat) * core + mix(red, vec3(1.,.37,.04), heat) * halo;
        fragColor = tint.a * vec4(light, .68 * core + .21 * halo);
    }
}
