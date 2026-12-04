#version 330 compatibility
#extension GL_ARB_explicit_uniform_location : enable
out vec2 f_Position;
void main() {
f_Position = gl_Vertex.xy;
gl_Position = gl_ModelViewProjectionMatrix * gl_Vertex;
gl_FrontColor = gl_Color;
}
