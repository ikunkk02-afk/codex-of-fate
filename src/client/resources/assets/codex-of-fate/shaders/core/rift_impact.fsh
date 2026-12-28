#version 150
uniform sampler2D Sampler0;
uniform vec4 Phase; // elapsed ticks, strength, monochrome enabled, Judgment
uniform vec4 Focus; // projected impact, texel size
in vec2 uv;
out vec4 fragColor;

const float TAU = 6.2831853;
float hash(float x) {
    x = fract(x*.1031);
    x *= x+33.33;
    return fract(x*(x+x));
}

float luma(vec3 c) { return dot(c,vec3(.299,.587,.114)); }
vec3 scene(vec2 p) { return texture(Sampler0,clamp(p,Focus.zw,1.0-Focus.zw)).rgb; }
float gray(vec2 p) { return luma(scene(p)); }

// Irregular tapered brush marks, grouped into long blades and fine splinters.
float brush(float angle, float r, float count, float offset, float speed) {
    float a = angle*count+offset;
    float id = floor(a);
    float n = hash(id+offset);
    float length = .15+.74*hash(id+57.4);
    float start = .065+.43*n*n+speed*(.32+n);
    float u = (r-start)/length;
    float side = abs(fract(a)-.24-.52*hash(id+9.7));
    float width = (.022+.19*pow(hash(id+3.1),3.0))*smoothstep(0.0,.5,u)*(1.0-smoothstep(.58,1.0,u));
    float aa = clamp(.45*fwidth(a),.012,.16);
    return (1.0-smoothstep(width,width+aa,side))*smoothstep(.0,.025,width);
}

// A split rim that refracts the world as it travels across it.
float fault(float u) {
    float i = floor(u);
    return mix(hash(i),hash(i+1.0),fract(u))-.5;
}

void main() {
    float t = Phase.x;
    float eye = Phase.w;
    float force = 1.0-smoothstep(1.2,10.8,t);
    vec2 d = uv-Focus.xy;
    vec2 p = d*vec2(Focus.w/Focus.z,1.0);
    float r = length(p);
    float a = atan(p.y,p.x+.000001)/TAU+.5;
    float fracture = .09*fault(a*37.0)+.032*fault(a*157.0)+.016*fault(a*350.0);
    float front = .065+.165*t;
    float dist = r-front*(1.0+fracture*1.75);
    float pulse = exp(-34.0*abs(dist));
    float rim = pulse+.4*exp(-115.0*abs(dist+.046+fracture));
    float snap = .093*exp(-t*.74)+.072*exp(-abs(t-3.55)*.6);
    // A short kick, then a second recoil on the return to colour. Rotate the
    // scene about its centre, leaving the crosshair and player aim untouched.
    float shake = force*(.45+.55*exp(-t*.8)+.64*exp(-abs(t-3.6)*.94));
    float roll = .021*shake*sin(t*1.94+.8);
    vec2 shift = shake*vec2(.012*sin(t*2.32+.5)+.005*cos(t*3.1),
                            .019*cos(t*2.05)+.007*sin(t*3.53));
    vec2 aspect = vec2(Focus.w/Focus.z,1.0);
    vec2 rotated = mat2(cos(roll),sin(roll),-sin(roll),cos(roll))*((uv-.5)*aspect);
    vec2 q = .5+(rotated/aspect+shift)*(1.0-.076*shake);
    q -= d*(snap+force*.046*pulse);

    // Judgment's vertical pupil splits the horizontal flare. Earthrend fractures outward.
    vec2 axis = abs(p);
    float slit = exp(-axis.x*165.0-3.6*axis.y)+exp(-axis.y*250.0-2.7*axis.x);
    float star = slit*eye+exp(-r*14.0);
    float vignette = smoothstep(.48,1.1,length((uv-.5)*vec2(1.6,1.25)));
    vec3 original = scene(uv);
    vec3 c = scene(q);

    if (t < 3.6 && Phase.z > .5) {
        float rebound = max(0.0,t-2.0);
        float blades = brush(a,r,65.0,7.2,rebound*.095);
        float sparks = brush(a,r,223.0,22.8,rebound*.13);
        float rays = max(blades,sparks*.87);
        float burst = max(star,blades*(1.0-smoothstep(.1,.74,r)));
        // Local contrast preserves iris filaments and debris against the dark sky.
        vec2 dx = vec2(Focus.z*2.1,0), dy = vec2(0,Focus.w*2.1);
        float left = gray(q-dx), right = gray(q+dx), above = gray(q+dy), below = gray(q-dy);
        float center = luma(c);
        float detail = center-.25*(left+right+above+below);
        float contour = smoothstep(.12,.58,length(vec2(left-right,above-below)));
        float level = center+detail*1.7+.055*eye-.19*vignette;
        float printTone = sin((gl_FragCoord.x+gl_FragCoord.y)*1.18)*sin((gl_FragCoord.x-gl_FragCoord.y)*1.18);
        float bw = smoothstep(.305,.42,level+.043*printTone);
        float cuts = max(contour*.83,max(rays,smoothstep(.4,.95,rim)));
        bw = mix(bw,1.0-bw,cuts);
        bw = mix(bw,1.0,clamp(burst*1.5,0.0,1.0));
        if (t < 1.35) bw = 1.0-bw;
        c = mix(vec3(.009+.98*bw),c,smoothstep(2.85,3.6,t));
    } else {
        vec3 fire = mix(vec3(1.0,.54,.16),vec3(1.0,.125,.035),eye);
        c *= 1.0-.32*vignette*force;
        c += force*fire*(.18*rim+1.1*star);
    }
    fragColor = vec4(mix(original,c,Phase.y),1.0);
}
