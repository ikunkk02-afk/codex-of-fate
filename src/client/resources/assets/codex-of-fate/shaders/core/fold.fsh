#version 150
#moj_import <codex_of_fate/wayfaring.glsl>
uniform sampler2D Sampler0;
uniform vec4 Time;   // seconds, aperture, tension, walk distance
uniform vec4 Impact; // ticks since rupture, distortion, flash, in fold
uniform vec3 Eye;
uniform vec4 Door;   // crossing, reverse face, closing, reserved
in vec3 point;
in vec2 uv;
in vec3 tint;
flat in int kind;
out vec4 fragColor;

float line(float d, float width) {
    float aa = clamp(fwidth(d)*.7,.0003,max(.004,width*1.5));
    return 1.-smoothstep(width-aa,width+aa,abs(d));
}

// A deep stellar field behind the masonry. The aurora is sampled on a distant
// cylinder, while the stars stay fixed when walking across the bridge.
vec3 firmament(vec3 ray, vec3 eye, float t) {
    float u = atan(ray.y, ray.x)/TAU;
    vec2 stars = vec2(u,asin(clamp(ray.z,-1.,1.))*.159);
    float pin = dust(stars*vec2(1.,251.),251.,164.) + .53*dust(stars*vec2(1.,529.),529.,79.);
    float glow = dust(stars*vec2(1.,129.),129.,110.);
    vec2 side = ray.xy/max(.001,length(ray.xy));
    float h = dot(eye.xy,side);
    float reach = sqrt(max(.1,81.-dot(eye.xy,eye.xy)+h*h))-h;
    vec2 wall = eye.xy+side*reach;
    float z = eye.z + 17.*asinh(reach*ray.z / max(.01,17.*length(ray.xy)));
    float y = wall.y;
    vec2 st = vec2(z*.093 + wall.x*.35, y*.18+wall.x*.042);
    float n = .53*noise(st+vec2(-.045*t,0.)) + .28*noise(st*2.16)
            + .13*noise(st*4.33) + .06*noise(st*9.24);
    float mist = noise(st*vec2(4.,12.) + n*2.5);
    vec3 sky = vec3(.009,.012,.048) + vec3(.047,.048,.16)*n;
    float fold = 2.44*sin(z*.24+wall.x*.25+.11*t) + 2.2*n;
    float delta = y - fold + .96;
    float curtain = exp(-abs(delta)*.59);
    float fibre = noise(vec2(3.9*z+1.1*y-.35*t,(y-.65*t)*.14));
    vec3 aurora = mix(vec3(.15,.075,.61),vec3(.016,.68,.79),smoothstep(-1.,2.,fold));
    sky += aurora * curtain * (.21+.77*n+.18*fibre) * (.56+.44*mist);
    sky += (aurora+.15)*exp(-abs(delta+.23*mist)*2.6) * (.04+.39*n*n);
    float haze = exp(-abs(y+3.8+2.*n+.071*z)*.43);
    sky += mix(vec3(.12,.08,.43),vec3(.49,.15,.6),n)*haze*(.25+.76*mist);
    float pole = smoothstep(.007,.26,length(ray.xy));
    sky = mix(vec3(.11,.11,.29),sky,pole);
    sky += (vec3(.84,.93,1.)*pin + vec3(1.,.83,.63)*glow*1.34)*pole;
    return sky;
}

