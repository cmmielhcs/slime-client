#version 150

// Like post/screenquad, but it fills its target at any size: ProjMat is made for the size of the screen, and the sky can be smaller.
in vec4 Position;

out vec2 texCoord;

void main() {
    texCoord = Position.xy;
    gl_Position = vec4(Position.xy * 2.0 - 1.0, 0.2, 1.0);
}
