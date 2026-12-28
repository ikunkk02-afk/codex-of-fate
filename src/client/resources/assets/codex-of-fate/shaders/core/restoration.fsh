#version 150
uniform sampler2D Sampler0;
uniform vec2 Origin;
uniform vec4 Phase; // charge, release age, opacity, effect strength
in vec2 uv;
flat in float spark;
out vec4 fragColor;

const vec3 jade = vec3(.035, .98, .73);
const vec3 honey = vec3(1., .66, .17);
const vec3 moon = vec3(.86, 1., .89);

mat2 rotate(float a) {
    float c = cos(a), s = sin(a);
    return mat2(c, s, -s, c);
}

// Each tile has a central pixel. Fetch the authored texel without filtering
// across a glyph or into the next tile as the two orbital layers turn.
vec4 ink(vec2 p, ivec2 tile) {
    ivec2 cell = ivec2(floor(p * 48.0 + .5));
    if (any(greaterThan(abs(cell),ivec2(48)))) return vec4(0.);
    return texelFetch(Sampler0, cell + 48 + tile * 97, 0);
}
float bell(float x) { return exp2(-x*x); }

float flare(vec2 p) {
    vec2 q = abs(p);
    return bell(length(q)*7.) + .7*bell(1.9*q.y+34.*q.x) + .65*bell(2.6*q.x+33.*q.y);
}

void main() {
    float t = Phase.x, age = Phase.y, power = Phase.w;
    if (spark != 0.) {
        float light = abs(spark) * Phase.z;
        vec3 tint = spark > 0. ? honey : jade;
        vec2 q = abs(floor(uv*5.+.5));
        float crossLight = max(q.x,q.y) <= 2. && min(q.x,q.y) == 0. ? 1. : 0.;
        fragColor = vec4(light*(moon*crossLight+tint*.52*bell(length(uv)*2.5)), 0.);
        return;
    }

    float bloom = smoothstep(.08,.64,t);
    float rise = smoothstep(.14,.74,t);
    float release = smoothstep(0.,1.,age);
    float pulse = bell((t - 1. + age*.42)*8.)*power;
    vec2 centre = vec2(0.,mix(.53,.302,bloom) - release*.042);
    float size = .279*(.26+.74*bloom+.23*release);
    vec2 p = (uv-centre)/size;
    float r = length(p);
    vec3 light = vec3(0.);
    float shade = 0.;

    if (r < 1.18) {
        vec4 tree = ink(p, ivec2(0,0));
        vec4 orbit = ink(rotate(-1.12*(t-1.)-.32*age)*p, ivec2(1,0));
        vec4 runes = ink(rotate(.76*(t-1.)+.21*age)*p, ivec2(0,1));
        vec4 crest = ink(p, ivec2(1,1));
        float growth = smoothstep(.30,.60,t + p.y*.44);
        float trace = smoothstep(.06,.42,t);
        vec4 marks = runes*trace + orbit*smoothstep(.23,.60,t) + tree*growth;
        marks = mix(marks,crest,crest.a*rise);
        float solid = clamp(marks.a,0.,1.);
        float glass = (1.-smoothstep(.80,.85,r))*(.62+.13*bell((r-.72)*9.))*trace;
        shade = max(glass, solid*.98);
        // Keep the palette and square edges intact. Only the backlight blooms.
        light = mix(vec3(.004,.057,.082)*glass, marks.rgb, solid);
        float sweep = bell((p.y-.45+1.15*(t-.2))*9.);
        float glints = pow(max(0.,cos(4.*atan(p.y,p.x)+5.*t+age)),22.);
        float halo = .23*bell((r-.815)*14.) + .12*bell((r-.48)*10.) + .08*bell(r*2.);
        light += jade*halo*trace*(1.-.72*solid);
        light += honey*glints*bell((r-.82)*11.)*.39*trace;
        light += (moon*.41*solid+honey*.11)*sweep*rise;
        light += (honey*.28+moon*.12)*flare((p+vec2(0.,.21))*3.2)*growth;
        light += pulse*(jade*halo*.76 + honey*solid*.22);
    }
    // The book projects a fan of narrow, moving shafts up through the seal.
    float h = Origin.y - uv.y;
    float x = uv.x - Origin.x*(1.-smoothstep(.01,.36,h));
    float k = x/(.115+max(0.,h));
    float fan = smoothstep(-.04,.08,h)*(1.-smoothstep(.10,Origin.y-.17,h))*bell(k*1.92);
    float shafts = pow(.5+.5*cos(k*35.+t*6.+sin(k*19.-t*5.)),5.);
    float filaments = pow(.5+.5*cos(k*82.-t*7.),12.);
    vec3 mist = jade*(.095+.19*shafts+.18*filaments)*fan;
    mist += jade*.17*bell(length(vec2(x*5.4,h*10.)));
    mist += honey*.36*bell(length(vec2(x*13.,h*15.)));
    mist += moon*.53*flare(vec2(x*3.4,h*6.));
    light += mist*smoothstep(.15,.45,t)*(1.-smoothstep(.0,.68,age))*(.68+.32*power+.31*pulse);

    float wave = bell((length(uv - vec2(0.,.3)) - .22 - .43*age)*64.);
    light += jade*wave*power*.45*smoothstep(0.,.25,age)*step(.999,t);
    fragColor = vec4(light, shade)*Phase.z;
}
