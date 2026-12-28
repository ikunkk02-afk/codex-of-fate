#version 150
uniform sampler2D Sampler0;
uniform mat4 Unproject;
uniform vec3 eye;
uniform vec2 Moment; // seconds, flash scale
in vec2 uv;
out vec4 fragColor;
const vec3 altar = vec3(0.0, 181.0, -130.0);

const mat2 octave = mat2(1.655, 1.235, -1.235, 1.655);

float sat(float x) { return clamp(x, 0.0, 1.0); }
float sq(float x) { return x*x; }
mat2 turn(float r) { return mat2(cos(r), sin(r), -sin(r), cos(r)); }
float field(vec3 p) {
    vec3 grid=floor(p), f=fract(p);
    f=f*f*(3.-2.*f);
    vec2 texel=grid.xy+vec2(37,17)*grid.z+f.xy;
    vec2 n=textureLod(Sampler0,fract((texel+.5)/256.),0.).rg;
    return mix(n.x,n.y,f.z);
}

float fractal(vec3 p) {
    float a = .535*field(p);
    p = vec3(octave*p.xy, p.z*2.03)+11.7;
    a += .263*field(p);
    p = vec3(octave*p.xy, p.z*2.17)+7.3;
    a += .135*field(p);
    return a + .067*field(vec3(octave*p.xy, p.z*1.96));
}

// The cloud layer follows a curved shell. The lower scud and upper anvils have
// independent velocities, and their illumination comes from the opening below.
vec3 firmament(vec3 ray, float storm, float fire, float flash, float ash, float time) {
    float altitude = smoothstep(-.05,.64,ray.y);
    vec3 sun = normalize(vec3(-.59,.139,-1.0));
    float sunward = max(0.0,dot(ray,sun));
    float sunset = pow(sunward,9.0);
    vec3 horizon = mix(vec3(.82,.49,.43),vec3(1.16,.73,.39),sunset);
    vec3 dusk = mix(horizon,vec3(.125,.188,.337),pow(altitude,.38));
    dusk += vec3(1.25,.69,.25)*pow(sunward,218.0);
    dusk += vec3(1.6,1.36,.84)*smoothstep(.99978,.99985,sunward);
    vec3 murk = mix(vec3(.34,.245,.335),vec3(.068,.060,.133),pow(altitude,.44));
    vec3 sky = mix(dusk,murk,storm);
    sky += vec3(.41,.104,.021)*ash*(1.0-altitude);

    // The same world-space dome is visible from the ground and from above.
    vec3 base = eye + vec3(0.0,2240.0,130.0);
    float b = dot(base,ray), h = dot(base,base);
    float low = b*b-h+2390.0*2390.0;
    float high = b*b-h+2524.0*2524.0;
    float coverage = smoothstep(-.085,.16,ray.y);
    if (high>0.0 && coverage>0.0) {
        float start = max(0.0,-b+sqrt(max(0.0,low)));
        float stop = max(0.0,-b+sqrt(high));
        if (h>2390.0*2390.0 && b<0.0 && low>0.0) {
            start = max(0.0,-b-sqrt(high));
            stop = max(0.0,-b-sqrt(low));
        }
        const int STEPS = 22;
        // Interleave the samples between neighbouring rays. A single fixed
        // slice phase otherwise draws horizontal layers near the horizon.
        float phase=.04+.92*fract(52.982*fract(dot(gl_FragCoord.xy,vec2(.06711056,.00583715))));
        float stepLen = min(600.0,stop-start)/float(STEPS);
        float pass = 1.0;
        vec3 air = vec3(0.0);
        float wind = time*.043;
        for (int i=0; i<STEPS; ++i) {
            vec3 p = eye+ray*(start+(float(i)+phase)*stepLen);
            vec3 rel = p-altar;
            float height = sat((length(base+p-eye)-2390.0)/134.0);
            vec2 q = rel.xz+vec2(0.0,.32*rel.y);
            float radius = length(q);
            float shear = exp(-.0038*radius);
            q = turn(storm*shear*(2.76+time*.173)-.38*height*shear)*q;
            vec3 f = vec3(q*.0124+vec2(wind,-.47*wind),height*1.12+wind*.23);
            f.xy += .36*vec2(field(f*.88),field(f*.88+22.69));
            float n = fractal(f);
            float billow = n-.585+.195*storm-.60*sq(height-.46);
            billow -= .42*fire*(1.0-smoothstep(62.0,164.0,radius));
            float density = sat(5.6*billow);
            if (density<=.001) continue;
            float rim = sat(1.16-density*1.01);
            float side = sat(.56+2.35*(n-field(f+vec3(-.18,.05,.195))));
            float lit = sat(.27*side+.27*height+.53*rim);
            vec3 duskCloud = mix(vec3(.209,.175,.283),vec3(.86,.536,.46),lit);
            duskCloud += vec3(.79,.44,.22)*sunset*(.24+.76*rim);
            vec3 bank = mix(vec3(.016,.012,.046),vec3(.281,.242,.385),lit*lit);
            vec3 cloud = mix(duskCloud,bank,storm);
            float apron = exp(-abs(radius-133.0)*.009);
            cloud += vec3(.74,.106,.041)*fire*apron*(.16+.55*rim+.33*side);
            cloud += vec3(1.18,.49,.165)*flash*exp(-.003*length(p.xz))*(.76+.53*rim);
            cloud += vec3(.21,.098,.048)*ash*exp(-.005*length(p.xz));
            float opacity = 1.0-exp(-.075*density*stepLen);
            air += cloud*pass*opacity;
            pass *= 1.0-opacity;
            if (pass<.018) break;
        }
        sky = mix(sky,air+pass*sky,coverage);
    }
    return sky;
}


void main() {
    vec4 p=Unproject*vec4(uv*2.-1.,1.,1.);
    vec3 ray=normalize(p.xyz);
    float t=Moment.x;
    float storm=smoothstep(.79,1.45,t)*(1.0-.65*smoothstep(14.0,24.0,t));
    float fire=smoothstep(1.52,3.94,t)*(1.0-smoothstep(8.64,11.42,t));
    float after=max(0.0,t-12.0);
    float flash=Moment.y*smoothstep(11.995,12.10,t)*(1.42*exp(-after*2.74)+.56*exp(-after*.55));
    float ash=smoothstep(12.0,13.57,t)*(1.0-smoothstep(14.82,24.0,t));
    vec3 sky=firmament(ray,storm,fire,flash,ash,t);
    vec3 impact=vec3(0.0,9.0,0.0)-eye;
    float toward=sat(dot(ray,impact)/max(.1,length(impact)));
    sky+=vec3(1.11,.63,.27)*flash*(.18+pow(toward,5.0));
    sky+=vec3(1.07,.96,.74)*flash*.44*exp(-after*4.3);
    // Store two stops of headroom without a floating point framebuffer.
    fragColor=vec4(max(sky,vec3(0))*.25,1.);
}
