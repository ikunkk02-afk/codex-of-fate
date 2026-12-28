#version 150

in vec2 eye;
uniform sampler2D Sampler0; // polar strips: lancets below, inscriptions above
uniform vec4 Lids;          // visibility, aperture, gaze, contraction
uniform vec3 Pulse;         // seconds, impact, verdict (zero during the summoning rite)
out vec4 fragColor;

float hash(vec2 p) {
    vec3 q = fract(p.xyx * vec3(.1031, .1030, .0973));
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1,0)), f.x),
               mix(hash(i + vec2(0,1)), hash(i + vec2(1,1)), f.x), f.y);
}

// Sample the footprint of each pixel in the polar atlas.
vec3 engraving(float u, float v, float band, vec2 width) {
    if (v <= 0.0 || v >= 1.0) return vec3(0);
    vec2 uv = vec2(u, (band+v)*.5);
    vec2 du = vec2(width.x*.32,0), dv = vec2(0,width.y*.16);
    return (texture(Sampler0,uv+du+dv).rgb + texture(Sampler0,uv+du-dv).rgb
          + texture(Sampler0,uv-du+dv).rgb + texture(Sampler0,uv-du-dv).rgb)*.25;
}

vec4 seals(vec2 p, float time, float wake) {
    // Both engravings turn around the same axis, not around the moving pupil.
    float radius = length(p);
    float turn = atan(p.y,p.x+.000001)/6.2831853;
    vec2 footprint = vec2(min(fwidth(turn),.006),fwidth(radius)/.30);
    float aa = max(.001, fwidth(radius));
    if (radius < .47 || radius > 1.57) return vec4(0);
    float spin = time + .13*smoothstep(3.74,4.08,time) + .23*smoothstep(5.7,6.25,time);
    float a = turn - spin*.078, b = turn + spin*.049;
    // The support lines of two equilateral triangles, locked to the ruby wheel.
    float phase = 6.2831853*a;
    vec2 v = radius*vec2(cos(phase),sin(phase));
    float side = .8660254*abs(v.y);
    float d1 = max(-v.x, .5*v.x+side)-.56;
    float d2 = max( v.x,-.5*v.x+side)-.56;
    float star = min(abs(d1),abs(d2));
    float strokes = 1.0-smoothstep(.002,.004+aa,star);
    strokes += .5*(1.0-smoothstep(.001,.002+aa,abs(star-.024)));
    float tips = length(vec2(abs(fract(a*6.0+.5)-.5),radius-1.12));
    float spark = exp(-42.0*tips);
    vec3 inner = engraving(a, (radius-.987)/.285, 0.0, footprint);
    vec3 outer = engraving(b, (radius-1.215)/.33, 1.0, footprint);
    float inlay = smoothstep(1.24,1.29,radius)*(1.0-smoothstep(1.46,1.51,radius));
    float halo = exp(-23.0*abs(radius-1.405)) + .8*exp(-26.0*abs(radius-1.105));
    float glint = pow(max(0.0,cos(25.13274*a)),12.0);
    float flare = pow(max(0.0,cos(50.26548*b)),18.0);
    float hot = wake + Pulse.y;
    vec3 light = vec3(1.0,.052,.013)*(inner.g*1.75 + outer.g*1.15 + halo*.29);
    light += vec3(1.32,.15,.08)*inner.r + vec3(1.26,.78,.32)*outer.r;
    light += vec3(2.0,1.3,.72)*(inner.b + outer.b);
    light += vec3(.85,.18,.04)*(inner.g*glint + outer.g*flare);
    float trace = max(inner.r+inner.g+inner.b,outer.r+outer.g+outer.b);
    float alpha = clamp(.8*inlay + .33*halo + 2.8*trace,0.0,1.0);
    float sigil = (.69*strokes+.38*exp(-54.0*star)) * smoothstep(.38,.66,length(p*vec2(.47,1.0)));
    light += vec3(1.0,.105,.04)*sigil + vec3(2.6,1.3,.53)*spark;
    alpha = max(alpha,clamp(1.6*sigil+spark,0.0,1.0));
    return vec4(vec3(.074,.003,.012) + light*(.83 + hot*.54),alpha);
}

