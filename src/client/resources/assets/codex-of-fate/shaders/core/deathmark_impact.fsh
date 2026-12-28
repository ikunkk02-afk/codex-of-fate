#version 150
uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform float DepthLimit;
uniform vec4 Focus; // impact position, texel size
uniform vec4 Phase; // time in 110 ms units, intensity, projected cut direction
in vec2 uv;
out vec4 fragColor;

const float TAU = 6.283185307;
float inkHash(float n) {
    n = fract(n*.1031);
    n *= n+33.33;
    return fract(n*(n+n));
}
vec3 scene(vec2 p) { return texture(Sampler0,clamp(p,Focus.zw,1.0-Focus.zw)).rgb; }
float gray(vec2 p) { return dot(scene(p),vec3(.299,.587,.114)); }

// Clusters of tapered speed lines. The pattern is fixed within each impact print.
float streaks(float a, float r, float count, float seed, float travel) {
    float group = a*count+seed;
    float id = floor(group);
    float size = inkHash(id+seed);
    float start = .09+.49*size*size+travel*(.4+size);
    float along = (r-start)/(.15+.91*inkHash(id+93.1));
    float across = abs(fract(group)-.22-.56*inkHash(id+4.7));
    float width = (.025+.20*pow(inkHash(id+3.3),3.0))*smoothstep(.0,.35,along)*(1.0-smoothstep(.62,1.0,along));
    float aa = clamp(.45*fwidth(group),.008,.12);
    return (1.0-smoothstep(width,width+aa,across))*smoothstep(.0,.018,width);
}

// Dark ink retains the victim and the book in the held frame. Edge contrast also
// picks up the Warden's ribs against a dark background.
float printScene(vec2 q, float r) {
    vec2 dx = vec2(2.1*Focus.z,0), dy = vec2(0,2.1*Focus.w);
    float l = gray(q-dx), h = gray(q+dx), u = gray(q+dy), d = gray(q-dy);
    float v = gray(q);
    float relief = v-.25*(l+h+u+d);
    float outline = smoothstep(.12,.52,length(vec2(l-h,u-d)));
    float tone = smoothstep(.13,.33,v+.8*relief);
    float nearInk = 1.0-step(DepthLimit, texture(Sampler1,clamp(q,Focus.zw,1.0-Focus.zw)).r);
    float subject = nearInk*(1.0-smoothstep(.25,.55,r));
    float background = .88+.10*tone-.47*outline;
    float silhouette = .015+.32*tone+.48*outline;
    return mix(background,silhouette,subject);
}

void main() {
    float t = Phase.x;
    bool light = t < .44;
    float tail = max(0.0,t-1.0);
    float force = 1.0-smoothstep(0.0,2.0,tail);
    vec2 aspect = vec2(Focus.w/Focus.z,1.0);
    vec2 delta = uv-Focus.xy;
    vec2 p = delta*aspect;
    vec2 blade = Phase.zw, normal = vec2(-blade.y,blade.x);
    float x = dot(p,blade), y = dot(p,normal);
    float a = atan(y,x+.000001)/TAU+.5;
    float r = length(p);

    // The image parts in opposite directions along the cut for the second print.
    float recoil = light ? .36 : exp(-tail*2.5);
    float wave = .14+.67*tail;
    float rim = r-wave*(1.0+.035*sin(41.0*TAU*a)+.026*sin(17.0*TAU*a));
    float ring = exp(-abs(rim)*96.0);
    vec2 shift = (blade*.024+normal*.007)*sign(y)*recoil;
    vec2 q = uv-delta*(.112*recoil+.023*ring*force*step(1.0,t))-shift/aspect;
    vec3 original = scene(uv);

    float rays = max(streaks(a,r,63.0,light ? 8.0 : 15.0,tail*.41),
                     streaks(a,r,171.0,31.0,tail*.57)*.77)*smoothstep(.07,.25,r);
    float angle = floor(a*69.0);
    float point = max(.0,1.0-abs(fract(a*69.0)-.5)*2.0);
    float burst = 1.0-smoothstep(.0,.005,r-.017-.16*pow(inkHash(angle+6.2),3.0)*point);
    float span = max(.0,1.0-abs(x)*1.05);
    float width = (.003+.018*span*span)*(light ? .51 : 1.0);
    float edge = 1.0-smoothstep(width,width+.0017,abs(y));
    float brush = abs(y+.026*span+.011*x);
    float splinter = (1.0-smoothstep(.001,.0035,brush))*smoothstep(.0,.18,span);
    float bloom = exp(-abs(y)*97.0)*exp(-abs(x)*2.7);
    vec3 color;
    if (t < 1.0) {
        float paper = printScene(q,r);
        float shock = smoothstep(.34,.9,ring)*smoothstep(-.8,.66,sin(11.0*a*TAU));
        float strokes = max(rays,shock);
        paper = mix(paper,1.0-paper,strokes);
        // Paint a narrow contrasting keyline around the blade on either background.
        float margin = 1.0-smoothstep(width+.003,width+.006,abs(y));
        paper = mix(paper,1.0,margin);
        paper *= 1.0-max(max(edge,splinter),burst);
        color = vec3(.014+.95*(light ? paper : 1.0-paper));
    } else {
        // Release the hold into the live, already separating model and its red-gold trail.
        float after = exp(-tail*4.3);
        color = scene(q);
        color *= 1.0-.24*force*smoothstep(.24,1.0,r);
        color += vec3(1.0,.085,.025)*(bloom*1.1+.25*rays)*after;
        color += vec3(1.0,.72,.31)*(.39*ring*force+.82*(edge+burst)*after);
    }
    fragColor = vec4(mix(original,color,Phase.y*force),1.0);
}
