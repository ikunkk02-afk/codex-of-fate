#version 150
uniform sampler2D Sampler0;
in vec2 uv;
flat in float clock;
flat in int layer;
flat in float opacity;
out vec4 fragColor;

const vec3 ember = vec3(1.0, .065, .155);
const vec3 gold = vec3(1.0, .61, .16);
const vec3 ivory = vec3(1.0, .98, .77);
float aa;

float line(float d, float halfWidth) {
    return 1.0-smoothstep(halfWidth-aa, halfWidth+aa, abs(d));
}
float halo(float d, float reach) {
    return exp2(-abs(d)/reach);
}
vec4 luminous(float lines, float fire, float white, float fog) {
    float coverage = clamp(lines + fire + white + fog, 0.0, 1.0);
    vec3 light = gold*lines + ember*fire + ivory*white + vec3(.95,.015,.085)*fog;
    return vec4(light / max(.001, coverage), coverage);
}

// deathmark_palm.grid is a 64x128 sheet. The rim occupies the top half.
// The four 32x32 cells below hold the star and three frames of the eye.
vec4 palm() {
    vec2 st = vec2(.5 + .5*uv.x, .5 - .5*uv.y);
    int size = layer == 1 ? 64 : 32;
    ivec2 pixel = clamp(ivec2(st * float(size)), ivec2(0), ivec2(size-1));
    if (layer != 1) {
        int cell = layer == 0 ? 0 : 1 + int(clock);
        pixel += ivec2(32*(cell%2), 64 + 32*(cell/2));
    }
    vec4 ink = texelFetch(Sampler0, pixel, 0);
    if (layer == 1 && ink.a == 0.0) {
        // Step the glow on the same pixel grid. Leave the centre clear for the eye.
        float radius = floor(length(vec2(pixel) - 31.5));
        float band = max(0.0, 1.0 - abs(radius - 23.0) / 9.0);
        return vec4(ember, band * (.50 + .28 * clock));
    }
    if (layer != 9) {
        // Light the runes on impact while keeping the wine-red glass translucent.
        bool glass = layer == 1 && ink.g < .12;
        ink.a *= glass ? .83 : 1.0;
        ink.rgb += vec3(.27,.18,.10) * (.21 + clock) * (glass ? vec3(1,.1,.3) : ink.rgb);
    }
    return ink;
}

// The white edge moves first, followed by a crimson wake and two thinner gold traces.
vec4 cut(vec2 p, float t, int kind) {
    bool finalCut = kind == 3;
    bool strong = kind != 2;
    float tip = mix(-.14,1.12,smoothstep(0.0,finalCut ? .13 : .24,t));
    float draw = 1.0-smoothstep(tip-.19,tip,p.x);
    float span = max(0.0,1.0-p.x*p.x);
    float bend = finalCut ? 0.0 : strong ? .25 : .49;
    float y = p.y+bend*(p.x*p.x-.09)-.12*t;
    float heat = 1.0-smoothstep(.15,strong ? .79 : .57,t);
    float width = (.16+.84*heat) * span * (finalCut ? .152 : strong ? .111 : .071);
    float edge = line(y,width*.43);
    float lip = line(y+.28*width,width*1.24);
    float wake = smoothstep(-.43*span-.01,.0,y) * (1.0-smoothstep(-.04,.04,y));
    float spine = line(y+.21*span,.008+.014*width);
    float split = line(y+.31*span+.08*p.x,.008)*smoothstep(.18,.86,span);
    float glint = halo(p.x-tip+.14,.055)*halo(y,.115)*(1.0-smoothstep(.18,.34,t));
    float sparks = line(y-.094*span,.008)*smoothstep(.08,.51,p.x);
    vec4 col = luminous(1.15*spine+sparks+glint,lip+.6*heat*wake+split,
                         edge*(.25+1.45*heat)+glint,halo(y,.115)*(.36+.6*heat));
    // A dark underside separates the blade from red hit flashes in daylight.
    float shadow = line(y+.094*span,.095*span) * (1.0-lip) * heat;
    col.rgb = mix(col.rgb,vec3(.22,.008,.048),.77*shadow);
    col.a = max(col.a,.95*shadow) * draw * smoothstep(.0,.17,span) * (1.0-smoothstep(.21,strong ? .94 : .79,t));
    return col;
}

vec4 shock(vec2 p, float t) {
    float r = length(p);
    float a = atan(p.y,p.x);
    float rim = r-.84;
    float arc = smoothstep(-.66,.46,cos(a*5.0+t*5.0)+.46*sin(9.0*a));
    float inner = line(rim+.09,.009)*mix(.0,.72,arc);
    float edge = line(rim,.029-.021*t);
    vec4 col = luminous(inner,edge,.6*edge,halo(rim,.055)*.55);
    col.a *= arc*(1.0-smoothstep(.35,.9,t))*(1.0-smoothstep(.9,1.0,r));
    return col;
}

void main() {
    aa = max(.002, min(.038, length(fwidth(uv))*.47));
    vec4 color;
    if (layer == 0 || layer == 1 || layer == 9) color = palm();
    else if (layer == 4) {
        // A three-pixel glint or a single pixel of burning dust.
        if (clock < .5) {
            bvec2 edge = greaterThan(abs(uv), vec2(1.0/3.0));
            color = vec4(any(edge) ? gold : ivory, all(edge) ? 0.0 : 1.0);
        } else color = vec4(clock < 1.5 ? ember : ivory, 1.0);
    } else if (layer == 6) {
        color = texture(Sampler0,vec2(.5+.5*uv.x,.5-.5*uv.y));
    } else if (layer == 7) {
        float d = abs(uv.x+.26)+abs(uv.y)*.88;
        color = luminous(line(d,.74),line(d,.86),line(d,.49),halo(d,.33));
    } else if (layer == 8) color = shock(uv,clock);
    else color = cut(uv,clock,layer);
    fragColor = vec4(color.rgb,color.a*opacity);
}