vec3 iris(vec2 p, float focus, float wake) {
    float r = length(p);
    float a = atan(p.y, p.x+.000001);
    float slit = abs(p.x) - mix(.223,.045,focus)*(1.0-pow(abs(p.y)/.88,1.6));
    // An irregular collarette splits the tight inner crypts from longer outer fibres.
    float bend = .023*sin(a*9.0 + r*6.0) + .017*sin(a*17.0-r*5.0);
    // Wrap angular noise through a circle so no seam cuts across the iris.
    vec2 ray = vec2(cos(a+bend),sin(a+bend));
    float coarse = noise(ray*(13.0+3.0*r));
    float crown = .56 + .13*(coarse-.5) + .034*sin(31.0*a);
    float fibres = noise(ray*(39.0+4.0*r+coarse));
    float streaks = noise(ray*(91.0+7.0*r)+fibres*1.7);
    float bands = .54*coarse + .72*fibres + .53*streaks;
    float heat = bands*bands*(.41 + .56*exp(-6.0*abs(r-crown)));
    heat += .24*exp(-60.0*abs(r-crown)) + .45*exp(-18.0*abs(slit));
    heat *= 1.0-.9*smoothstep(.73,.98,r);
    vec3 fire = vec3(.20,.001,.009) + vec3(1.16,.076,.021)*heat;
    fire += vec3(.62,.46,.18)*pow(max(0.0,heat-.52),2.0);
    fire += vec3(1.0,.24,.042)*exp(-51.0*abs(slit));
    fire += vec3(.8,.042,.016)*exp(-75.0*abs(r-.94));
    fire *= 1.0 + wake*.68;
    vec3 col = mix(vec3(.009,.001,.007),fire,smoothstep(-.012,.012,slit));
    col += vec3(.64,.19,.07)*exp(-49.0*abs(r-.84))*smoothstep(.36,.8,-p.y);
    return col;
}

// The small gold dial is engraved on the globe. It travels with the gaze while
// the great wheels behind the eye remain anchored to the sky.
vec3 dial(vec2 q, float t) {
    float opening = smoothstep(3.78,4.12,t);
    float focus = Lids.w;
    float lock = smoothstep(5.20,5.71,t);
    float release = smoothstep(6.0,6.45,t);
    float radius = 1.54-.39*opening-.56*focus+2.0*release;
    float r = length(q);
    float d = r-radius;
    float a = atan(q.y,q.x+.000001)/6.2831853;
    float turn = a-.072*t-.1*lock-.08*focus;
    float segment = abs(fract(6.0*turn+.5)-.5);
    float arc = 1.0-smoothstep(.39,.42,segment);
    float wire = exp(-95.0*abs(d))*arc + .66*exp(-138.0*abs(d+.072))*arc;
    float tooth = abs(fract(72.0*turn+.5)-.5);
    float graduations = (1.0-smoothstep(.04,.15,tooth))*(1.0-smoothstep(.028,.042,abs(d-.052)))*arc;
    float notch = abs(d)+1.72*segment;
    float gems = exp(-56.0*abs(notch-.102)) + 1.3*exp(-22.0*notch);
    float glint = pow(max(0.0,cos(18.84956*(a+t*.13))),14.0);
    vec3 c = vec3(1.0,.18,.035)*exp(-14.0*abs(d))*.33;
    c += vec3(1.0,.53,.13)*(wire+.74*graduations)*(.55+.65*glint+.65*lock);
    c += vec3(1.7,1.15,.55)*gems;
    return c*opening*(1.0-release);
}

