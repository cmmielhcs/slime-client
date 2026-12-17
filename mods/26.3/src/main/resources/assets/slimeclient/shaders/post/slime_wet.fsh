#version 330
#extension GL_ARB_separate_shader_objects : require

// Wet ground. WetConfig is written by WetGround.java:
//   Right = camera right (xyz), tan(fov/2)*aspect     Up = camera up (xyz), tan(fov/2)
//   Forward = camera forward (xyz), time in seconds   Wet = reflection, coverage, darkness, ripples
//   Tint = wet colour (rgb), reach                    Scene = near, far, camera x, camera z
uniform sampler2D InSampler;
uniform sampler2D DepthSampler;
layout(std140) uniform WetConfig {
    vec4 Right;
    vec4 Up;
    vec4 Forward;
    vec4 Wet;
    vec4 Tint;
    vec4 Scene;
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

#define REVERSED_DEPTH

#define T Forward.w

bool isSky(float d) {
#ifdef REVERSED_DEPTH
    return d <= 0.00001;
#else
    return d >= 0.99999;
#endif
}

// depth buffer value -> distance along the view axis
float linDepth(float d) {
    float n = Scene.x, f = Scene.y;
#ifdef REVERSED_DEPTH
    return n * f / (d * (f - n) + n);
#else
    float z = d * 2.0 - 1.0;
    return 2.0 * n * f / (f + n - z * (f - n));
#endif
}

// view space: x right, y up, z forward (distance)
vec3 viewPos(vec2 uv, float d) {
    float z = linDepth(d);
    vec2 ndc = uv * 2.0 - 1.0;
    return vec3(ndc.x * Right.w * z, ndc.y * Up.w * z, z);
}

vec2 project(vec3 p) {
    return vec2(p.x / (p.z * Right.w), p.y / (p.z * Up.w)) * 0.5 + 0.5;
}

float hash(vec2 p) {
    p = fract(p * vec2(0.1031, 0.1137));
    p += dot(p, p.yx + 33.33);
    return fract((p.x + p.y) * p.x);
}

float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), f.x), mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), f.x), f.y);
}

float puddles(vec2 p) {
    return noise(p) * 0.6 + noise(p * 2.3 + 11.0) * 0.28 + noise(p * 5.1 + 3.0) * 0.12;
}

vec3 toView(vec3 w) {
    return vec3(dot(w, Right.xyz), dot(w, Up.xyz), dot(w, Forward.xyz));
}

// the neighbour on the same surface as us, so the edge of a block does not bend the normal
vec3 side(vec2 uv, vec2 step, vec3 P) {
    vec2 a = uv + step, b = uv - step;
    vec3 A = viewPos(a, texture(DepthSampler, a).r), B = viewPos(b, texture(DepthSampler, b).r);
    return abs(A.z - P.z) < abs(B.z - P.z) ? A - P : P - B;
}

// World Changer, wet ground: whatever faces up turns into a mirror. The reflection is traced through the picture
// on screen; rays leaving it see the sky, or the wet colour when no sky is in view.
void main() {
    vec4 col = texture(InSampler, texCoord);
    fragColor = col;
    float d = texture(DepthSampler, texCoord).r;
    if (isSky(d)) return;
    vec2 px = 1.0 / vec2(textureSize(DepthSampler, 0));
    vec3 P = viewPos(texCoord, d);
    vec3 N = normalize(cross(side(texCoord, vec2(0.0, px.y), P), side(texCoord, vec2(px.x, 0.0), P)));
    if (dot(N, P) > 0.0) N = -N;
    vec3 up = vec3(Right.y, Up.y, Forward.y);
    if (dot(N, up) < 0.93) return;
    N = up;
    vec3 W = Right.xyz * P.x + Up.xyz * P.y + Forward.xyz * P.z + vec3(Scene.z, 0.0, Scene.w);
    float edge = mix(0.8, -0.1, Wet.y);
    float wet = smoothstep(edge - 0.07, edge + 0.07, puddles(W.xz * 0.11));
    if (wet <= 0.002) return;
    // small waves
    vec2 wave = vec2(noise(W.xz * 2.1 + T * 0.7) - 0.5, noise(W.xz * 2.4 + 7.0 - T * 0.6) - 0.5) + vec2(noise(W.xz * 7.0 - T * 1.3) - 0.5, noise(W.xz * 6.0 + T * 1.1) - 0.5) * 0.5;
    vec3 Nw = normalize(N + toView(vec3(wave.x, 0.0, wave.y)) * Wet.w * 0.16);
    vec3 V = normalize(P);
    vec3 R = reflect(V, Nw);
    float len = 0.12 + P.z * 0.012, reach = mix(14.0, 110.0, Tint.w), travelled = 0.0;
    vec3 Q = P + N * 0.04 + R * len * hash(gl_FragCoord.xy);
    vec3 hitCol = vec3(0.0);
    float hit = 0.0;
    for (int i = 0; i < 56; i++) {
        Q += R * len;
        travelled += len;
        if (Q.z <= Scene.x || travelled > reach) break;
        vec2 uv = project(Q);
        if (uv.x < 0.0 || uv.x > 1.0 || uv.y < 0.0 || uv.y > 1.0) break;
        float sd = texture(DepthSampler, uv).r;
        float diff = Q.z - linDepth(sd);
        if (!isSky(sd) && diff > 0.0 && diff < len * 2.0 + 0.3) {
            // close in on where it touched
            vec3 a = Q - R * len, b = Q;
            for (int k = 0; k < 5; k++) {
                vec3 m = (a + b) * 0.5;
                if (m.z > linDepth(texture(DepthSampler, project(m)).r)) b = m; else a = m;
            }
            uv = project(b);
            hitCol = texture(InSampler, uv).rgb;
            vec2 border = smoothstep(0.0, 0.06, uv) * smoothstep(0.0, 0.06, 1.0 - uv);
            hit = border.x * border.y * (1.0 - smoothstep(reach * 0.6, reach, travelled));
            break;
        }
        len *= 1.065;
    }
    vec3 far = Tint.rgb;
    if (R.z > 0.05) {
        vec2 uv = clamp(project(R * 1000.0), vec2(0.01), vec2(0.99));
        if (isSky(texture(DepthSampler, uv).r)) far = mix(Tint.rgb, texture(InSampler, uv).rgb, 0.75);
    }
    vec3 mirror = mix(far, hitCol, hit);
    float fresnel = 0.55 + 0.45 * pow(1.0 - max(dot(-V, N), 0.0), 3.0);
    float fade = 1.0 - smoothstep(Scene.y * 0.2, Scene.y * 0.4, P.z);
    vec3 ground = col.rgb * (1.0 - Wet.z * wet * 0.65);
    fragColor = vec4(mix(ground, mirror, clamp(Wet.x * fresnel * wet * fade, 0.0, 1.0)), 1.0);
}
