#version 330
#extension GL_ARB_separate_shader_objects : require

// Custom Skies: one procedural sky per index, drawn over the sky pass before any terrain, so everything in the world
// (terrain, water, clouds, rain, particles) still lands on top of it as usual. SlimeSkyConfig is written by SlimeSky.java:
//   Right = camera right (xyz), tan(fov/2)*aspect     Up = camera up (xyz), tan(fov/2)
//   Forward = camera forward (xyz), time in seconds   Fog = horizon colour (rgb), sky index
//   Style = brightness, star amount, cloud amount, rain
layout(std140) uniform SlimeSkyConfig {
    vec4 Right;
    vec4 Up;
    vec4 Forward;
    vec4 Fog;
    vec4 Style;
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

#define T Forward.w
#define PI 3.14159265

float h1(vec3 p) {
    p = fract(p * 0.3183099 + vec3(0.11, 0.17, 0.13));
    p *= 17.0;
    return fract(p.x * p.y * p.z * (p.x + p.y + p.z));
}

float vn(vec3 x) {
    vec3 i = floor(x), f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(h1(i), h1(i + vec3(1, 0, 0)), f.x), mix(h1(i + vec3(0, 1, 0)), h1(i + vec3(1, 1, 0)), f.x), f.y),
               mix(mix(h1(i + vec3(0, 0, 1)), h1(i + vec3(1, 0, 1)), f.x), mix(h1(i + vec3(0, 1, 1)), h1(i + vec3(1, 1, 1)), f.x), f.y), f.z);
}

float fbm(vec3 p) {
    float v = 0.0, a = 0.5;
    for (int i = 0; i < 4; i++) {
        v += a * vn(p);
        p = p * 2.03 + vec3(1.7, 9.2, 3.1);
        a *= 0.5;
    }
    return v * 1.0333;
}

float fbm3(vec3 p) {
    float v = 0.0, a = 0.5;
    for (int i = 0; i < 3; i++) {
        v += a * vn(p);
        p = p * 2.03 + vec3(1.7, 9.2, 3.1);
        a *= 0.5;
    }
    return v / 0.875;
}

// points scattered over the sphere; amount 0..1 is how many cells hold one
float dots(vec3 d, float scale, float amount, float size) {
    vec3 p = d * scale, c = floor(p), f = fract(p) - 0.5;
    float r = fract(sin(dot(c, vec3(12.9898, 78.233, 37.719))) * 43758.5453);
    if (r > amount) return 0.0;
    vec3 o = (vec3(h1(c + 7.1), h1(c + 3.3), h1(c + 5.9)) - 0.5) * 0.6;
    float b = r / amount;
    return smoothstep(size * (0.5 + b), 0.0, length(f - o)) * (0.35 + 0.65 * b * b);
}

vec3 stars(vec3 d) {
    float a = Style.y;
    float s = dots(d, 70.0, 0.05 * a, 0.16) * (0.7 + 0.3 * sin(T * 2.1 + d.x * 90.0)) + dots(d, 150.0, 0.07 * a, 0.2) * 0.7 + dots(d, 300.0, 0.1 * a, 0.26) * 0.42;
    vec3 tint = mix(vec3(1.0, 0.86, 0.72), vec3(0.74, 0.86, 1.0), vn(d * 24.0));
    return tint * s;
}

vec3 sky3(float y, vec3 low, vec3 mid, vec3 top) {
    return mix(mix(low, mid, smoothstep(0.0, 0.26, y)), top, smoothstep(0.16, 0.85, y));
}

vec3 sunGlow(vec3 d, vec3 s, vec3 col, float disc, float halo) {
    float c = max(dot(d, s), 0.0);
    return col * (smoothstep(1.0 - disc, 1.0 - disc * 0.72, c) * 3.0 + pow(c, 420.0) * 0.8 + pow(c, 40.0) * 0.32 * halo + pow(c, 6.0) * 0.22 * halo);
}

// high flat clouds; the rgb of the result is left to the caller
float cloudMap(vec3 d, float scale, float cover, float speed) {
    vec2 uv = d.xz / (max(d.y, 0.0) + 0.16) * scale;
    float n = fbm(vec3(uv.x + T * speed, uv.y, T * speed * 0.4));
    float amount = cover + (1.0 - Style.z) * 0.22;
    return smoothstep(amount, amount + 0.24, n) * smoothstep(0.0, 0.14, d.y);
}

void basis(vec3 c, out vec3 x, out vec3 y) {
    x = normalize(cross(c, vec3(0.13, 1.0, 0.07)));
    y = cross(x, c);
}

// a lit ball at direction c: rgb + cover
vec4 ball(vec3 d, vec3 c, float radius, vec3 sun, vec3 lit, vec3 shade, float bands, float seed) {
    if (dot(d, c) < 0.0) return vec4(0.0);
    vec3 x, y;
    basis(c, x, y);
    vec2 q = vec2(dot(d, x), dot(d, y)) / radius;
    float r2 = dot(q, q);
    float a = 1.0 - smoothstep(0.965, 1.0, r2);
    if (a <= 0.0) return vec4(0.0);
    vec3 n = q.x * x + q.y * y - sqrt(max(0.0, 1.0 - r2)) * c;
    float l = smoothstep(-0.1, 0.8, dot(n, sun));
    float tex = bands > 0.0 ? vn(vec3(q.x * 1.3, q.y * bands + vn(vec3(q * 3.0, seed)) * 1.4, seed)) : fbm(vec3(q * 3.2, seed));
    vec3 col = mix(shade, lit, tex) * (0.05 + l);
    col += lit * pow(1.0 - clamp(sqrt(max(0.0, 1.0 - r2)), 0.0, 1.0), 3.0) * l * 0.55;
    return vec4(col, a);
}

