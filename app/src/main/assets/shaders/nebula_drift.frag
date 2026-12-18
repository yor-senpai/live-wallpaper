// M7Wallpaper Android port: nebula_drift.frag
// Deep-space nebula with domain-warped gas clouds, three parallax star layers
// that lean toward your touch & tilt, shooting stars, and bass-driven glow pulse.

precision highp float;

varying vec2 vUv;

uniform vec4 uViewport; // xy = pixels, z = seconds, w = aspect
uniform vec4 uTint;     // rgb = tint color
uniform vec4 uAudio;    // x = bass, y = low-mid, z = high-mid, w = overall
uniform vec4 uGeometry; // xy = scale for Fill/Fit/Stretch
uniform vec4 uMouse;    // xy = pointer uv, z = pressed, w = active
uniform vec4 uRipple;   // xy = last tap uv, z = seconds since tap, w = strength
uniform vec4 uTilt;     // xy = tilt parallax, z = launcher offset, w = interactivity

float hash21(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash21(i), hash21(i + vec2(1.0, 0.0)), u.x),
               mix(hash21(i + vec2(0.0, 1.0)), hash21(i + vec2(1.0, 1.0)), u.x), u.y);
}

float fbm4(vec2 p) {
    float v = 0.0;
    float amp = 0.5;
    for (int i = 0; i < 4; i++) {
        v += amp * noise(p);
        p = vec2(p.x * 0.8 - p.y * 0.6, p.x * 0.6 + p.y * 0.8) * 2.03 + vec2(1.7, 9.2);
        amp *= 0.52;
    }
    return v;
}

float starLayer(vec2 p, float scale, float t, float seed) {
    vec2 g = p * scale + seed;
    vec2 id = floor(g);
    float rnd = hash21(id);
    float star = smoothstep(0.965, 1.0, rnd);
    vec2 center = vec2(hash21(id + 2.7), hash21(id + 9.3)) * 0.6 + 0.2;
    float d = length(fract(g) - center);
    float tw = 0.6 + 0.4 * sin(t * (1.0 + rnd * 3.0) + rnd * 80.0);
    return star * exp(-d * d * 26.0) * tw;
}

void main() {
    float t = uViewport.z;
    float aspect = max(uViewport.w, 0.001);
    vec2 p = (vUv - 0.5) * uGeometry.xy + 0.5;
    if (any(lessThan(p, vec2(0.0))) || any(greaterThan(p, vec2(1.0)))) {
        gl_FragColor = vec4(0.0, 0.0, 0.0, 1.0);
        return;
    }

    vec2 mp = (uMouse.xy - 0.5) * uGeometry.xy + 0.5;
    float onDisplay = uMouse.w * uTilt.w;
    float pressed = uMouse.z * onDisplay;
    vec2 look = (mp - 0.5) * onDisplay + vec2(uTilt.x * 0.22 + uTilt.z * 0.35, uTilt.y * 0.22);

    vec2 q = vec2(p.x * aspect, p.y);

    // Domain-warped nebula, slowly churning
    vec2 np = q * 1.8 + vec2(t * 0.016, -t * 0.011) + look * 0.12;
    float warp1 = fbm4(np + vec2(0.0, t * 0.03));
    float warp2 = fbm4(np + vec2(warp1 * 2.2 + 3.1, warp1 * 1.6 + 1.3) - vec2(0.0, t * 0.02));
    float cloud = fbm4(np + 2.4 * vec2(warp2, warp1));

    vec3 deepSpace = vec3(0.012, 0.010, 0.030);
    vec3 colA = vec3(0.16, 0.05, 0.38); // violet
    vec3 colB = vec3(0.02, 0.30, 0.42); // teal
    vec3 colC = vec3(0.72, 0.16, 0.48); // magenta core
    vec3 col = deepSpace;
    col = mix(col, colA, smoothstep(0.25, 0.75, cloud));
    col = mix(col, colB, smoothstep(0.35, 0.85, warp2) * smoothstep(0.7, 0.3, cloud));
    col += colC * pow(clamp(cloud, 0.0, 1.0), 3.0) * 0.9;

    // Touch gravity well glow
    vec2 md2 = q - vec2(mp.x * aspect, mp.y);
    float md = length(md2);
    float well = pressed * exp(-md * md * 14.0);
    col += vec3(0.45, 0.30, 0.85) * well * 0.45;

    // Tap shockwave ripple illuminating the nebula
    float rAge = uRipple.z;
    vec2 rp = vec2((p.x - uRipple.x) * aspect, p.y - uRipple.y);
    float rd = length(rp);
    float rDist = (rd - rAge * 0.7) * 16.0;
    float rRing = exp(-(rDist * rDist)) * exp(-rAge * 1.9) * uRipple.w * uTilt.w;
    col += vec3(0.65, 0.45, 1.0) * rRing * 0.75;

    // Bass pulse breathes through the whole nebula
    float pulse = 1.0 + uAudio.x * 0.55 + uAudio.w * 0.2;
    col *= pulse;

    // Three parallax star layers
    float stars = 0.0;
    stars += starLayer(q + look * 0.015, 55.0, t, 3.1) * 0.5;
    stars += starLayer(q + look * 0.035, 95.0, t, 7.7) * 0.85;
    stars += starLayer(q + look * 0.068, 170.0, t, 13.3) * 1.25;
    col += vec3(0.90, 0.94, 1.0) * stars * (1.0 + uAudio.z * 0.5);
    col += vec3(0.65, 0.75, 1.0) * starLayer(q + look * 0.05, 260.0, t, 21.9) * 0.5;

    // Occasional shooting star
    float slot = floor(t / 9.0);
    float phase = fract(t / 9.0);
    float hasStar = step(0.45, fract(slot * 0.618));
    vec2 head = vec2((fract(slot * 0.37) * 0.7 + 0.15) * aspect, 0.95 - fract(slot * 0.53) * 0.25);
    vec2 tail = head + vec2(-0.22, 0.14);
    vec2 hp = head - vec2(phase * 0.75, -phase * 0.42);
    vec2 seg = hp - tail;
    float along = clamp(dot(q - tail, seg) / max(dot(seg, seg), 0.00001), 0.0, 1.0);
    vec2 closest = tail + seg * along;
    float streak = (1.0 - smoothstep(0.0, 0.006, length(q - closest))) * hasStar
                 * smoothstep(0.0, 0.15, phase) * (1.0 - smoothstep(0.55, 0.8, phase));
    col += vec3(0.9, 0.95, 1.0) * streak * (1.0 - along * 0.7) * 1.5;

    // Soft touch halo
    col += vec3(0.35, 0.30, 0.65) * exp(-md * md * 22.0) * (onDisplay * 0.32 + pressed * 0.55);

    vec2 vc = p - 0.5;
    col *= clamp(1.0 - dot(vc, vc) * 0.7, 0.0, 1.0);
    float dither = (hash21(floor(vUv * uViewport.xy)) - 0.5) * (1.0 / 255.0);
    gl_FragColor = vec4(clamp(col + dither, 0.0, 1.0) * uTint.rgb, 1.0);
}
