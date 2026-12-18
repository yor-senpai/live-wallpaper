// M7Wallpaper Android port: synthwave_grid.frag
// Retro sunset over an endless perspective grid. The sun breathes with audio,
// the grid scrolls toward you, touch leans the horizon & sends pulse waves.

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
    vec2 look = (mp - 0.5) * onDisplay + vec2(uTilt.x * 0.25 + uTilt.z * 0.5, uTilt.y * 0.25);

    vec2 q = vec2(p.x * aspect, p.y);
    float horizon = 0.42 + look.y * 0.04;

    // --- sky ---
    float skyGrad = clamp((p.y - horizon) / max(1.0 - horizon, 0.001), 0.0, 1.0);
    vec3 col = mix(vec3(0.98, 0.45, 0.20), vec3(0.35, 0.08, 0.55), smoothstep(0.0, 0.45, skyGrad));
    col = mix(col, vec3(0.05, 0.02, 0.16), smoothstep(0.4, 1.0, skyGrad));

    // Stars fade in near the top
    vec2 cell = floor((q + vec2(look.x * 0.04, 0.0)) * 180.0);
    float rnd = hash21(cell);
    float star = step(0.995, rnd) * smoothstep(0.50, 0.95, skyGrad);
    col += vec3(0.92, 0.90, 1.0) * star * (0.5 + 0.5 * sin(t * 3.0 + rnd * 70.0));

    // --- striped retro sun (scaled gracefully for portrait phones) ---
    float sunR = min(0.21, 0.34 * aspect) * (1.0 + uAudio.x * 0.07);
    vec2 sunC = vec2(0.5 * aspect + look.x * 0.18, horizon + sunR * 0.55);
    float sd = length(q - sunC);
    float inside = 1.0 - smoothstep(sunR - 0.004, sunR + 0.004, sd);
    float stripeBand = floor((q.y - (sunC.y - sunR)) * 26.0);
    float stripeCut = step((sunC.y - q.y) / max(sunR, 0.001), 0.35)
                    * step(fract(stripeBand * 0.5 + t * 0.25), 0.18 + (sunC.y - q.y) / max(sunR, 0.001) * 0.35);
    float sunMask = inside * (1.0 - stripeCut);
    vec3 sunCol = mix(vec3(1.0, 0.85, 0.25), vec3(1.0, 0.25, 0.55), clamp((q.y - sunC.y) / max(sunR, 0.001) * 0.5 + 0.5, 0.0, 1.0));
    col = mix(col, sunCol * (1.25 + uAudio.x * 0.5), sunMask);
    col += vec3(1.0, 0.4, 0.6) * exp(-sd * sd * 30.0) * 0.45 * (1.0 + uAudio.x * 0.6);

    // Subtle mountain silhouette on horizon
    float mtnX = (p.x - 0.5 + look.x * 0.12) * 5.0;
    float mtnH = (abs(sin(mtnX * 1.3)) * 0.035 + abs(sin(mtnX * 2.9 + 1.2)) * 0.018) * smoothstep(0.0, 0.35, abs(p.x - 0.5));
    if (p.y >= horizon && p.y < horizon + mtnH) {
        col = vec3(0.08, 0.02, 0.16);
    }

    // --- perspective grid floor ---
    if (p.y < horizon) {
        float depth = clamp((horizon - p.y) / max(horizon, 0.001), 0.0, 1.0);
        float persp = 1.0 / (depth + 0.06);
        vec2 guv = vec2((p.x - 0.5) * persp * 1.4 + look.x * persp * 0.18,
                        persp * 0.55 - t * (0.35 + pressed * 0.45) + uAudio.w * 0.05);
        vec2 grid = abs(fract(guv) - 0.5);
        float gridLine = 1.0 - smoothstep(0.0, 0.08, min(grid.x, grid.y));
        float fade = exp(-depth * 2.2);
        vec3 floorCol = mix(vec3(0.05, 0.01, 0.12), vec3(0.02, 0.0, 0.05), depth);

        // Pulse wave races down the floor on hold or tap
        float wave = pressed * exp(-abs(fract(depth * 1.6 - t * 0.8)) * 6.0);
        float tapWave = exp(-abs(depth - uRipple.z * 0.9) * 14.0) * exp(-uRipple.z * 1.8) * uRipple.w * uTilt.w;
        vec3 gridCol = mix(vec3(0.15, 0.85, 1.0), vec3(1.0, 0.35, 0.85), clamp(tapWave, 0.0, 1.0))
                     * (0.8 + uAudio.z * 0.7 + (wave + tapWave) * 1.6);
        floorCol += gridCol * gridLine * fade;
        floorCol += vec3(1.0, 0.35, 0.65) * exp(-depth * 5.0) * (0.25 + uAudio.x * 0.3 + tapWave * 0.4);
        float horAA = smoothstep(horizon - 0.004, horizon + 0.004, p.y);
        col = mix(floorCol, col, horAA);
    }

    // Touch glow
    vec2 md2 = q - vec2(mp.x * aspect, mp.y);
    col += vec3(1.0, 0.5, 0.8) * exp(-dot(md2, md2) * 30.0) * (onDisplay * 0.25 + pressed * 0.55);

    vec2 vc = p - 0.5;
    col *= clamp(1.0 - dot(vc * vec2(aspect * 0.6, 1.0), vc * vec2(aspect * 0.6, 1.0)) * 0.5, 0.0, 1.0);
    float dither = (hash21(floor(vUv * uViewport.xy)) - 0.5) * (1.0 / 255.0);
    gl_FragColor = vec4(clamp(col + dither, 0.0, 1.0) * uTint.rgb, 1.0);
}