vec3 ballOver(vec3 base, vec4 b) {
    return mix(base, b.rgb, b.a);
}

vec3 nebula(vec3 d, vec3 a, vec3 b, vec3 c) {
    float warp = fbm(d * 2.2 + vec3(T * 0.004, 0.0, 0.0));
    float n1 = fbm(d * 2.6 + warp * 2.4);
    float n2 = fbm(d * 4.1 - warp * 1.7 + 5.0);
    vec3 col = a * smoothstep(0.32, 0.72, n1) + b * smoothstep(0.42, 0.78, n2);
    col += c * pow(smoothstep(0.5, 0.82, n1 * n2 * 2.0), 2.0);
    return col;
}

vec3 galaxyBand(vec3 d, vec3 n, vec3 warm, vec3 cool) {
    float lat = dot(d, n);
    vec3 side = normalize(cross(n, vec3(0.3, 0.2, 1.0)));
    float lon = dot(d, side);
    float dust = fbm(d * 5.0 + 3.0);
    float band = exp(-lat * lat * 26.0) * (0.55 + 0.45 * exp(-lon * lon * 2.0));
    float lanes = smoothstep(0.34, 0.66, fbm(d * 7.0 + vec3(lat * 9.0)));
    vec3 col = mix(cool, warm, exp(-lon * lon * 3.0)) * band * (0.5 + dust);
    return col * (0.4 + 0.75 * lanes);
}

// a shooting star now and then, fast and thin
vec3 shootingStars(vec3 d, vec3 tint) {
    if (d.y <= 0.0) return vec3(0.0);
    vec2 uv = d.xz / (d.y + 0.28);
    vec3 col = vec3(0.0);
    for (int i = 0; i < 2; i++) {
        float fi = float(i), period = 5.0 + fi * 3.7, phase = T / period + fi * 0.37, k = floor(phase), t = fract(phase) * period / 1.1;
        if (t > 1.0) continue;
        vec3 r = vec3(h1(vec3(k, fi, 4.0)), h1(vec3(k, fi, 5.0)), h1(vec3(k, fi, 6.0)));
        vec2 dir = normalize(vec2(r.z - 0.5, -0.7));
        vec2 head = (r.xy - 0.5) * 3.6 + dir * t * 4.0, tail = head - dir * 0.8;
        vec2 pa = uv - tail, ba = head - tail;
        float along = clamp(dot(pa, ba) / dot(ba, ba), 0.0, 1.0);
        col += tint * smoothstep(0.014, 0.0, length(pa - ba * along)) * along * along * sin(t * PI) * 1.6;
    }
    return col;
}

// a small flock crossing the sky now and then, their wings going up and down; 1 where a bird is
float birds(vec3 d, float every) {
    if (d.y <= 0.02) return 0.0;
    float k = floor(T / every), t = fract(T / every);
    float way = h1(vec3(k, 2.0, 8.0)) > 0.5 ? 1.0 : -1.0;
    vec2 lead = vec2(h1(vec3(k, 1.0, 8.0)) * 2.0 * PI + (t - 0.5) * 1.5 * way, 0.2 + 0.24 * h1(vec3(k, 3.0, 8.0)));
    float az = atan(d.x, d.z), cover = 0.0;
    for (int i = 0; i < 7; i++) {
        float fi = float(i), row = floor((fi + 1.0) / 2.0), sideways = mod(fi, 2.0) * 2.0 - 1.0;
        vec2 p = vec2(mod(az - lead.x + row * 0.05 * way + PI, 2.0 * PI) - PI, d.y - lead.y - row * 0.016 * sideways);
        float flap = sin(T * 8.0 + fi * 1.7), reach = abs(p.x) / 0.016;
        if (reach < 1.0) cover = max(cover, smoothstep(0.0028, 0.001, abs(p.y - abs(p.x) * (0.25 + 0.55 * flap))));
    }
    return cover;
}

float boltWander(float y, float seed) {
    return (vn(vec3(y * 6.0, seed, 1.0)) - 0.5) * 0.3 + (vn(vec3(y * 19.0, seed, 2.0)) - 0.5) * 0.11 + (vn(vec3(y * 53.0, seed, 3.0)) - 0.5) * 0.04;
}

