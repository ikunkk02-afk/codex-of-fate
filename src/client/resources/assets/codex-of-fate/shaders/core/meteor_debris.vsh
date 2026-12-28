#version 150
in vec3 Position;
in vec4 Color;
uniform mat4 Transform;
uniform vec4 Front;
out vec4 tint;
out vec3 projected;
out float behind;
void main() {
    gl_Position=Transform*vec4(Position,1.);
    projected=gl_Position.xyw;
    tint=Color;
    // Distance in front of the explosion axis. Fragments clearing the
    // near face of the plume retain their full heat.
    float toward=dot(Position.xz,Front.xz)/max(1.,length(Front.xz));
    behind=Front.w*(1.-smoothstep(0.,48.,toward));
}
