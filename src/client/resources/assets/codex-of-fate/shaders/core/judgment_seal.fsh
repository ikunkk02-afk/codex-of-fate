#version 150

in vec2 uv;

uniform vec4 Phase; // charge in ticks, pupil contraction, ticks since strike (-1 pending), opacity
out vec4 fragColor;

const float TAU = 6.2831853;
const vec3 ruby = vec3(1.0,.036,.018);
const vec3 gold = vec3(1.0,.54,.13);
const vec3 ivory = vec3(1.0,.92,.65);

float line(float d, float w, float aa) {
    return (1.0-smoothstep(w*.4,w+aa,abs(d))) * min(1.0, 2.5*w/aa);
}

vec4 seal(vec2 p, float age) {
    float reveal = smoothstep(0.0,12.0,Phase.x);
    float focus = Phase.y;
    float hit = step(0.0,Phase.z);
    float burst = hit*(1.0-smoothstep(1.0,11.0,age));
    float t = Phase.x + age;
    float size = .48 + .52*reveal - .18*focus + .27*smoothstep(0.0,4.0,age);
    float r = length(p)/size;
    float aa = max(.001,fwidth(r)*.65);
    float turn = atan(p.y,p.x+.000001)/TAU;
    float spin = t*.0036 + .052*focus + .011*age;
    float a = turn+spin, b = turn-spin*1.4;
    float arc = abs(fract(a*24.0+.5)-.5);
    float mark = line(arc*.33+abs(r-.855)-.072,.009,aa);
    float tick = line(arc,.045,aa)*step(abs(r-.855),.067);
    vec3 glyph = vec3(mark,mark*.48,tick);
    float ring = line(r-.972,.012,aa)+line(r-.747,.009,aa)+line(r-.709,.006,aa);
    float band = 1.0-smoothstep(.111,.127+aa,abs(r-.858));
    float node = abs(fract(a*8.0+.5)-.5);
    float kite = node*.72+abs(r-.974);
    float points = line(kite-.092,.009,aa) + 1.0-smoothstep(.0,.055+aa,kite);
    float halo = exp(-15.0*abs(r-.955))+.5*exp(-20.0*abs(r-.72));
    float x = r*cos(TAU*b), y = r*sin(TAU*b);
    float q = .5*x, h = .8660254*abs(y);
    float d = min(abs(max(-x,q+h)-.342),abs(max(x,h-q)-.342));
    float star = line(d,.012,aa)+.45*line(d-.043,.005,aa);
    float tips = length(vec2(fract(b*6.0+.5)-.5,r-.674));
    float gems = exp(-23.0*tips);
    float inner = line(r-.307,.009,aa)+line(r-.273,.006,aa);
    float pulse = .5+.5*cos(.18*t);
    float aura = halo*.66 + .48*exp(-16.0*d) + .25*band;
    vec3 c = vec3(.10,.002,.016) + ruby*(aura+star+glyph.g+points*.8);
    c += gold*(ring+glyph.r*1.6+inner*.8) + ivory*(gems*2.5+points+glyph.b*1.7);
    c += (focus*.58+burst*1.2)*gold*(aura+star+.45*ring+glyph.r);
    c += burst*vec3(1.0,.26,.04)*exp(-1.9*r)*2.0;
    float alpha = .33*(1.0-smoothstep(.68,.99,r))+.54*band+.5*halo;
    alpha += ring+points+gems+star+glyph.r+inner+burst*exp(-r*r);
    c *= .88+.16*pulse+.20*smoothstep(74.0,78.0,t);
    // The shock front leaves the still rotating seal behind.
    float u = min(1.0,age/14.0);
    float wave = length(p)-(.42+1.59*u*(2.0-u));
    float rim = hit*(1.0-u)*(line(wave,.026,aa)+.5*line(wave+.084,.01,aa)+exp(-19.0*abs(wave)));
    c += vec3(1.6,.61,.17)*rim;
    alpha += rim;
    // Sweep the gold inlay inwards from the outermost points with the pupil.
    float lock = smoothstep(109.0,114.0,t)*(1.0-hit);
    float thread = line(r-1.055*(1.0-focus),.018,aa)*lock;
    c += ivory*thread*1.45;
    alpha += thread;
    return vec4(c,clamp(alpha,0.0,1.0)*reveal*(1.0-smoothstep(6.0,21.0,age)));
}

// A small echo of the celestial eye. The arcs part first, then the iris opens.
vec4 markEye(vec2 p) {
    float t = Phase.x, focus = Phase.y;
    float rise = smoothstep(70.0,78.0,t);
    float open = smoothstep(75.0,81.0,t);
    float r = length(p);
    float aa = max(.004,fwidth(r)*.68);
    float a = atan(p.y,p.x+.00001)/TAU;
    vec2 q = abs(p);
    float angle = a+.006*t+.085*focus;
    float arc = smoothstep(.16,.24,abs(sin(TAU*angle*2.0)));
    float wheel = line(r-.566,.017,aa)*arc + .7*line(r-.63,.009,aa)*step(.24,q.y);
    float studs = abs(fract(8.0*angle+.5)-.5)*.53+abs(r-.57);
    float jewels = 1.0-smoothstep(.032,.048+aa,studs);
    float crown = q.x*.73+abs(q.y-.72)*.52;
    float spikes = line(crown-.092,.014,aa) + 1.0-smoothstep(.016,.047+aa,crown);
    float span = 1.0-smoothstep(.67,.79,q.x);
    float lid = q.y-.314*open*(1.0-pow(q.x/.76,2.0));
    float outline = line(lid,.028,aa)*span;
    float inner = (1.0-smoothstep(-aa,aa,lid))*span;
    float pupil = q.x+.33*q.y-.103+.075*focus;
    float iris = (1.0-smoothstep(.215,.26+aa,r))*smoothstep(-aa,aa,pupil);
    float wing = max(0.0,1.0-q.x/1.24)*exp(-31.0*q.y);
    float glow = exp(-10.0*abs(lid))*span + .5*exp(-16.0*abs(r-.56));
    vec3 light = ruby*(.65*wheel+glow) + gold*(wheel+spikes);
    light = mix(light,vec3(.087,.001,.007)+mix(ruby,ivory,exp(-11.0*abs(pupil)))*iris,inner);
    light += ivory*(outline+1.6*jewels+wing*(1.0+focus)*step(.63,q.x));
    light += (gold+ivory*focus)*focus*exp(-5.0*r)*2.3;
    float alpha = clamp(inner+wheel+outline+spikes+jewels+.28*glow,0.0,1.0);
    return vec4(light,alpha)*rise*Phase.w;
}

