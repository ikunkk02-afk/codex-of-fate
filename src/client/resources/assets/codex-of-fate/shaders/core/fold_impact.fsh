#version 150
#moj_import <codex_of_fate/wayfaring.glsl>
uniform sampler2D Sampler0;
uniform vec4 Phase; // ticks since rupture, effect strength, wide shot, outbound gate
uniform vec4 Focus; // projected centre of the tear and pixel size
in vec2 uv;
out vec4 fragColor;

vec3 scene(vec2 q) {
    return texture(Sampler0,clamp(q,Focus.zw,1.-Focus.zw)).rgb;
}

float value(vec3 c) {
    return dot(c,vec3(.27,.63,.10));
}

// Long torn wedges interleaved with fine radial scratches. The seeds stay fixed
// through the cut so the burst reads as one movement away from the two hands.
float splinters(float a, float r, float count, float travel, float seed) {
    float lane = a*count;
    float id = floor(lane);
    float h = hash(vec2(id,seed));
    float k = hash(vec2(id+71.,seed));
    float start = .084+.52*h*h+travel*(.58+.73*k);
    float u = (r-start)/(.20+.72*k);
    float width = (.018+.142*h*h)*smoothstep(0.,.68,u)*(1.-smoothstep(.78,1.,u));
    float d = abs(fract(lane)-.27-.44*k-.10*u*(h-.5));
    float aa = clamp(.65*fwidth(lane),.008,.19);
    return (1.-smoothstep(width,width+aa,d))*smoothstep(0.,.026,width);
}

void main() {
    float t = Phase.x;
    vec2 aspect = vec2(Focus.w/Focus.z,1.);
    vec2 delta = uv-Focus.xy;
    vec2 p = delta*aspect;
    float r = length(p);
    float a = atan(p.y,p.x+.000001)/TAU+.5;
    float falloff = 1.-smoothstep(2.,7.,t);
    float travel = max(0.,t-1.3)*.126;
    float blades = splinters(a,r,58.,travel,19.);
    float sparks = splinters(a,r,187.,travel*1.4,78.);
    float streak = max(blades,sparks*.81);
    float grain = noise(vec2(a*141.,7.))-.5;
    float front = length(p*vec2(.85,1.14))-(.08+.173*t)*(1.+grain*.17);
    float shell = exp(-abs(front)*52.)+.38*exp(-abs(front+.027+grain*.034)*112.);
    // A single expanding pressure wave, with the two halves dragged out laterally.
    float speed = exp(-t*.6);
    vec2 kick = delta*(.052*speed+.044*shell*falloff);
    kick.x += .009*sign(p.x)*shell*falloff;
    vec2 q = uv-kick;
    vec3 original = scene(uv);
    vec3 color = scene(q);
    vec2 slip = delta*(.040*speed+.014*shell)*falloff;
    color = (color*3.+scene(q-slip)+scene(q-slip*2.))/5.;
    vec3 glow = mix(ICE,GOLD,Phase.w);
    color += (glow+.22)*falloff*(.47*shell+.33*streak);

    if (t < 3.25) {
        // Print the actual fingers, skin, glass and sky in two tones. Change
        // polarity exactly once when the lens jumps over the shoulder.
        vec2 dx = vec2(Focus.z*1.7,0.), dy = vec2(0.,Focus.w*1.7);
        float l = value(scene(q-dx)), b = value(scene(q-dy));
        float h = value(scene(q+dx)), k = value(scene(q+dy));
        float edge = smoothstep(.062,.34,length(vec2(l-h,b-k)));
        float y = value(scene(q));
        float detail = y-.25*(l+h+b+k);
        float hatch = sin((q.x/Focus.z+q.y/Focus.w)*1.19);
        float tone = y + 1.36*detail - .15*smoothstep(.36,.94,r);
        float ink = smoothstep(.325,.442,tone+.036*hatch);
        float cuts = max(max(streak,edge*.9),smoothstep(.46,.92,shell));
        ink = mix(ink,1.-ink,cuts);
        // An angled split and the horizontal stress line meet at the tear.
        float seam = abs(p.x-.14*p.y-.019*(noise(vec2(p.y*33.,2.))-.5));
        float glint = exp(-seam*149.-abs(p.y)*5.) + exp(-abs(p.y+.06*p.x)*235.-abs(p.x)*3.2);
        float star = smoothstep(.06,.54,glint+1.36*exp(-r*31.));
        ink = max(ink,star);
        float paper = mix(1.-ink,ink,Phase.z);
        color = mix(vec3(.014+.944*paper),color,smoothstep(2.21,3.25,t));
    }
    fragColor = vec4(mix(original,color,Phase.y),1.);
}