// lightning: x is the bolt itself, y the flash lighting the clouds, z the direction it struck in
vec3 lightning(vec3 d, float every, float chance) {
    float k = floor(T / every), t = fract(T / every) * every - h1(vec3(k, 7.0, 1.0)) * (every - 1.2);
    if (h1(vec3(k, 1.0, 1.0)) > chance || t < 0.0 || t > 1.1) return vec3(0.0);
    // a stroke and its flickers
    float flash = exp(-t * 10.0) + step(0.17, t) * exp(-(t - 0.17) * 13.0) * 0.8 + step(0.38, t) * exp(-(t - 0.38) * 16.0) * 0.55;
    // it strikes where you can see it, the way you were looking in steps so it stays put as you turn
    float strike = floor(atan(Forward.x, Forward.z) / 0.5 + 0.5) * 0.5 + (h1(vec3(k, 2.0, 1.0)) - 0.5) * 1.5, seed = k * 1.37;
    float az = mod(atan(d.x, d.z) - strike + PI, 2.0 * PI) - PI;
    float top = 0.62 + 0.18 * h1(vec3(k, 3.0, 1.0)), tip = mix(top, -0.03, min(1.0, t / 0.05));
    float wide = sqrt(max(0.0, 1.0 - d.y * d.y)), bolt = 0.0;
    if (d.y < top && d.y > tip) {
        float gap = abs(az - boltWander(d.y, seed)) * wide;
        bolt = smoothstep(0.0045, 0.0012, gap) + exp(-gap * 70.0) * 0.32;
        for (int i = 0; i < 3; i++) {
            float fi = float(i), from = mix(top, 0.08, 0.25 + fi * 0.24), way = h1(vec3(k, 4.0 + fi, 1.0)) > 0.5 ? 1.0 : -1.0;
            if (d.y < from && d.y > from - 0.2) {
                float x = boltWander(from, seed) + (from - d.y) * way * 1.1 + boltWander(d.y * 1.7, seed + fi + 3.0) * 0.5;
                bolt += smoothstep(0.003, 0.0008, abs(az - x) * wide) * (d.y - from + 0.2) / 0.2 * 0.75;
            }
        }
    }
    return vec3(bolt, flash, strike);
}

vec3 skySaturn(vec3 d) {
    vec3 col = sky3(d.y, Fog.rgb, vec3(0.05, 0.03, 0.1), vec3(0.008, 0.01, 0.03)) + stars(d);
    col += nebula(d, vec3(0.09, 0.05, 0.16), vec3(0.03, 0.06, 0.13), vec3(0.1)) * 0.5;
    vec3 c = normalize(vec3(0.52, 0.42, 0.74)), sun = normalize(vec3(-0.7, 0.42, 0.35));
    vec3 x, y;
    basis(c, x, y);
    float R = 0.27, tilt = 0.42;
    vec2 q = vec2(dot(d, x), dot(d, y)) / R;
    q = vec2(q.x * cos(tilt) + q.y * sin(tilt), -q.x * sin(tilt) + q.y * cos(tilt));
    float rr = length(vec2(q.x, q.y / 0.26));
    float rings = smoothstep(1.32, 1.38, rr) * (1.0 - smoothstep(2.36, 2.44, rr));
    rings *= 0.45 + 0.55 * vn(vec3(rr * 17.0, 1.0, 2.0)) * (1.0 - 0.75 * smoothstep(1.86, 1.9, rr) * (1.0 - smoothstep(1.94, 1.98, rr)));
    vec3 ringCol = mix(vec3(0.82, 0.68, 0.5), vec3(0.98, 0.9, 0.76), vn(vec3(rr * 30.0, 4.0, 1.0))) * 0.9;
    if (dot(d, c) > 0.0 && q.y > 0.0) col = mix(col, ringCol, rings * 0.9);
    col = ballOver(col, ball(d, c, R, sun, vec3(0.95, 0.76, 0.5), vec3(0.5, 0.32, 0.2), 9.0, 2.0));
    if (dot(d, c) > 0.0 && q.y <= 0.0) col = mix(col, ringCol, rings * 0.9);
    return col + shootingStars(d, vec3(0.8, 0.9, 1.0));
}

vec3 skyAurora(vec3 d) {
    vec3 col = sky3(d.y, Fog.rgb, vec3(0.012, 0.06, 0.09), vec3(0.004, 0.012, 0.035)) + stars(d) * 0.8;
    if (d.y > 0.0) {
        vec3 acc = vec3(0.0);
        for (int i = 0; i < 24; i++) {
            float fi = float(i);
            float pt = (0.8 + pow(fi, 1.4) * 0.004) / (d.y * 2.0 + 0.4);
            vec2 p = d.zx * pt;
            float warp = vn(vec3(p * 0.7, T * 0.03));
            float n = vn(vec3(p.x * 2.2 + warp * 2.6, p.y * 2.2 - warp * 1.4, T * 0.07));
            float r = pow(1.0 - abs(n * 2.0 - 1.0), 14.0);
            vec3 c = sin(1.0 - vec3(2.15, -0.5, 1.2) + fi * 0.09) * 0.5 + 0.5;
            acc += c * r * exp2(-fi * 0.085) * smoothstep(0.0, 4.0, fi);
        }
        col += acc * 0.26 * smoothstep(0.0, 0.2, d.y);
    }
    return col + shootingStars(d, vec3(0.7, 1.0, 0.9));
}

