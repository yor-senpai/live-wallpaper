// M7Wallpaper Android bonus interactive shader: cosmic_touch.frag
// Bioluminescent energy ribbons, magnetic swirl vortex around your finger,
// expanding neon ripples on every tap, tilt parallax, and audio-reactive pulse.

precision highp float;

varying vec2 vUv;

uniform vec4 uViewport; // xy = pixels, z = seconds, w = aspect
uniform vec4 uTint;     // rgb = tint color
uniform vec4 uAudio;    // x = bass, y = low-mid, z = high-mid, w = overall
uniform vec4 uGeometry; // xy = scale for Fill/Fit/Stretch
uniform vec4 uMouse;    // xy = pointer uv, z = pressed, w = active
uniform vec4 uRipple;   // xy = last tap uv, z = seconds since tap, w = strength
uniform vec4 uTilt;     // xy = tilt parallax, z = launcher offset, w = interactivity

vec3 palette(float t) {
    vec3 a = vec3(0.45, 0.50, 0.55);
    vec3 b = vec3(0.55, 0.50, 0.45);
    vec3 c = vec3(1.0, 1.0, 1.0);
    vec3 d = vec3(0.05, 0.33, 0.67);
    return a + b * cos(6.28318 * (c * t + d));
}

float hash21(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

void main() {
    float t = uViewport.z;
    float aspect = max(uViewport.w, 0.001);
    vec2 p = (vUv - 0.5) * uGeometry.xy + 0.5;
    if (any(lessThan(p, vec2(0.0))) || any(greaterThan(p, vec2(1.0)))) {
        gl_FragColor = vec4(0.0, 0.0, 0.0, 1.0);
        return;
    }

    vec2 centered = (p - 0.5) * vec2(aspect, 1.0);
    vec2 tiltShift = vec2(uTilt.x * 0.14 + uTilt.z * 0.25, uTilt.y * 0.14);

    // Interactive attractor smoothly uses touch or gentle autonomous figure-8
    vec2 autoPos = vec2(sin(t * 0.55) * 0.16 * aspect, sin(t * 0.85) * 0.18);
    vec2 touchPos = (uMouse.xy - 0.5) * uGeometry.xy * vec2(aspect, 1.0);
    float active = uMouse.w * uTilt.w;
    float pressed = uMouse.z * active;
    vec2 focus = mix(autoPos, touchPos, active);

    // Swirl space gently around touch focus
    vec2 df = centered - focus;
    float fd = length(df);
    float swirl = (0.35 + pressed * 1.4) * exp(-fd * 4.5) * (0.4 + active * 0.9);
    float cs = cos(swirl);
    float sn = sin(swirl);
    vec2 uv = vec2(df.x * cs - df.y * sn, df.x * sn + df.y * cs) + focus + tiltShift * 0.5;

    // Layered luminous filaments (kaleidoscopic fluid ribbons)
    vec3 col = vec3(0.015, 0.018, 0.045);
    vec2 z = uv * (2.1 - uAudio.x * 0.25);
    for (int i = 0; i < 4; i++) {
        float fi = float(i);
        z = fract(z * 1.35 + vec2(sin(t * 0.18 + fi), cos(t * 0.15 + fi * 1.7)) * 0.2) - 0.5;
        float d = length(z) * exp(-length(uv) * 0.9);
        vec3 ribbonCol = palette(length(uv) * 0.65 + fi * 0.24 + t * 0.12 + uAudio.w * 0.3);
        d = sin(d * 9.0 - t * (1.2 + uAudio.x * 0.8)) / 9.0;
        d = abs(d);
        float glow = pow(0.014 / max(d, 0.002), 1.15);
        col += ribbonCol * glow * (0.28 + uAudio.x * 0.22);
    }

    // Core interactive energy bloom at finger / focus
    float core = exp(-fd * fd * mix(16.0, 9.0, pressed));
    col += mix(vec3(0.20, 0.78, 1.0), vec3(1.0, 0.35, 0.85), 0.5 + 0.5 * sin(t * 1.5)) * core * (0.45 + active * 0.55 + pressed * 0.85);
    col += vec3(0.95, 0.98, 1.0) * exp(-fd * fd * 280.0) * (0.35 + active * 0.5 + pressed * 0.9);

    // Expanding double shockwave ripple on every tap
    float rAge = uRipple.z;
    float rStr = uRipple.w * uTilt.w;
    vec2 rp = centered - (uRipple.xy - 0.5) * uGeometry.xy * vec2(aspect, 1.0);
    float rd = length(rp);
    float r1d = (rd - rAge * 0.62) * 26.0;
    float r2d = (rd - max(rAge - 0.14, 0.0) * 0.50) * 22.0;
    float r1 = exp(-(r1d * r1d)) * exp(-rAge * 1.65);
    float r2 = exp(-(r2d * r2d)) * exp(-rAge * 1.45) * step(0.14, rAge);
    vec3 ripCol = palette(rAge * 0.6 + rd * 1.2 + 0.2);
    col += ripCol * (r1 * 1.4 + r2 * 0.9) * rStr;

    // Subtle floating sparks
    vec2 sg = (uv + vec2(0.0, t * 0.08)) * 18.0;
    vec2 sid = floor(sg);
    float sr = hash21(sid);
    float spk = step(0.92, sr) * exp(-length(fract(sg) - vec2(0.5 + sin(t + sr * 40.0) * 0.25, 0.5)) * 18.0);
    col += palette(sr + t * 0.1) * spk * (0.7 + uAudio.z * 0.8);

    // Tonemap + vignette + dither
    col = col / (col + vec3(1.0));
    col *= 1.15;
    vec2 vc = p - 0.5;
    col *= clamp(1.0 - dot(vc, vc) * 0.85, 0.0, 1.0);
    float dither = (hash21(floor(vUv * uViewport.xy)) - 0.5) * (1.0 / 255.0);
    gl_FragColor = vec4(clamp(col + dither, 0.0, 1.0) * uTint.rgb, 1.0);
}