vec4 bridge() {
    float x = abs(point.x), z = point.z;
    float t = Time.x;
    float cell = floor(z/.92);
    float gap = abs(fract(z/.92)-.5);
    float side = 1.74+.095*hash(vec2(cell,3.));
    if (x>side || gap>.493) discard;
    float joint = abs(x-1.19);
    float cut = min(joint, min(.5-gap,side-x));
    float seed = hash(vec2(cell,step(1.19,x)));
    vec2 s = point.xz;
    float mineral = noise(s*vec2(3.4,1.2)+seed*4.);
    float vein = abs(noise(s*vec2(7.,2.)+mineral)-.47);
    vec3 tile = mix(vec3(.018,.025,.092),vec3(.057,.103,.21),mineral);
    tile *= .72+.38*seed;
    vec3 ray = normalize(point-Eye);
    vec3 reflected = reflect(ray,vec3(0.,1.,0.));
    float incidence = 1.-abs(ray.y);
    vec3 mirror = firmament(reflected, vec3(Eye.x,-Eye.y-1.55,Eye.z),t);
    float sheen = pow(incidence,2.)*(.45+.53*mineral);
    tile += mirror*sheen;
    tile += vec3(.34,.43,.8)*exp(-vein*105.)*(.02+.12*mineral);
    tile *= .48+.52*smoothstep(.004,.023,cut);
    float pulse = pow(.5+.5*cos(z*1.71-t*2.55),4.);
    vec3 amber = vec3(1.,.68,.34);
    float rim = abs(x-1.66);
    tile += ICE*(.24+.47*pulse)*(.26*exp(-rim*9.)+line(rim,.012));
    tile += amber*(.42+.32*mineral)*(line(joint-.025,.006)+.72*line(rim-.045,.005));
    float rune = abs(fract(z/.46)-.5)*.42 + abs(x-1.42);
    tile += mix(IRIS,ICE,pulse)*(.49*line(rune-.125,.009)+.93*line(rune-.042,.012));
    float diamonds = abs(fract(z/1.84)-.5)*1.32 + x;
    tile += amber*(line(diamonds-.21,.008)+.58*line(diamonds-.29,.005))*(.25+.89*pulse);
    tile += (amber+.26)*exp(-diamonds*16.)*(.3+pulse);
    tile += ICE*.18*exp(-x*80.);
    // A warm column reflected below the sealed exit.
    float beam = abs(point.x-.12*(mineral-.5)) / max(.17,.31+.12*(Time.w-z));
    tile += amber*(.07+.17*mineral)*exp(-beam*2.6)*smoothstep(-2.,Time.w+1.,z);
    return vec4(tile,1.);
}

vec4 vault() {
    if (distance(Eye,point)<.85) discard;
    float x = fract(uv.x), y = uv.y;
    float bevel = min(min(x,1.-x),min(y,1.-y));
    float rise = .5+.5*sin(uv.x*.59+point.z*.7-Time.x*.64);
    vec3 stone = mix(vec3(.02,.028,.095),vec3(.087,.14,.24),tint.b);
    float marks = noise(uv*vec2(3.,7.)+point.z);
    float lit = .31+.52*tint.r+.42*rise;
    stone *= lit*(.75+.44*marks);
    vec3 brass = mix(vec3(.41,.17,.08),vec3(1.,.77,.37),rise);
    stone += brass*(.35*line(bevel-.04,.025) + .46*line(y-.84,.023))*(.25+tint.r);
    stone += mix(ICE,IRIS,.45-.38*rise)*(.16*exp(-abs(y-.18)*6.)+.84*line(y-.17,.027));
    float gem = abs(x-.5)+abs(y-.5);
    if (tint.g>.5) {
        stone += brass*(.28 + .87*line(gem-.36,.035)+.63*line(gem-.23,.023));
        stone += (vec3(1.,.71,.39)+.29)*exp(-gem*9.)*2.4;
    } else {
        float rune = abs(x-.5)+.71*abs(y-.49);
        stone += (ICE+.15)*(.13+.59*rise)*line(rune-.154,.021);
    }
    return vec4(mix(stone,vec3(.135,.15,.32),.49*smoothstep(8.,30.,abs(point.z-Eye.z))),1.);
}

vec4 seal() {
    // A fine, suspended orrery. TearHands catches its central line at the last step.
    vec2 p = point.xy-vec2(0.,1.55);
    float t = Time.x;
    float r = length(p), a = atan(p.y,p.x);
    float pulse = .86+.14*sin(2.1*t);
    float collapse = smoothstep(-5.,2.,Impact.x);
    float d = r+.22*collapse;
    vec3 sun = vec3(1.,.65,.25);
    vec3 haze = mix(IRIS,sun,.7);
    float wire = line(d-1.29,.008)+line(d-1.54,.011)+.43*line(d-1.61,.004);
    float arc = abs(fract((a-t*.09)*12./TAU)-.5);
    wire += 1.17*line(d-1.405,.017)*smoothstep(.14,.17,arc);
    float ticks = abs(fract((a+t*.045)*84./TAU)-.5);
    wire += line(ticks,.059)*step(abs(d-1.49),.053);
    float star = abs(p.x)+abs(p.y)*.47;
    float needle = abs(p.x) + max(0.,abs(p.y)-1.42);
    float kite = line(star-.31,.018)+.71*line(star-.42,.006);
    float flare = exp(-needle*7.)*1.21 + exp(-needle*99.)*1.56 + exp(-r*4.);
    vec3 light = (sun+.18)*wire*.75 + haze*exp(-abs(d-1.41)*5.)*.52;
    light += (sun+.16)*(kite+.22*exp(-star*3.)+flare)*pulse;
    light += vec3(1.,.84,.64)*exp(-abs(p.y)*31.)*exp(-abs(p.x)*2.)*.88;
    return vec4(light,.59*(1.-smoothstep(.85,1.5,r)))*(1.-collapse);
}