vec3 skyGalaxy(vec3 d) {
    vec3 col = sky3(d.y, Fog.rgb, vec3(0.03, 0.025, 0.08), vec3(0.008, 0.008, 0.028)) + stars(d) * 1.1;
    col += galaxyBand(d, normalize(vec3(0.42, 0.62, -0.66)), vec3(1.0, 0.72, 0.48), vec3(0.34, 0.42, 1.0)) * 1.35;
    return col + shootingStars(d, vec3(0.9, 0.85, 1.0));
}

vec3 skyNebula(vec3 d) {
    vec3 col = sky3(d.y, Fog.rgb, vec3(0.08, 0.03, 0.14), vec3(0.02, 0.012, 0.05)) + stars(d);
    col += nebula(d, vec3(0.56, 0.12, 0.72), vec3(0.08, 0.3, 0.74), vec3(1.0, 0.56, 0.72)) * (0.92 + 0.08 * sin(T * 0.5));
    return col + shootingStars(d, vec3(1.0, 0.8, 1.0));
}

vec3 skyMeteors(vec3 d) {
    vec3 col = sky3(d.y, Fog.rgb, vec3(0.02, 0.04, 0.1), vec3(0.004, 0.008, 0.03)) + stars(d);
    vec2 uv = d.xz / (max(d.y, 0.0) + 0.28);
    for (int i = 0; i < 7; i++) {
        float fi = float(i), period = 1.7 + fi * 0.45, k = floor(T / period + fi * 0.37), t = fract(T / period + fi * 0.37);
        vec3 r = vec3(h1(vec3(k, fi, 1.0)), h1(vec3(k, fi, 2.0)), h1(vec3(k, fi, 3.0)));
        vec2 start = (r.xy - 0.5) * 4.5, dir = normalize(vec2(r.z - 0.5, -0.8));
        float life = smoothstep(0.0, 0.08, t) * (1.0 - smoothstep(0.3, 0.46, t));
        vec2 head = start + dir * t * 7.0, tail = head - dir * 0.7;
        vec2 pa = uv - tail, ba = head - tail;
        float along = clamp(dot(pa, ba) / dot(ba, ba), 0.0, 1.0);
        float dist = length(pa - ba * along);
        col += vec3(0.8, 0.92, 1.0) * smoothstep(0.016, 0.0, dist) * along * along * life * 1.5 * step(0.0, d.y);
    }
    return col;
}

vec3 skyTrails(vec3 d) {
    vec3 col = sky3(d.y, Fog.rgb, vec3(0.03, 0.05, 0.12), vec3(0.006, 0.012, 0.04));
    vec3 pole = normalize(vec3(0.0, 0.72, 0.69)), x, y;
    basis(pole, x, y);
    float theta = acos(clamp(dot(d, pole), -1.0, 1.0)), phi = atan(dot(d, y), dot(d, x)) / (2.0 * PI) + 0.5;
    float ring = floor(theta * 120.0), f = fract(theta * 120.0);
    float r = h1(vec3(ring, 1.0, 3.0));
    for (int i = 0; i < 2; i++) {
        float seed = h1(vec3(ring, float(i), 9.0));
        float len = 0.1 + 0.16 * seed;
        float s = fract(phi + T * 0.004 * (0.8 + r * 0.1) + seed * 7.0);
        float line = smoothstep(0.5, 0.26, abs(f - 0.5)) * step(s, len) * (s / len);
        vec3 tint = mix(vec3(1.0, 0.8, 0.6), vec3(0.6, 0.8, 1.0), seed);
        col += tint * line * (0.25 + 0.75 * seed * seed) * step(0.28, r) * 0.8;
    }
    return col;
}

vec3 skyComet(vec3 d) {
    vec3 col = sky3(d.y, Fog.rgb, vec3(0.02, 0.05, 0.1), vec3(0.006, 0.012, 0.04)) + stars(d);
    vec3 c = normalize(vec3(-0.46, 0.5, 0.74)), x, y;
    basis(c, x, y);
    if (dot(d, c) > 0.0) {
        vec2 q = vec2(dot(d, x), dot(d, y));
        float a = 0.5;
        q = vec2(q.x * cos(a) + q.y * sin(a), -q.x * sin(a) + q.y * cos(a));
        float along = max(q.x, 0.0), spread = 0.012 + along * 0.2;
        float tail = exp(-pow(q.y / spread, 2.0)) * exp(-along * 3.2) * step(0.0, q.x);
        float streak = 0.72 + 0.5 * fbm3(vec3(q.x * 8.0 - T * 0.2, q.y * 42.0, 1.0));
        float ion = exp(-pow((q.y + along * 0.16) / (0.006 + along * 0.05), 2.0)) * exp(-along * 2.0) * step(0.0, q.x);
        col += vec3(0.5, 0.85, 1.0) * tail * streak * 1.2 + vec3(0.32, 0.5, 1.0) * ion * 0.9;
        col += vec3(0.85, 0.96, 1.0) * exp(-dot(q, q) * 9000.0) * 3.0 + vec3(0.4, 0.75, 1.0) * exp(-dot(q, q) * 500.0) * 0.5;
    }
    return col;
}

