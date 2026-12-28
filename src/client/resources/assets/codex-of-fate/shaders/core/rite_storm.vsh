#version 150
in vec3 Position;
in vec2 UV0;
uniform mat4 EyeRay;
out vec3 ray;

void main() {
    ray=(EyeRay*vec4(UV0,0,1)).xyz;
    gl_Position=vec4(Position,1);
}
