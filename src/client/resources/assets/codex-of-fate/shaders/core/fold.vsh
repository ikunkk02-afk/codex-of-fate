#version 150
uniform mat4 Transform;
in vec3 Position;
in vec2 UV0;
in vec4 Color;
out vec3 point;
out vec2 uv;
out vec3 tint;
flat out int kind;
void main() {
    point = Position;
    uv = UV0;
    tint = Color.gba;
    kind = int(Color.r*255.+.5);
    gl_Position = Transform*vec4(point,1.);
}
