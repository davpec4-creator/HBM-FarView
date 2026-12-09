#version 150

// Glowing top of a heater, like an overheated brake disc. The surface is hottest in the middle and
// cooler at the edges, with uneven hot patches that slowly drift. The colour follows hot steel:
// dark red, cherry red, orange, then yellow orange. The electric heater uses deep blue, violet,
// then pale blue instead.
//
// Furnace sides use a soft mode instead: a faint warm orange that fades out slowly from the middle, with no
// visible edge, so it looks like warmth coming through the metal rather than glowing steel.
//
// glowData: r = heat 0..1, g = seed, b = size (how far towards the edges),
//           a = scheme (0 steel, 0.5 soft furnace side, 1 electric).

uniform float GlowTime;
uniform float GlowStrength;

in vec2 texCoord;
in vec4 glowData;

out vec4 fragColor;

float hash(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    float a = hash(i);
    float b = hash(i + vec2(1.0, 0.0));
    float c = hash(i + vec2(0.0, 1.0));
    float d = hash(i + vec2(1.0, 1.0));
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

float patches(vec2 p, float t) {
    float n = noise(p * 2.2 + vec2(t * 0.05, -t * 0.03)) * 0.55;
    n += noise(p * 4.7 - vec2(t * 0.08, t * 0.06)) * 0.3;
    n += noise(p * 11.0 + vec2(-t * 0.15, t * 0.11)) * 0.15;
    return n;
}

vec3 steel(float t) {
    vec3 c = mix(vec3(0.0), vec3(0.32, 0.015, 0.0), smoothstep(0.0, 0.25, t));
    c = mix(c, vec3(0.78, 0.06, 0.01), smoothstep(0.2, 0.5, t));
    c = mix(c, vec3(1.0, 0.3, 0.03), smoothstep(0.45, 0.78, t));
    c = mix(c, vec3(1.0, 0.58, 0.14), smoothstep(0.72, 1.0, t));
    c = mix(c, vec3(1.0, 0.84, 0.48), smoothstep(0.95, 1.25, t));
    return c;
}

vec3 electric(float t) {
    vec3 c = mix(vec3(0.0), vec3(0.08, 0.01, 0.28), smoothstep(0.0, 0.25, t));
    c = mix(c, vec3(0.38, 0.04, 0.72), smoothstep(0.2, 0.5, t));
    c = mix(c, vec3(0.42, 0.22, 1.0), smoothstep(0.45, 0.78, t));
    c = mix(c, vec3(0.45, 0.55, 1.0), smoothstep(0.72, 1.0, t));
    c = mix(c, vec3(0.75, 0.82, 1.0), smoothstep(0.95, 1.25, t));
    return c;
}

// Faint warm light: dull red when barely warm, soft orange when the furnace burns well.
vec4 soft(vec2 p, float heat, float seed, float size, float strength) {
    float shape = length(p * vec2(1.6, 2.0)) / size;
    float fade = 1.0 - smoothstep(0.0, 1.0, shape);
    fade *= fade;
    float spots = patches(texCoord * 2.0 + seed, GlowTime * 0.6);
    float level = heat * fade * (0.75 + 0.5 * spots);
    vec3 warm = mix(vec3(0.55, 0.12, 0.03), vec3(1.0, 0.45, 0.12), smoothstep(0.1, 0.7, level));
    return vec4(warm * level * 0.35 * strength, level * 0.1 * min(strength, 1.0));
}

void main() {
    float heat = glowData.r;
    float seed = glowData.g * 37.0;
    float size = max(glowData.b, 0.05);
    float strength = GlowStrength;

    vec2 p = texCoord - 0.5;
    if (glowData.a > 0.25 && glowData.a < 0.75) {
        fragColor = soft(p, heat, seed, size, strength);
        return;
    }
    float square = max(abs(p.x), abs(p.y)) * 2.0;
    float circle = length(p) * 2.0;
    float shape = mix(square, circle * 0.85, 0.4) / size;

    float edge = 1.0 - smoothstep(0.82, 1.0, shape);
    float core = 1.0 - 0.5 * smoothstep(0.0, 1.0, shape);
    float spots = patches(texCoord * 3.0 + seed, GlowTime);
    float breathe = 0.95 + 0.05 * sin(GlowTime * 1.3 + seed) * sin(GlowTime * 0.7 + seed * 1.7);

    float temp = heat * core * (0.65 + 0.7 * spots) * breathe;
    vec3 color = (glowData.a > 0.75 ? electric(temp) : steel(temp)) * strength * edge;
    float cover = clamp(temp * 1.1, 0.0, 0.7) * edge * min(strength, 1.0);

    fragColor = vec4(color, cover);
}
