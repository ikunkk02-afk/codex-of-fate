#version 150
uniform sampler2D Sampler0;
uniform float Stage;
uniform vec3 Light; // projected light source and scattering strength
uniform vec3 Lens; // envelope, impact, transition from blood to gold
in vec2 uv;
out vec4 fragColor;

// Threshold before downsampling. This preserves fine distant inscriptions
// while leaving snow, clouds and the pale stone of the altar mostly unlit.
vec3 highlights(vec2 texel) {
    vec3 sum = vec3(0);
    for (int y = 0; y < 4; ++y) {
        for (int x = 0; x < 4; ++x) {
            vec3 c = texture(Sampler0, uv + (vec2(x,y)-1.5)*texel).rgb;
            float hot = smoothstep(.62,.99,c.r);
            float warm = smoothstep(.06,.48,c.r-c.b);
            sum += c*hot*(.10+warm*(.41+.64*c.g));
        }
    }
    return sum/16.0;
}

vec3 pair(vec2 d) {
    return texture(Sampler0,uv-d).rgb + texture(Sampler0,uv+d).rgb;
}

void main() {
    vec2 size = vec2(textureSize(Sampler0,0));
    if (Stage < .5) {
        fragColor = vec4(highlights(1.0/size),1);
    } else if (Stage < 2.5) {
        // Separable diffusion at quarter resolution. Briefly stretch the
        // horizontal lobe as energy changes hands between eye and book.
        float width = clamp(size.y/180.0,.85,2.6);
        vec2 axis = Stage < 1.5 ? vec2(1.23+.76*Lens.y,0) : vec2(0,1);
        vec2 d = width*axis/size;
        vec3 c = texture(Sampler0,uv).rgb*.18;
        c += pair(d*1.38)*.255 + pair(d*3.3)*.112;
        c += pair(d*5.32)*.034 + pair(d*7.35)*.009;
        fragColor = vec4(c,1);
    } else if (Stage < 3.5) {
        vec3 shafts = vec3(0);
        vec2 ray = Light.xy - uv;
        float falloff = 1.0-smoothstep(.19,.84,length(ray*vec2(size.x/size.y,1.0)));
        // Integrate through the occluded highlights at quarter resolution.
        for (int i=0; i<18; ++i) {
            float a = (float(i)+.5)/18.;
            vec3 sampleLight = texture(Sampler0,uv+ray*(a*.82)).rgb;
            shafts += sampleLight*(.49+.51*a);
        }
        vec3 c = texture(Sampler0,uv).rgb + shafts*(Light.z*falloff*(.068+.056*Lens.y));
        fragColor = vec4(c,1);
    } else {
        vec3 glow = texture(Sampler0,uv).rgb;
        vec2 p = (uv-.5)*vec2(1.5,1.25);
        float edge = smoothstep(.16,.88,dot(p,p));
        vec3 tint = mix(vec3(1.0,.70,.60),vec3(1.0,.93,.77),Lens.z);
        vec3 c = glow*tint*(.87+.62*Lens.y) + vec3(.006,.004,.016)*edge;
        fragColor = vec4(c,.026+.28*edge)*Lens.x;
    }
}
