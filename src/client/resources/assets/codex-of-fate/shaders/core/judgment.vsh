#version 150
in vec3 Position;
in vec2 UV0;
uniform mat4 EyeTransform;
out vec2 eye;

void main() {
    gl_Position = EyeTransform * vec4(Position, 1.0);
    eye = UV0;
}