vec3 skyHyperspace(vec3 d) {
    vec3 col = sky3(d.y, Fog.rgb, vec3(0.012, 0.03, 0.09), vec3(0.004, 0.008, 0.03));
    vec3 axis = normalize(vec3(0.0, 0.35, 1.0)), x, y;
    basis(axis, x, y);
    float theta = acos(clamp(dot(d, axis), -1.0, 1.0)), phi = atan(dot(d, y), dot(d, x));
    float lanes = 150.0, lane = floor((phi / (2.0 * PI) + 0.5) * lanes), f = fract((phi / (2.0 * PI) + 0.5) * lanes);
    for (int i = 0; i < 3; i++) {
        float fi = float(i), r = h1(vec3(lane, fi, 5.0));
        float z = fract(r * 11.0 + T * (0.1 + 0.2 * r));
        float pos = z * z * PI, len = 0.05 + z * 0.65;
        float s = smoothstep(pos - len, pos, theta) * (1.0 - smoothstep(pos, pos + 0.012, theta));
        col += mix(vec3(0.42, 0.62, 1.0), vec3(1.0), r) * s * smoothstep(0.5, 0.2, abs(f - 0.5)) * (0.25 + z);
    }
    col += vec3(0.34, 0.52, 1.0) * pow(max(dot(d, axis), 0.0), 26.0) * 0.8;
    return col;
}

vec3 sunsetSky(vec3 d, vec3 mid, vec3 top, vec3 sunCol, vec3 cloudLit, vec3 cloudDark, float sunY) {
    vec3 s = normalize(vec3(-0.86, sunY, 0.5));
    vec3 col = sky3(d.y, Fog.rgb, mid, top);
    col += sunGlow(d, s, sunCol, 0.0011, 1.3);
    float sunSide = dot(d, s) * 0.5 + 0.5;
    col += Fog.rgb * pow(sunSide, 3.0) * exp(-d.y * 5.0) * 0.4;
    float c = cloudMap(d, 0.72, 0.5, 0.012);
    col = mix(col, mix(cloudDark, cloudLit, 0.28 + 0.72 * pow(sunSide, 1.6)), c * 0.92);
    return mix(col, cloudDark * 0.28, birds(d, 26.0));
}

vec3 skyDay(vec3 d, float cover) {
    vec3 s = normalize(vec3(-0.34, 0.8, 0.46));
    vec3 col = sky3(d.y, Fog.rgb, vec3(0.38, 0.62, 0.95), vec3(0.14, 0.36, 0.78));
    col += sunGlow(d, s, vec3(1.0, 0.95, 0.84), 0.0009, 0.8);
    if (cover < 1.0) {
        float c = cloudMap(d, 0.62, cover, 0.016);
        float shade = cloudMap(d + vec3(0.03, 0.0, 0.02), 0.62, cover, 0.016);
        col = mix(col, mix(vec3(1.0), vec3(0.64, 0.72, 0.84), shade * 0.72), c);
    }
    return mix(col, vec3(0.1, 0.12, 0.16), birds(d, 22.0));
}

vec3 skyRainbow(vec3 d) {
    vec3 col = skyDay(d, 0.66);
    float a = acos(clamp(dot(d, normalize(vec3(0.0, -0.12, 1.0))), -1.0, 1.0));
    float t = (a - 0.62) / 0.13;
    if (t > 0.0 && t < 1.0) {
        vec3 bow = 0.5 + 0.5 * cos(2.0 * PI * (t * 0.82 + vec3(0.02, 0.35, 0.68)));
        col = mix(col, bow, (0.36 + 0.1 * sin(T * 0.4)) * sin(t * PI));
    }
    return col;
}

vec3 skyStorm(vec3 d) {
    vec3 col = sky3(d.y, Fog.rgb, vec3(0.13, 0.15, 0.2), vec3(0.06, 0.07, 0.1));
    vec2 uv = d.xz / (max(d.y, 0.0) + 0.2) * 0.8;
    float n = fbm(vec3(uv + T * 0.05, T * 0.03)), far = fbm3(vec3(uv * 2.4 - T * 0.09, T * 0.05));
    col = mix(col * 0.6, col * 1.7, smoothstep(0.35, 0.72, n * 0.75 + far * 0.25));
    // rain seen against the clouds
    float rain = vn(vec3(atan(d.x, d.z) * 90.0, d.y * 5.0 + T * 7.0, 1.0));
    col += vec3(0.5, 0.56, 0.68) * smoothstep(0.74, 0.96, rain) * 0.07;
    vec3 a = lightning(d, 4.3, 0.85), b = lightning(d + 0.0, 6.7, 0.6);
    for (int i = 0; i < 2; i++) {
        vec3 l = i == 0 ? a : b;
        vec3 at = vec3(sin(l.z), 0.3, cos(l.z));
        float near = pow(max(dot(d, normalize(at)), 0.0), 5.0);
        col += vec3(0.6, 0.68, 1.0) * l.y * (0.09 + 0.75 * near) * (0.35 + smoothstep(0.3, 0.7, n));
        col += vec3(0.86, 0.9, 1.0) * l.x * min(1.0, l.y * 1.6) * 3.0;
    }
    return col;
}

