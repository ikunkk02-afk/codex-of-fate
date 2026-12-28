#version 150
in vec3 Position;
in vec2 UV0;
out vec2 uv;
flat out float spark;
void main() {
    uv = UV0;
    spark = Position.z;
    gl_Position = vec4(Position.xy, 0.0, 1.0);
}
