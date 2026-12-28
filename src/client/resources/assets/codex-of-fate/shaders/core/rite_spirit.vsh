#version 150
in vec3 Position;
in vec2 UV0;
in vec4 Color;
uniform mat4 Transform;
out vec2 uv;
out vec4 state;

void main() {
    uv=UV0;
    state=Color;
    gl_Position=Transform*vec4(Position,1.0);
}
