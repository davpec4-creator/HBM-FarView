#version 150

// Hot air: the picture is shifted by soft bands and uneven waves that rise up the screen, more towards the
// edges, and the edges of the view turn slightly red to orange. The bands are bent by noise and come and go
// in patches, so no straight lines or steps show on sharp edges. The shift is measured in pixels of a
// 1080 high screen, so it looks the same at any resolution and GUI scale.

uniform sampler2D Sampler0;
uniform float HeatTime;
uniform float HeatStrength;
uniform float HeatAspect;

in vec2 texCoord;

out vec4 fragColor;

float hash(vec2 p) {
    p = fract(p * vec2(127.1, 311.7));
    p += dot(p, p + 34.23);
    return fract(p.x * p.y);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * f * (f * (f * 6.0 - 15.0) + 10.0);
    float a = hash(i);
    float b = hash(i + vec2(1.0, 0.0));
    float c = hash(i + vec2(0.0, 1.0));
    float d = hash(i + vec2(1.0, 1.0));
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

// Two smooth noise layers, each rising at its own speed and bent by the other one.
vec2 shimmer(vec2 uv, float t) {
    vec2 p = uv * vec2(HeatAspect, 1.0);
    vec2 slow = p * 5.0 - vec2(0.0, t * 0.9);
    vec2 fast = p * 11.0 - vec2(t * 0.15, t * 2.1);
    float warp = noise(slow + vec2(5.2, 1.3));
    float x = noise(slow + warp * 0.8) * 0.6 + noise(fast + warp) * 0.4;
    float y = noise(slow + vec2(9.7, 4.1) + warp * 0.8) * 0.6 + noise(fast + vec2(2.3, 7.9)) * 0.4;
    return vec2(x, y) * 2.0 - 1.0;
}

// Rising bands of hot air. Noise bends them into soft curves and lets them come and go in patches,
// so they never form straight or regular lines.
vec2 bands(vec2 uv, float t) {
    vec2 p = uv * vec2(HeatAspect, 1.0);
    float bend = noise(p * 2.6 - vec2(0.0, t * 0.5)) * 2.0 - 1.0;
    float ripple = noise(p * 6.5 + vec2(t * 0.2, -t * 1.3)) * 2.0 - 1.0;
    float phase = p.y * 17.0 - t * 3.4 + bend * 2.4 + ripple * 0.8 + sin(p.x * 3.7 + t * 0.6) * 0.9;
    float wave = sin(phase);
    float cluster = smoothstep(0.2, 0.75, noise(p * 2.2 + vec2(3.7, -t * 0.45)));
    return vec2(wave, cos(phase * 0.5) * wave * 0.35) * cluster;
}

void main() {
    float strength = clamp(HeatStrength, 0.0, 2.0);
    vec2 uv = texCoord;
    vec2 size = vec2(textureSize(Sampler0, 0));
    vec2 pixel = vec2(size.y / 1080.0) / size;

    vec2 fromCenter = (uv - 0.5) * vec2(HeatAspect, 1.0);
    float edge = smoothstep(0.3, 1.0, length(fromCenter) / length(vec2(HeatAspect, 1.0) * 0.5));

    vec2 offset = (shimmer(uv, HeatTime) * vec2(1.0, 0.6) * (0.6 + 1.6 * edge)
                 + bands(uv, HeatTime) * (1.4 + 3.2 * edge)) * strength * pixel;

    // Four samples along the shift soften the picture slightly where it moves, like air does.
    vec3 color = texture(Sampler0, clamp(uv + offset * 1.25, 0.0, 1.0)).rgb * 0.3
               + texture(Sampler0, clamp(uv + offset * 0.75, 0.0, 1.0)).rgb * 0.3
               + texture(Sampler0, clamp(uv + offset * 0.25, 0.0, 1.0)).rgb * 0.25
               + texture(Sampler0, clamp(uv - offset * 0.25, 0.0, 1.0)).rgb * 0.15;

    vec3 warm = mix(vec3(0.85, 0.14, 0.03), vec3(1.0, 0.5, 0.1), min(strength, 1.0));
    float pulse = 0.88 + 0.12 * sin(HeatTime * 2.3);
    float tint = edge * edge * min(strength, 1.5) * 0.38 * pulse;
    color = mix(color, warm, tint);

    fragColor = vec4(color, 1.0);
}
