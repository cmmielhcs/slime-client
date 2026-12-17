#version 330

uniform sampler2D InSampler;
uniform sampler2D DepthSampler;
uniform sampler2D MotionSampler;

in vec2 texCoord;

out vec4 fragColor;

// Clean Motion Blur: only this frame, smeared along the way the picture moved (no ghost images from old frames).
// The motion comes from a 3×1 texture the mod writes every frame: x/y of the camera turn, and an outward zoom for speed.
float dec(vec2 hl) {
    return (hl.x * 255.0 * 256.0 + hl.y * 255.0) / 65535.0 * 2.0 - 1.0;
}

void main() {
    vec2 turn = vec2(dec(texture(MotionSampler, vec2(0.5 / 3.0, 0.5)).rg), dec(texture(MotionSampler, vec2(1.5 / 3.0, 0.5)).rg)) * 0.25;
    float zoom = dec(texture(MotionSampler, vec2(2.5 / 3.0, 0.5)).rg) * 0.25;
    vec2 dir = turn + (texCoord - 0.5) * zoom;
    vec3 here = texture(InSampler, texCoord).rgb;
    // your hand moves with the camera: keep it sharp. The depth is cleared right before the hand is drawn, so every
    // pixel that is not at the cleared value (a corner of the sky has it) is the hand.
    float clearD = texture(DepthSampler, vec2(0.001, 0.999)).r;
    float hand = step(0.00002, abs(texture(DepthSampler, texCoord).r - clearD));
    dir *= 1.0 - hand;
    vec2 size = vec2(textureSize(InSampler, 0));
    float len = length(dir * size);
    if (len < 0.75) {
        fragColor = vec4(here, 1.0);
        return;
    }
    int n = int(clamp(len * 0.6, 6.0, 32.0));
    vec3 sum = vec3(0.0);
    float total = 0.0;
    for (int i = 0; i < 32; i++) {
        if (i >= n) break;
        float t = (float(i) + 0.5) / float(n) - 0.5;
        vec2 at = clamp(texCoord + dir * t, vec2(0.0005), vec2(0.9995));
        // do not smear the hand into the world around it
        float other = step(0.00002, abs(texture(DepthSampler, at).r - clearD));
        float w = (1.0 - abs(t) * 0.9) * (1.0 - other * 0.95);
        sum += texture(InSampler, at).rgb * w;
        total += w;
    }
    fragColor = vec4(total > 0.0 ? sum / total : here, 1.0);
}