vec3 skyEclipse(vec3 d) {
    vec3 col = sky3(d.y, Fog.rgb, vec3(0.06, 0.05, 0.12), vec3(0.012, 0.014, 0.04)) + stars(d);
    vec3 c = normalize(vec3(0.44, 0.56, 0.7)), x, y;
    basis(c, x, y);
    if (dot(d, c) > 0.0) {
        vec2 q = vec2(dot(d, x), dot(d, y));
        float r = length(q), a = atan(q.y, q.x), R = 0.13;
        float rays = 0.55 + 0.75 * fbm3(vec3(cos(a) * 3.4, sin(a) * 3.4, T * 0.05));
        float corona = exp(-(r - R) * 13.0 / rays) * step(R, r);
        col += vec3(1.0, 0.78, 0.5) * corona * (1.05 + 0.25 * sin(T * 0.7)) + vec3(1.0, 0.94, 0.86) * exp(-abs(r - R) * 230.0) * 1.6;
        col *= smoothstep(R - 0.002, R + 0.001, r);
    }
    return col;
}

vec3 skyBlackHole(vec3 d) {
    vec3 c = normalize(vec3(-0.34, 0.5, 0.8)), x, y;
    basis(c, x, y);
    vec2 q = vec2(dot(d, x), dot(d, y));
    float r = length(q), R = 0.15, front = step(0.0, dot(d, c));
    // the stars bend around the hole
    vec3 bent = normalize(d + front * (x * q.x + y * q.y) / max(r * r, 0.002) * 0.016);
    vec3 col = sky3(d.y, Fog.rgb, vec3(0.06, 0.02, 0.05), vec3(0.008, 0.006, 0.02)) + stars(bent);
    if (front > 0.5) {
        float tilt = 0.26, ca = cos(tilt), sa = sin(tilt);
        vec2 p = vec2(q.x * ca + q.y * sa, -q.x * sa + q.y * ca);
        float rr = length(vec2(p.x, p.y / 0.2)), ang = atan(p.y / 0.2, p.x);
        float swirl = fbm3(vec3(cos(ang) * 2.0 + sin(rr * 30.0 - T * 0.5), sin(ang) * 2.0, rr * 22.0 - T * 0.2));
        float disk = smoothstep(R * 1.35, R * 1.8, rr) * (1.0 - smoothstep(R * 2.3, R * 3.3, rr)) * (0.25 + 1.3 * swirl);
        float side = 0.72 - 0.5 * p.x / max(rr, 0.02);
        vec3 hot = mix(vec3(1.0, 0.36, 0.1), vec3(1.0, 0.86, 0.64), swirl);
        // the light from the back of the disk is bent up and over the hole
        float arch = exp(-pow((r - R * 1.42) / (R * 0.24), 2.0)) * (0.3 + 0.7 * smoothstep(-0.2, 0.7, p.y / max(r, 0.01)));
        col += hot * arch * (0.5 + swirl) * side * 1.5;
        col *= smoothstep(R * 0.98, R * 1.03, r);
        col += vec3(1.0, 0.84, 0.62) * exp(-pow((r - R * 1.07) / (R * 0.045), 2.0)) * 1.5;
        col += hot * disk * side * 1.6 * step(p.y, 0.0);
    }
    return col;
}

vec3 skyMoons(vec3 d) {
    vec3 sun = normalize(vec3(-0.6, 0.3, 0.1));
    vec3 col = sky3(d.y, Fog.rgb, vec3(0.05, 0.09, 0.2), vec3(0.012, 0.02, 0.07)) + stars(d);
    col += nebula(d, vec3(0.02, 0.09, 0.2), vec3(0.08, 0.04, 0.2), vec3(0.08)) * 0.6;
    col = ballOver(col, ball(d, normalize(vec3(0.5, 0.42, 0.76)), 0.16, sun, vec3(0.96, 0.92, 0.86), vec3(0.54, 0.52, 0.52), 0.0, 3.0));
    col = ballOver(col, ball(d, normalize(vec3(0.2, 0.62, 0.76)), 0.075, sun, vec3(0.98, 0.72, 0.58), vec3(0.5, 0.3, 0.3), 0.0, 7.0));
    return col + shootingStars(d, vec3(0.85, 0.92, 1.0));
}

vec3 skyMoonlight(vec3 d) {
    vec3 m = normalize(vec3(0.4, 0.5, 0.76));
    vec3 sun = normalize(vec3(-0.2, 0.1, 0.0) - m);
    vec3 col = sky3(d.y, Fog.rgb, vec3(0.05, 0.09, 0.19), vec3(0.012, 0.022, 0.06)) + stars(d) * 0.8;
    col += vec3(0.5, 0.6, 0.8) * pow(max(dot(d, m), 0.0), 60.0) * 0.26;
    col = ballOver(col, ball(d, m, 0.085, sun, vec3(1.0, 0.98, 0.92), vec3(0.62, 0.64, 0.68), 0.0, 3.0));
    float c = cloudMap(d, 0.7, 0.56, 0.01);
    col = mix(col, vec3(0.08, 0.11, 0.2) + vec3(0.3, 0.36, 0.48) * pow(max(dot(d, m), 0.0), 10.0), c * 0.7 * (1.0 - smoothstep(0.975, 0.995, dot(d, m))));
    return col + shootingStars(d, vec3(0.85, 0.92, 1.0));
}

