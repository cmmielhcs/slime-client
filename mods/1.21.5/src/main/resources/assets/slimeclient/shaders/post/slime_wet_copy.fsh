#version 150

uniform sampler2D InSampler;

in vec2 texCoord;
out vec4 fragColor;

// World Changer: the finished picture back onto the screen.
void main() {
    fragColor = texture(InSampler, texCoord);
}