vec4 sill() {
    float d = length(uv);
    float shine = 1.-smoothstep(.62,1.,d);
    float linework = line(d-.68,.019) + .73*line(d-.77,.006);
    float glint = .56+.44*sin(atan(uv.y,uv.x)*8.-Time.x*3.);
    vec3 col = mix(ICE,GOLD,glint);
    vec3 stone = vec3(.028,.042,.137)+IRIS*.19*noise(uv*6.);
    float light = exp(-abs(d-.69)*12.)*.66+linework*.87;
    return vec4(stone*shine+col*light,.95*shine)*Door.x;
}

vec3 scene(vec2 offset) {
    vec2 texel = 1./vec2(textureSize(Sampler0,0));
    vec2 st = gl_FragCoord.xy*texel + offset * texel * vec2(textureSize(Sampler0,0).y);
    return texture(Sampler0,clamp(st,texel,1.-texel)).rgb;
}

// Fracture lines are straight on each facet, with abrupt changes in direction
// and a much finer second split. Key the offsets to the pane, not the screen.
float broken(float y) {
    float i = floor(y);
    return mix(hash(vec2(i,37)),hash(vec2(i+1.,37)),fract(y))-.5;
}

vec4 fracture() {
    if (Time.z <= .0001) discard;
    float t = Time.x, aperture = Time.y, strain = Time.z;
    float hit = Impact.x;
    float blast = smoothstep(-1.,.65,hit)*(1.-smoothstep(1.,13.,hit));
    float radius = .11 + 1.54*pow(strain,.64) + .36*Door.x;
    vec2 p = point.xy - vec2(0.,1.55);
    float h = abs(p.y+.048);
    float y = p.y+.015*sin(t*1.6+p.y*3.7);
    float spine = .147*y + .103*broken(y*3.6) + .052*broken(y*12.6);
    float side = sign(p.x - spine);
    float shape = max(0.,1.-h/radius);
    float jag = .183*broken(y*6.4+side*7.1) + .077*broken(y*17.+side)
              + .024*broken(y*76.) + .032*sin(y*13.+t*2.1+side);
    float width = (.798*pow(shape,.74) + jag*sqrt(shape) + .37*Door.x*sqrt(shape)) * aperture;
    float cut = abs(p.x-spine)-width;
    float d = length(vec2(abs(cut),max(0.,h-radius)));
    float edge = length(vec2(max(0.,cut),max(0.,h-radius)));
    float spread = .14 + strain*.88 + blast*.9;
    if (edge > spread+.4) discard;
    float open = (1.-smoothstep(-.006,.006,cut))*step(h,radius)*min(1.,aperture*24.);
    float depth = smoothstep(-.05,.38,aperture);
    float rim = pow(shape,.36);
    float plasma = noise(vec2(y*7.-t*1.38,side*3.3+cut*12.));
    float flare = noise(vec2(y*26.-t*3.5,cut*57.));
    float frost = smoothstep(-.6,.65,side*sin(.63*t+y*4.)+.3*side);
    vec3 hot = mix(vec3(1.,.46,.13),ICE,frost);
    vec3 color = vec3(0.);
    float opacity = 0.;
    if (open > 0.) {
        // Match the perspective, colour and spacing of the arches beyond the tear.
        vec2 pupil = vec2((p.x-.109*y),p.y-.032);
        vec2 cam = clamp(vec2(Eye.x, Eye.y-1.55),vec2(-1.5),vec2(1.5));
        vec3 ray = normalize(vec3(pupil-.31*cam,1.54));
        float r = length(ray.xy);
        vec3 throat = firmament(ray,vec3(cam*.8,0.),t);
        float angle = atan(ray.y,ray.x);
        float tick = abs(fract(angle*48./TAU+t*.072)-.5);
        vec3 warm = vec3(1.,.67,.32);
        if (Impact.w > .5 && Door.y < .5) {
            // The outbound opening gives way to daybreak.
            float horizon = abs(ray.y-.05*ray.x);
            throat = mix(vec3(.26,.14,.43),vec3(.12,.52,.89),.5+.5*ray.y);
            float vapour = noise(ray.xy*6.+vec2(-t*.12,0.));
            throat += warm*(.98*exp(-r*5.)+.49*exp(-horizon*13.)+.23*vapour);
            throat += warm*.46*line(r-.18,.003);
        } else {
            float z = 2.8/max(.09,r);
            float arch = abs(fract(z/3.55+.15)-.5);
            float ring = exp(-arch*69.)+.28*exp(-arch*13.);
            vec3 arc = mix(ICE,GOLD,smoothstep(.24,.49,tick));
            throat += arc*ring*(.34+.72*tick)*smoothstep(.09,.21,r);
            throat += warm*(.65*exp(-r*6.)+exp(-abs(ray.x)*61.)*exp(-abs(ray.y)*18.));
        }
        throat += (GOLD+.14)*.36*exp(-abs(ray.y-.138*ray.x)*82.)*exp(-r*3.);
        throat *= .65 + .35*smoothstep(0.,.32,d);
        color = mix(vec3(.009,.012,.044),throat,depth)*open;
        opacity = open;
    }
    if (Impact.w < .5 && Door.y < .5 && open < 1.) {
        // Fan of splinters: stress originates at the grip and fans out beyond the slit.
        vec2 f = vec2(abs(p.x-.14*y),p.y*.91+.038);
        float r = length(f);
        float run = max(0.,r-.64*aperture);
        float shock = exp(-abs(r-.23-.213*max(hit,0.))*26.)*blast;
        float theta = atan(f.y,max(.0001,f.x));
        float wedge = 5.97*theta+side*10.27+.79*sin(4.6*theta+side)
                    + broken(r*5.2+side*5.)*.38 + .12*broken(18.*r);
        float branch = hash(vec2(floor(wedge),side));
        float slice = abs(fract(wedge)-.5) * max(.02,r)*.138;
        float arch = 3.43*r+1.45*branch+.64*fract(wedge)+.21*broken(theta*13.);
        float chip = abs(fract(arch)-.5)*.29;
        float fault = min(slice,chip);
        float coverage = 1.-smoothstep(.13,spread+.23,edge);
        float onset = 1.-smoothstep(.04,spread*(.44+.77*branch),run);
        float stress = onset*strain*coverage;
        float split = line(slice,.0019+.0013*blast)+.74*line(chip,.0023);
        vec2 cell = vec2(branch, floor(arch));
        vec2 normal = vec2(hash(cell),hash(cell+8.6))-.5;
        float mirror = .45+.55*hash(cell+17.);
        vec2 bend = normal*stress*(.08+.12*blast) + vec2(side,0.)*
                   (.071*exp(-edge*6.)+.066*shock) * strain;
        vec3 image = scene(bend*Impact.y);
        float shade = coverage*(.23+.54*mirror)*strain;
        image = mix(image,vec3(.009,.016,.062),shade);
        image += mix(IRIS,ICE,mirror)*stress*(.22*mirror+.22*exp(-fault*88.));
        image += hot*shock*.26*Impact.z;
        image *= 1.-.59*line(fault-.006,.0023)*stress;
        image += (.53+.86*mirror)*(hot+.44)*split*stress*(.49+.76*blast);
        image += vec3(.45,.72,1.)*pow(max(0.,mirror),8.)*stress*blast;
        float mask = (1.-open)*min(1.,2.*coverage + shock);
        color += image*mask;
        opacity += mask;
    }
    // Layers of torn luminous fibres bracketing a razor-thin white core.
    float halo = exp(-d*9.) + .27*exp(-d*3.3);
    float core = exp(-d*(95.-41.*plasma));
    float lip = abs(cut-.021-.103*plasma*plasma-.014*flare);
    float thread = line(lip,.0036) + .45*line(lip-.073*flare,.0027);
    float streaming = exp(-abs(cut+.048+.088*flare)*56.)*.49;
    vec3 glow = (mix(IRIS,ICE,.34)*.29+hot*.26)*halo;
    glow += hot*(.38+plasma*1.32)*exp(-d*35.) + vec3(1.38,1.49,1.53)*core;
    glow += (hot+.14)*(thread+streaming)*(.45+plasma)*rim;
    glow += (hot+.12)*exp(-abs(p.y-.094*side)*65.)*exp(-edge*3.6)*(.68+.48*blast)*(1.-open);
    color += glow * smoothstep(0.,.15,strain) * (.76+.38*flare+.3*blast*Impact.z);
    return vec4(color,opacity)*(1.-Door.z*Door.z);
}