// A point of white heat descends along a red thread and leaves a short afterimage.
vec4 lance(vec2 p) {
    float t = Phase.x, age = max(0.0,Phase.z);
    float head = 1.0-smoothstep(111.0,120.0,t);
    float fade = smoothstep(110.0,114.0,t)*(1.0-smoothstep(.0,3.0,age));
    float above = smoothstep(head-.04,head+.035,p.y)*(1.0-smoothstep(.70,1.0,p.y));
    float x = abs(p.x);
    float w = .018+.048*Phase.y;
    float blade = line(x,w,max(.003,fwidth(x)*.62));
    vec3 c = above*(ivory*blade+gold*.68*exp(-12.0*x)+ruby*.52*exp(-4.0*x));
    vec2 d = vec2(x,abs(p.y-head)*9.0);
    c += ivory*exp(-6.0*length(d)) + gold*exp(-2.4*x-28.0*d.y);
    return vec4(c*fade*Phase.w,0.0);
}

// The sword dissolves from the tip upwards, leaving a brief incandescent edge.
float burn(float age) {
    return -.12+1.24*smoothstep(8.0,17.0,age);
}

vec4 metal(vec2 p, float age) {
    float heat = p.x;
    // Keep the breaks anchored to the facets as the sword moves or the camera turns.
    float chips = abs(fract(3.4*heat+4.0*p.y)-.5)-.25;
    float flake = abs(fract(7.0*heat-9.0*p.y)-.5)-.25;
    float edge = p.y-burn(age)+.18*chips+.067*flake;
    if (edge < 0.0) discard;
    vec3 c = mix(vec3(.064,.003,.024),ruby,smoothstep(.055,.32,heat));
    c = mix(c,gold,smoothstep(.34,.72,heat));
    c = mix(c,ivory,smoothstep(.76,.97,heat));
    float glint = exp(-41.0*abs(p.y-.18*(age-4.0)));
    c += (ivory*glint*.84+gold*exp(-25.0*edge)*1.6);
    return vec4(c,1.0);
}

vec4 slash(vec2 p) {
    float across = p.x, along = p.y;
    float taper = smoothstep(.0,.23,along)*(1.0-smoothstep(.90,1.0,along));
    float edge = line(across+.48,.081,max(.01,fwidth(across)*.52));
    float body = 1.0-smoothstep(.0,.95,abs(across));
    float thread = line(across-.60,.025,max(.02,fwidth(across)*.4));
    vec3 c = ivory*edge*2.1+gold*(thread+.84*exp(-5.0*abs(across+.42)))+ruby*body*.67;
    return vec4(c*taper*Phase.w,.28*body*taper*Phase.w);
}

vec4 halo(vec2 p, float age) {
    float x = abs(p.x), y = p.y;
    float dist = abs(y-.634);
    float glow = smoothstep(-.06,.05,y-burn(age))*(1.0-smoothstep(.86,1.04,y));
    float body = exp(-4.8*x)*glow;
    float wings = exp(-13.0*dist-2.1*x)*glow;
    float flash = 1.0-smoothstep(3.0,8.5,age);
    float rays = exp(-110.0*dist-2.0*x)+exp(-64.0*x-9.0*dist);
    vec3 c = ruby*(.84*body+.65*wings)+gold*(.5*body+1.45*flash*rays);
    c += ivory*exp(-20.0*abs(y-burn(age))-6.0*x);
    return vec4(c*Phase.w*(1.0-smoothstep(.8,1.0,x)),0.0);
}

void main() {
    if (uv.x > 26.0) {
        fragColor = halo(uv-vec2(28,0),Phase.z);
    } else if (uv.x > 22.0) {
        fragColor = slash(uv-vec2(24,0));
    } else if (uv.x > 18.0) {
        fragColor = metal(uv-vec2(20,0),Phase.z);
    } else if (uv.x > 14.0) {
        fragColor = lance(uv-vec2(16,0));
    } else if (uv.x > 10.0) {
        fragColor = markEye(uv-vec2(12,0));
    } else if (uv.x > 3.0) {
        float heat = clamp(uv.x-7.0,0.0,1.2);
        vec3 color = mix(vec3(.48,.001,.018),ruby,smoothstep(.05,.48,heat));
        color = mix(color,gold,smoothstep(.46,.82,heat));
        color = mix(color,ivory,smoothstep(.78,1.07,heat));
        float alpha = uv.y*Phase.w;
        fragColor = vec4(color*alpha,0.0);
    } else {
        fragColor = seal(uv,max(0.0,Phase.z));
        fragColor.a *= Phase.w;
        fragColor.rgb *= fragColor.a;
    }
}
