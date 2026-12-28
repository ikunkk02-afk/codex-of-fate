#version 150
in vec3 ray;
uniform vec4 Storm; // ticks, gathering, parting, lightning
out vec4 fragColor;

float hash(vec2 p) {
    vec3 n=fract(p.xyx*vec3(.1031,.1030,.0973));
    n+=dot(n,n.yzx+33.33);
    return fract((n.x+n.y)*n.z);
}

float noise(vec2 p) {
    vec2 i=floor(p), f=fract(p);
    f=f*f*(3.0-2.0*f);
    return mix(mix(hash(i),hash(i+vec2(1,0)),f.x),
               mix(hash(i+vec2(0,1)),hash(i+vec2(1,1)),f.x),f.y);
}

const mat2 warp=mat2(1.73,1.12,-1.12,1.73);

float bank(vec2 p) {
    float n=.51*noise(p);
    p=warp*p+3.7;
    n+=.27*noise(p);
    p=warp*p-4.6;
    n+=.145*noise(p);
    return n+.075*noise(warp*p);
}

// Piecewise linear displacement keeps the lightning angular even at 4K.
// A channel stays fixed while the charge travels through it.
float jag(float x) {
    float i=floor(x);
    vec2 a=fract(vec2(i,i+1.0)*.1031);
    a*=a+33.33;
    a*=a+a;
    a=fract(a);
    return mix(a.x,a.y,fract(x))-.5;
}

vec3 discharge(vec2 p,float r,float mass,float ridge,float px) {
    float event=floor((Storm.x-54.0)/32.0);
    float age=Storm.x-54.0-event*32.0;
    if (event<0.0 || age>=23.0 || r<.13 || r>1.05) return vec3(0);
    // Two leaders travel around opposite sides of the funnel. A different
    // part of the sky conducts each time, independent of the camera.
    float a=atan(p.y,p.x)+event*2.397-.37;
    float arc=mod(a,3.141593);
    float seed=event*19.7+floor(a/3.141593)*5.73;
    float along=mix(arc,3.141593-arc,mod(event,2.0));
    float arrival=age-along*3.65;
    float gate=smoothstep(0.0,.18,arc)*(1.0-smoothstep(2.65,3.14,arc));
    gate*=smoothstep(-1.3,.8,arrival)*(1.0-smoothstep(2.0,11.0,arrival));
    if (gate<=0.0) return vec3(0);

    float s=along+seed;
    float wire=.40+.10*along+.20*jag(4.7*s)+.075*jag(17.3*s)
              +.029*jag(53.0*s)+.010*jag(141.0*s);
    float delta=r-wire;
    float fork=fract(2.35*along);
    float split=sign(jag(floor(2.35*along)+seed));
    float branch=delta-split*fork*(.19+.09*jag(25.0*s));
    float width=max(.0013,.78*px);
    float filament=1.0-smoothstep(.25*width,1.85*width,abs(delta));
    filament+=.62*(1.0-smoothstep(.0,1.32*width,abs(branch)))*(1.0-fork);
    // Dense foreground clouds hide parts of the channel. The soft red
    // scatter is wider and lingers behind the head of the discharge.
    float veil=1.0-smoothstep(.52,.75,mass);
    float scatter=exp(-13.0*abs(delta))*(.31+.36*ridge+.33*veil);
    float glow=exp(-99.0*abs(delta))+.31*exp(-84.0*abs(branch))*(1.0-fork);
    vec3 bolt=vec3(1.1,.57,.38)*filament+vec3(.95,.105,.046)*glow;
    float front=1.0-smoothstep(.8,5.4,arrival);
    return gate*(vec3(.54,.038,.059)*scatter+bolt*veil*(.24+.76*front));
}

void main() {
    vec3 d=normalize(ray);
    float altitude=.8907*d.y-.4546*d.z;
    vec2 p=d.xy*sqrt(2.0/max(.005,1.0-d.z));
    float px=max(length(dFdx(p)),length(dFdy(p)));
    if (altitude<-.3) discard;
    float r=length(p), t=Storm.x*.05, gather=Storm.y, part=Storm.z;
    float awake=smoothstep(214.0,279.0,Storm.x);
    float radius=mix(1.19,-.34,gather)+part*1.30;
    if (r<radius-.40) discard;

    // Slower distant ridges filter the light behind a faster, turbulent
    // ceiling. Broad spiral arms remain legible from a low angle.
    float angle=t*.177+2.35*r-.86*part;
    vec2 q=mat2(cos(angle),sin(angle),-sin(angle),cos(angle))*p;
    vec2 wind=vec2(.082,-.052)*t;
    vec2 eddy=vec2(noise(3.45*q+wind),noise(3.45*q-wind+19.0))-.5;
    float arms=2.0*q.x*q.y/max(.035,r*r);
    vec2 curl=q*(3.45+2.15*gather-1.25*part)+eddy*1.37;
    float farCloud=bank(2.55*p+.72*eddy-wind);
    float mass=bank(curl+wind)+.075*arms;
    float ridge=1.0-abs(2.0*noise(6.3*curl+.52*wind)-1.0);
    float front=r-radius+.30*(mass-.5)+.21*(farCloud-.5)+.029*(ridge-.5);
    float cover=smoothstep(-.13,.079,front);
    float alpha=cover*smoothstep(.0,.25,gather)*(1.0-smoothstep(480.0,555.0,Storm.x));
    alpha*=smoothstep(-.29,-.05,altitude);

    // Warm transmitted light in the gaps, blue-black cloud tops and a
    // narrow line of light tracing the overlapping billows.
    float veil=smoothstep(.34,.68,mass);
    float shelf=1.0-smoothstep(.0,.14,abs(mass-.49));
    float swell=.5+.5*cos(18.0*r+1.1*t+8.0*farCloud+3.0*mass);
    float light=smoothstep(.24,.82,farCloud+.10*arms+.1*swell);
    vec3 high=mix(vec3(.052,.037,.095),vec3(.30,.101,.143),light);
    vec3 low=mix(vec3(.085,.046,.092),vec3(.020,.012,.044),veil);
    vec3 color=mix(high,low,veil);
    color+=vec3(.67,.089,.086)*(.34+.5*awake)*light*(.52+.48*swell)*(1.0-veil);
    color+=vec3(.29,.081,.077)*shelf*(.26+.74*ridge)*(.22+.78*light);
    color+=vec3(.19,.035,.064)*exp(-6.0*abs(altitude))*(.56+.44*farCloud);

    // The opening moves out through the banks, not across the iris.
    // Only the exposed edge receives the bright amber counterlight.
    float opening=4.0*part*(1.0-part);
    float rim=exp(-9.0*abs(front))*(.50+.50*ridge);
    color+=mix(vec3(.35,.17,.23),vec3(.92,.085,.061),awake)*rim;
    color+=vec3(1.18,.37,.12)*awake*exp(-29.0*abs(front+.025))*(.56+.63*opening);
    color+=vec3(.79,.11,.046)*opening*exp(-5.4*abs(front))*(.30+.70*shelf);
    if (Storm.w>0.0) {
        float lastStrike=1.0-smoothstep(42.0,50.0,Storm.x);
        color+=Storm.w*(discharge(p,r,mass,ridge,px)+lastStrike*vec3(.58,.12,.13)*light);
    }
    fragColor=vec4(color,alpha);
}