vec3 skyIce(vec3 d) {
    vec3 sun = normalize(vec3(-0.6, 0.62, 0.3));
    vec3 col = sky3(d.y, Fog.rgb, vec3(0.05, 0.16, 0.26), vec3(0.008, 0.03, 0.08)) + stars(d);
    vec3 c = normalize(vec3(0.3, 0.2, 0.92));
    col += vec3(0.3, 0.7, 1.0) * pow(max(dot(d, c), 0.0), 3.0) * 0.1;
    col = ballOver(col, ball(d, c, 0.52, sun, vec3(0.82, 0.96, 1.0), vec3(0.2, 0.5, 0.78), 0.0, 5.0));
    vec3 drift = d + vec3(T * 0.01, sin(T * 0.13) * 0.01, 0.0);
    return col + vec3(0.7, 0.92, 1.0) * dots(drift, 26.0, 0.1, 0.14) * 0.8 + shootingStars(d, vec3(0.7, 0.95, 1.0));
}

vec3 skySynthwave(vec3 d) {
    vec3 col = sky3(d.y, Fog.rgb, vec3(0.55, 0.08, 0.5), vec3(0.04, 0.012, 0.16)) + stars(d) * smoothstep(0.15, 0.5, d.y);
    vec3 c = normalize(vec3(0.0, 0.2, 1.0)), x, y;
    basis(c, x, y);
    if (dot(d, c) > 0.0) {
        vec2 q = vec2(dot(d, x), dot(d, y));
        float R = 0.3, r = length(q);
        vec3 sun = mix(vec3(1.0, 0.1, 0.5), vec3(1.0, 0.86, 0.26), smoothstep(-R, R * 0.8, q.y));
        float gap = q.y < 0.05 ? step(0.5 - (0.05 - q.y) * 1.3, fract((q.y - T * 0.012) * 26.0)) : 1.0;
        col = mix(col, sun * 1.05, smoothstep(R, R - 0.004, r) * gap);
        col += vec3(1.0, 0.2, 0.6) * exp(-max(r - R, 0.0) * 7.0) * (0.28 + 0.1 * sin(T * 1.6));
    }
    return col + shootingStars(d, vec3(1.0, 0.45, 0.9));
}

vec3 skyToxic(vec3 d) {
    vec3 col = sky3(d.y, Fog.rgb, vec3(0.04, 0.2, 0.08), vec3(0.008, 0.04, 0.03)) + stars(d) * 0.6;
    col += nebula(d, vec3(0.16, 0.74, 0.22), vec3(0.03, 0.34, 0.28), vec3(0.72, 1.0, 0.3)) * 0.82;
    vec3 up = d + vec3(0.0, -T * 0.012, 0.0);
    col += vec3(0.6, 1.0, 0.45) * dots(up, 9.0, 0.4, 0.14) * 0.6;
    vec3 l = lightning(d, 7.0, 0.7);
    col += vec3(0.5, 1.0, 0.35) * (l.x * min(1.0, l.y * 1.6) * 2.4 + l.y * 0.07);
    return col;
}

vec3 skyOcean(vec3 d) {
    vec3 col = sky3(d.y, Fog.rgb, vec3(0.03, 0.26, 0.42), vec3(0.01, 0.06, 0.2));
    vec3 p = d * 5.0 + vec3(T * 0.05, 0.0, T * 0.03);
    float w = fbm3(p);
    float caustic = pow(1.0 - abs(fbm3(p + w * 2.0) * 2.0 - 1.0), 8.0);
    col += vec3(0.3, 0.9, 1.0) * caustic * 0.42 * smoothstep(0.0, 0.5, d.y);
    col += vec3(0.5, 0.86, 1.0) * pow(max(dot(d, vec3(0.0, 1.0, 0.0)), 0.0), 7.0) * 0.26;
    vec3 rising = d + vec3(0.0, -T * 0.02, 0.0);
    col += vec3(0.7, 0.95, 1.0) * dots(rising, 14.0, 0.26, 0.15) * 0.45;
    // sunlight coming down in slow shafts
    float az = atan(d.x, d.z);
    float shafts = pow(vn(vec3(az * 5.0 + T * 0.05, 1.0, T * 0.04)) * vn(vec3(az * 11.0 - T * 0.03, 4.0, T * 0.06)) * 2.2, 3.0);
    return col + vec3(0.4, 0.85, 1.0) * shafts * smoothstep(0.05, 0.8, d.y) * 0.5;
}

vec3 skyCherry(vec3 d) {
    vec3 col = sky3(d.y, Fog.rgb, vec3(0.98, 0.72, 0.84), vec3(0.62, 0.62, 0.95));
    float c = cloudMap(d, 0.7, 0.52, 0.014);
    col = mix(col, vec3(1.0, 0.9, 0.95), c * 0.9);
    vec3 fall = d + vec3(T * 0.012, T * 0.024, 0.0);
    col = mix(col, vec3(1.0, 0.6, 0.8), dots(fall, 15.0, 0.22, 0.15) * 1.4);
    col = mix(col, vec3(1.0, 0.74, 0.88), dots(fall * 1.3 + 3.0, 23.0, 0.2, 0.16) * 1.1);
    return col;
}

