#version 150
in vec2 uv;
in vec4 tint;
out vec4 fragColor;

void main() {
    vec2 p = abs(uv);
    if (uv.x > 2.) {
        p.x = abs(uv.x - 4.);
        float halo = exp2(-8. * dot(p, p));
        float star = 1. - smoothstep(.08, .19, min(p.x, p.y) + .23 * max(p.x, p.y));
        fragColor = vec4(tint.a * (halo * tint.rgb + star * vec3(.88, .99, .95)), 0.);
    } else {
        float d = 1. - max(p.x, p.y);
        float line = 1. - smoothstep(.016, .035 + .5 * fwidth(d), d);
        float corner = smoothstep(.54, .96, min(p.x, p.y));
        float edge = (.34 + .66 * corner) * line;
        vec3 light = tint.rgb * (edge + .26 * exp2(-14. * d)) + vec3(.38 * edge * corner);
        fragColor = vec4(tint.a * light, tint.a * edge * .42);
    }
}
