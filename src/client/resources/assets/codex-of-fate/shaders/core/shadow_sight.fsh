#version 150
#moj_import <codex_of_fate/wayfaring.glsl>
uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform mat4 Inverse;
uniform vec3 Eye;
uniform vec2 Anchor;
uniform vec4 Flow;    // spring offset and velocity on the ground (world XZ)
uniform vec4 Bearing; // trailing heading, signed yaw and pitch lag
uniform vec4 Phase; // immersion, ticks elapsed, motion, pulse strength
uniform vec4 Focus;
in vec2 uv;
out vec4 fragColor;

float lip(vec2 delta, float z) {
    return smoothstep(.006,.135,(texture(Sampler1,uv+delta).r-z)/max(.00015,1.-z));
}

void main() {
    vec3 src = texture(Sampler0,uv).rgb;
    float z = texture(Sampler1,uv).r;
    vec4 q = Inverse*vec4(uv*2.-1.,z*2.-1.,1.);
    vec3 local = q.xyz/max(.00001,q.w) + Eye;
    float dist = length(local);
    float age = Phase.y;
    float time = age*.05*Phase.z;
    float luma = dot(src,vec3(.264,.631,.105));
    // Cool moonlit penumbra. Retain the texture of everything underfoot, including dark caves.
    vec3 cold = mix(vec3(.024,.018,.080), vec3(.28,.39,.62),luma);
    cold += vec3(.39,.56,.45)*smoothstep(.55,1.,luma);
    vec3 color = mix(cold,src*vec3(.64,.82,.96),.34);
    vec3 direction = normalize(local-Eye);
    float sky = smoothstep(24.,61.,dist);
    float horizon = exp(-abs(direction.y)*6.);
    vec3 haze = vec3(.093,.074,.214) + vec3(.026,.092,.14)*horizon;
    color = mix(color,haze+.13*src,.83*smoothstep(7.,31.,dist));
    if (sky > 0.) {
        vec2 skyDir = vec2(atan(direction.z,direction.x)/TAU,direction.y);
        float stars = dust(skyDir*vec2(1.,57.),277.,137.);
        float air = noise(direction.xz*6.+vec2(time*.04,direction.y*3.));
        color += sky*(vec3(.054,.048,.149)*air*air+.57*stars)*(1.-horizon);
    }
    if (z < .999999 && dist < 34.) {
        vec2 texel = Focus.zw*1.4;
        float light = max(lip(texel*vec2(1.,0.),z),lip(texel*vec2(0.,1.),z));
        // These wave fronts travel in blocks over the actual depth surface, up pillars and over stairs.
        vec2 terrain = local.xz + Anchor;
        float mist = noise(terrain*.57+local.y*.8+vec2(time*.15,0.));
        float reach = min(age,200.-age)*.98;
        float ring = exp(-abs(dist-reach-.5*mist)*1.74)*Phase.w;
        vec3 moon = mix(vec3(.31,.21,.78),vec3(.32,.92,.93),mist);
        color += moon * ((.12+.27*mist)*light + ring*(.22+.48*light))*(1.-smoothstep(9.,24.,dist));
        float low = 1.-smoothstep(.06,.62,abs(local.y));
        color += moon*.073*low*mist*(1.-smoothstep(3.,15.,dist));
        if (dist < 5.8 && low > 0.) {
            // The ink gathers behind the feet then surges forward under braking.
            // Shear the surface around the lagging heading, even when turning in place.
            vec2 v = Flow.zw;
            float speed = min(1.,length(v));
            vec2 wake = local.xz - Flow.xy*.78;
            vec2 axis = v/max(.001,length(v));
            wake -= axis*min(.0,dot(wake,axis))*.37*speed;
            vec2 f = Bearing.xy, right = vec2(-f.y,f.x);
            float yaw = Bearing.z, nod = Bearing.w;
            vec2 p = vec2(dot(wake,right),dot(wake,f));
            p.x += yaw*(.43+.32*p.y);
            p.y -= .18*nod+.2*yaw*p.x;
            float r = length(p);
            vec2 n = p / max(.01,r);
            vec2 curl = n*2.65 + vec2(time*.56,-time*.43) + vec2(yaw,nod)*.55;
            float warp = noise(curl + r*.92);
            float lace = noise(terrain*5. + warp*2. + time*.4);
            float d = r + .57*(warp-.5) + .13*(lace-.5) + .21*(mist-.5);
            float edge = .93+.46*Phase.x + .08*sin(time*3.7)
                    + .24*(n.y*n.y-.35) + .29*yaw*n.x + .09*speed;
            float pool = low*(1.-smoothstep(edge-.42, edge+.28,d));
            float swirls = noise(n*4.2+vec2(d*1.75-time*.43+yaw,warp+d+speed));
            float filament = abs(.45 - noise(n*8.5 + vec2(3.1*r-.76*time,swirls*2.7)));
            vec3 ink = vec3(.013,.008,.049) + vec3(.075,.035,.178)*warp*lace;
            ink += vec3(.14,.059,.32)*swirls*swirls*(.49+.7*exp(-filament*33.));
            float slip = abs(noise(vec2(p.x*4.+swirls+1.5*yaw,p.y*1.2+time*1.54)+terrain*.41)-.45);
            ink += moon*(.045+.18*speed+.24*abs(yaw))*exp(-slip*30.)*swirls;
            color = mix(color,ink,.92*pool);
            float ripple = abs(d-edge+.11*sin(6.*d-time*4.+warp*3.));
            float thread = exp(-ripple*52.) + .26*exp(-ripple*11.);
            float hair = abs(d-edge-.24*warp-.07*cos(8.*r+time*4.)+.23*lace);
            color += mix(vec3(.38,.16,.77),moon,warp)*low*(.19+.76*lace)*
                     (.53*thread+.3*exp(-hair*78.)+.15*exp(-abs(d-edge)*3.))*(1.+.6*abs(yaw)+.25*speed);
        }
    }
    fragColor = vec4(mix(src,color,Phase.x),1.);
}