vec3 eyeball(vec2 p, float wake) {
    // Reconstruct a front hemisphere. Rotate into eye space for pigmentation,
    // but keep lighting in sky space so the highlights slip across the iris.
    vec2 xy = (p-vec2(0,.024))*.98;
    vec3 n = vec3(xy,sqrt(max(0.0,1.0-dot(xy,xy))));
    float angle = .46*Lids.z;
    float c = cos(angle), s = sin(angle);
    vec3 local = vec3(c*n.x-s*n.z,n.y,s*n.x+c*n.z);
    vec2 q = local.xy/.367;
    float r = length(q);
    vec2 tissue = vec2(atan(local.x,local.z),local.y);
    float vascular = noise(tissue*vec2(4,16)+noise(tissue*9.0)*1.7);
    float branches = noise(tissue*vec2(13,41)+vascular*2.1);
    float veins = exp(-52.0*abs(vascular-.48)) + .39*exp(-66.0*abs(branches-.5));
    float diffuse = max(0.0,dot(n,normalize(vec3(-.52,.6,.65))));
    vec3 globe = vec3(.055,.008,.019)+vec3(.24,.099,.11)*diffuse*diffuse;
    globe += vec3(.43,.006,.018)*veins + vec3(.46,.019,.007)*exp(-6.0*abs(r-1.0));
    globe *= .22+.78*n.z;
    if (local.z > 0.0 && r < 1.04) {
        globe = mix(iris(q,Lids.w,wake),globe,smoothstep(.95,1.04,r));
    }
    if (Pulse.z > .5 && local.z > 0.0) globe += dial(q,Pulse.x);
    vec2 h = (n.xy-vec2(.25*s-.115,.15))*vec2(.72,1.37);
    float gloss = exp(-26.0*length(h)) + 1.35*exp(-2200.0*dot(h,h));
    gloss += .75*exp(-6500.0*dot(h-vec2(.044,-.022),h-vec2(.044,-.022)));
    return globe + vec3(1.0,.85,.73)*gloss;
}

void main() {
    float t = Pulse.x, flash = Pulse.y;
    float wake = smoothstep(3.75,3.89,t)*(1.0-smoothstep(3.89,4.15,t));
    float x = eye.x, y = eye.y;
    float curve = max(0.0,1.0-x*x);
    float span = 1.0-smoothstep(.962,1.0,abs(x));
    vec2 wind = vec2(x*5.0,y*7.0-t*.53);
    wind += 1.36*vec2(noise(wind*.74),noise(wind*.78+8.0));
    float smoke = .49*noise(wind) + .28*noise(wind*2.65) + .15*noise(wind*6.4) + .08*noise(wind*14.0);
    float socket = length(eye*vec2(.88,1.96));
    float mask = 1.0-smoothstep(.45,1.21,socket+.48*(smoke-.5));
    float dusk = 1.0-smoothstep(.73,1.55,length(eye)+.46*(smoke-.5));
    vec4 seal = seals(eye,t,wake);
    vec3 color = vec3(.024,.002,.014) + vec3(.49,.016,.026)*smoke*smoke;
    float alpha = max(dusk*.73,mask);
    color = mix(color,seal.rgb,seal.a);
    alpha = max(alpha,seal.a);

    // The closed crease rises as a single shape; only the lids move on opening.
    float creaseNoise = .024*(noise(vec2(x*16.0,1.0))-.5)*curve;
    float seam = -.082*curve+creaseNoise;
    float upper = mix(seam,.398*curve*(1.0-.28*x*x)+creaseNoise,Lids.y);
    float lower = mix(seam,-.307*curve*(1.0+.21*x*x)-creaseNoise,Lids.y);
    float d = max(y-upper,lower-y);
    float edge = abs(d);
    float aa = max(.001,fwidth(d)*.65);
    float inside = (1.0-smoothstep(-aa,aa,d))*span;
    float crease = edge+.134*(smoke-.5);
    float rim = exp(-15.0*max(0.0,crease))*span;
    float fold = exp(-65.0*abs(crease-.078))*span;
    color += vec3(.66,.012,.022)*rim + vec3(.5,.022,.026)*fold;
    alpha = max(alpha,rim);
    if (inside > 0.0) {
        vec3 globe = eyeball(eye,wake);
        globe *= (.39+.61*smoothstep(.0,.11,upper-y))*(.59+.41*smoothstep(.0,.045,edge));
        color = mix(color,globe,inside);
    }
    color += span*(vec3(.95,.057,.026)*exp(-65.0*edge)
              + vec3(.95,.43,.27)*(1.0-smoothstep(.001,.004+aa,edge)))*(.55+.82*smoke);
    float flare = exp(-53.0*abs(y-.02))*exp(-1.8*abs(x));
    color += flash*(vec3(1.7,.36,.12)*exp(-3.0*length(eye)) + vec3(4,3,2)*flare);
    float fade = 1.0-smoothstep(1.51,1.59,length(eye));
    fragColor = vec4(color,Lids.x*fade*clamp(alpha+flash*flare,0.0,1.0));
}