vec3 skyEmber(vec3 d) {
    vec3 col = sky3(d.y, Fog.rgb, vec3(0.2, 0.04, 0.03), vec3(0.03, 0.012, 0.02));
    float n = fbm(d * 3.0 + vec3(0.0, -T * 0.02, 0.0));
    col += vec3(0.5, 0.1, 0.03) * smoothstep(0.4, 0.8, n) * exp(-max(d.y, 0.0) * 2.5);
    vec3 rise = d + vec3(sin(T * 0.1) * 0.02, -T * 0.03, 0.0);
    col += vec3(1.0, 0.5, 0.14) * (dots(rise, 20.0, 0.2, 0.12) * 1.4 + dots(rise * 1.2 + 7.0, 42.0, 0.16, 0.16));
    vec3 l = lightning(d, 8.0, 0.55);
    col += vec3(1.0, 0.45, 0.16) * (l.x * min(1.0, l.y * 1.6) * 2.2 + l.y * 0.06);
    return col + shootingStars(d, vec3(1.0, 0.55, 0.2));
}

vec3 skySnow(vec3 d) {
    vec3 col = sky3(d.y, Fog.rgb, vec3(0.2, 0.28, 0.42), vec3(0.06, 0.1, 0.2)) + stars(d) * 0.3;
    float c = cloudMap(d, 0.6, 0.52, 0.008);
    col = mix(col, vec3(0.32, 0.38, 0.5), c * 0.72);
    // the wind comes in gusts
    vec3 fall = d + vec3(sin(T * 0.3) * 0.01 + sin(T * 0.11) * sin(T * 0.23) * 0.05, T * 0.03, 0.0);
    col += vec3(0.95) * (dots(fall, 18.0, 0.22, 0.14) + dots(fall * 1.4 + 5.0, 34.0, 0.2, 0.18) * 0.7);
    return col;
}

vec3 sky(vec3 d, int mode) {
    switch (mode) {
        case 0: return skySaturn(d);
        case 1: return skyAurora(d);
        case 2: return skyGalaxy(d);
        case 3: return skyNebula(d);
        case 4: return skyMeteors(d);
        case 5: return skyTrails(d);
        case 6: return skyComet(d);
        case 7: return skyHyperspace(d);
        case 8: return sunsetSky(d, vec3(0.96, 0.46, 0.34), vec3(0.28, 0.24, 0.52), vec3(1.0, 0.72, 0.42), vec3(1.0, 0.62, 0.46), vec3(0.42, 0.26, 0.42), 0.08);
        case 9: return sunsetSky(d, vec3(1.0, 0.72, 0.34), vec3(0.36, 0.46, 0.68), vec3(1.0, 0.86, 0.54), vec3(1.0, 0.82, 0.54), vec3(0.6, 0.42, 0.34), 0.12);
        case 10: return sunsetSky(d, vec3(0.98, 0.5, 0.66), vec3(0.42, 0.32, 0.72), vec3(1.0, 0.78, 0.74), vec3(1.0, 0.7, 0.8), vec3(0.54, 0.34, 0.6), 0.1);
        case 11: return sunsetSky(d, vec3(0.62, 0.1, 0.14), vec3(0.1, 0.05, 0.16), vec3(1.0, 0.4, 0.2), vec3(0.9, 0.28, 0.18), vec3(0.2, 0.06, 0.12), 0.05);
        case 12: return sunsetSky(d, vec3(0.3, 0.42, 0.72), vec3(0.06, 0.1, 0.3), vec3(0.8, 0.74, 0.9), vec3(0.5, 0.52, 0.8), vec3(0.14, 0.18, 0.36), -0.02) + stars(d) * smoothstep(0.1, 0.5, d.y) * 0.8;
        case 13: return skyMoonlight(d);
        case 14: return skyDay(d, 0.46);
        case 15: return skyDay(d, 1.0);
        case 16: return skyRainbow(d);
        case 17: return skyStorm(d);
        case 18: return skyEclipse(d);
        case 19: return skyBlackHole(d);
        case 20: return skyMoons(d);
        case 21: return skyIce(d);
        case 22: return skySynthwave(d);
        case 23: return skyToxic(d);
        case 24: return skyOcean(d);
        case 25: return skyCherry(d);
        case 26: return skyEmber(d);
        default: return skySnow(d);
    }
}

void main() {
    vec2 ndc = texCoord * 2.0 - 1.0;
    vec3 d = normalize(Forward.xyz + Right.xyz * ndc.x * Right.w + Up.xyz * ndc.y * Up.w);
    // down at the horizon every sky becomes the fog colour, so far terrain melts into it, and below it nothing else shows
    vec3 col = Fog.rgb;
    if (d.y > -0.02) col = mix(Fog.rgb, sky(d, int(Fog.w + 0.5)), smoothstep(-0.02, 0.17, d.y));
    col *= Style.x;
    col = mix(col, vec3(dot(col, vec3(0.3, 0.55, 0.15))) * 0.55, Style.w * 0.8);
    // no banding in the dark gradients
    col += (h1(vec3(gl_FragCoord.xy, 1.0)) - 0.5) / 255.0;
    fragColor = vec4(col, 1.0);
}