vec4 shard() {
    float edge = min(1.-uv.x-abs(uv.y),min(uv.x,abs(uv.y)));
    float rim = 1.-smoothstep(.009,.032,edge);
    float facet = step(.0,uv.y);
    float reflection = mix(.76-.64*tint.r, tint.r, facet);
    float glint = pow(reflection,9.);
    vec3 light = mix(ICE,GOLD,tint.b);
    vec2 offset = (tint.xy-.5)*.26*(facet-.5)+.033*uv;
    vec3 reflected = Impact.w > .5 ? mix(IRIS,ICE,reflection) : scene(offset*Impact.y);
    vec3 silver = vec3(.52,.78,1.)*dot(reflected,vec3(.24,.63,.13));
    vec3 crystal = mix(vec3(.009,.012,.049),mix(silver,reflected,.28),.18+.51*reflection);
    crystal *= (.35+.63*facet) * (.65+.43*uv.x);
    crystal += light*(.42*glint+.04);
    crystal += (light+.34)*rim*(.26+.61*reflection);
    float shine = abs(uv.x+.19*uv.y+reflection*1.5-1.23);
    crystal += (light+.21)*(.6*exp(-shine*85.)+.19*exp(-shine*12.));
    return vec4(crystal,.91);
}

void main() {
    if (kind==1) {
        vec3 eye = vec3(Eye.x, Eye.y-1.54, Eye.z);
        fragColor = vec4(firmament(normalize(point-Eye),eye,Time.x),1.);
    } else if (kind==2) fragColor = bridge();
    else if (kind==4) fragColor = fracture();
    else if (kind==5) {
        float d = abs(uv.x)+abs(uv.y-.14);
        float glyph = line(d-.38,.05) + .87*line(d-.64,.025);
        vec3 rgb = ICE*(.45*exp(-4.*d)+glyph)+GOLD*line(uv.x,.038)*step(uv.y,-.52);
        fragColor = vec4(rgb,.45*(1.-smoothstep(.51,.65,d)));
    } else if (kind==6) {
        fragColor = vec4(tint*pow(1.-min(1.,length(uv)),2.)*1.6,0.);
    } else if (kind==7) fragColor = shard();
    else if (kind==8) fragColor = vault();
    else if (kind==9) {
        float k = smoothstep(0.,.1,uv.y)*(1.-smoothstep(.67,1.,uv.y));
        fragColor = vec4(mix(IRIS,ICE,.56)*k*.36*exp(-abs(uv.y-.67)*6.),0.);
    } else if (kind==10) fragColor = seal();
    else if (kind==11) fragColor = sill();
    else if (kind==13) {
        float width = abs(uv.y);
        float light = exp(-width*13.)+.24*exp(-width*3.);
        fragColor = vec4((tint+.19)*light*(1.-smoothstep(.87,1.,uv.x)),0.);
    } else {
        float r = length(uv*vec2(1.,1.4));
        float core = exp(-abs(uv.x)*52.)*exp(-abs(uv.y)*5.);
        float halo = exp(-r*5.)*(1.-smoothstep(.61,1.,r));
        float gem = abs(uv.x)+abs(uv.y)*.65;
        fragColor = vec4(tint*(halo*.85+core+.49*line(gem-.23,.007)),0.);
    }
}
