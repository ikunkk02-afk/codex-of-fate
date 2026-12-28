#version 150
in vec2 uv;
in vec4 state;  // seed, distance into the cloud crown, fusion, opacity
uniform float SpiritTime;
out vec4 fragColor;

uniform sampler2D Sampler0;

vec4 soul(vec2 atlasUV, vec3 frost) {
    vec4 texel=texture(Sampler0,atlasUV);
    // Keep the vanilla dark sockets and hard, stair-stepped pixel edges.
    float intensity=max(texel.r,max(texel.g,texel.b));
    vec3 color=mix(texel.rgb,frost*intensity,.44);
    color=mix(color,vec3(1.,.97,.79),.52*smoothstep(.55,.96,texel.r));
    return vec4(color*texel.a,texel.a);
}
vec4 shroud(vec2 p, float phase, vec3 frost) {
    float u=p.y;
    float wind=sin(phase-9.0*u);
    float x=p.x+.14*u*wind;
    float side=abs(x);
    float edge=.59-.18*u+.095*wind;
    float core=1.0-smoothstep(.08,edge,side);
    float folds=.56+.44*cos(15.0*x+2.5*sin(u*10.0-phase));
    float lining=exp(-26.0*abs(side-edge));
    float tips=exp(-20.0*abs(side-.75-.12*wind))*(1.0-smoothstep(.16,.77,u));
    float fade=(1.0-smoothstep(.42,1.0,u))*(1.0-smoothstep(.72,1.0,side));
    vec3 light=frost*(.65*core+.59*lining+tips+folds*.54*core);
    light+=vec3(.42,.83,1.0)*exp(-7.0*u)*core;
    return vec4(light,.5*core+.29*lining+.21*tips)*fade;
}

void main() {
    float phase=state.r*6.2831853+SpiritTime*.19;
    vec3 ice=mix(vec3(.10,.60,1.0),vec3(.17,1.0,.84),state.r);
    vec3 frost=mix(ice,vec3(1.0,.68,.21),smoothstep(.46,.98,state.b));
    if (uv.x<2.0) {
        fragColor=soul(uv,frost);
    } else if (uv.x<6.0) {
        fragColor=shroud(uv-vec2(4,0),phase,frost)*(.48-.22*state.g);
    } else if (uv.x<9.5) {
        vec2 p=abs(uv-vec2(8,0));
        float spark=1.0-smoothstep(.15,.99,p.x+p.y);
        fragColor=vec4(frost*1.35,.52)*spark;
    } else {
        vec2 p=uv-vec2(11,0);
        float haze=1.0-smoothstep(.20,1.,length(p));
        fragColor=vec4(frost*.42,.23)*haze*haze*(1.-.45*state.g);
    }
    fragColor*=state.a;
}
