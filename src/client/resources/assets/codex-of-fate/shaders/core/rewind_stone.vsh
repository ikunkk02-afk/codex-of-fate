#version 150
in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV2;
uniform mat4 Transform;
out vec2 uv;
out vec2 corner;
out vec4 light;
void main() {
    uv=UV0;
    corner=vec2(UV2);
    light=Color;
    gl_Position=Transform*vec4(Position,1.);
}
