#version 150
uniform sampler2D Sampler0;
in vec4 tint;
in vec3 projected;
in float behind;
out vec4 fragColor;
void main() {
    fragColor=tint;
    if (behind>0.) {
        vec2 uv=.5+.5*projected.xy/projected.z;
        fragColor.a*=1.-behind*textureLod(Sampler0,uv,0.).a;
    }
}
