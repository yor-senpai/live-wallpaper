// M7Wallpaper Android port: anime_multiverse.frag
// Night ocean under a ringed moon. Touch spawns a swirling chakra orb;
// hold to charge a rasengan-style energy ball with shockwave rings,
// and fire wisps orbit your touch point.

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
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash21(i), hash21(i + vec2(1.0, 0.0)), u.x),
               mix(hash21(i + vec2(0.0, 1.0)), hash21(i + vec2(1.0, 1.0)), u.x), u.y);
}

float fbm(vec2 p) {
    float v = 0.0;
    float amp = 0.5;
    for (int i = 0; i < 3; i++) {
        v += amp * noise(p);
        p = vec2(p.x * 0.8 - p.y * 0.6, p.x * 0.6 + p.y * 0.8) * 2.07 + vec2(1.3, 7.1);
        amp *= 0.5;
    }
    return v;
}

vec3 fireRamp(float temp) {
    temp = clamp(temp, 0.0, 1.0);
    vec3 c = mix(vec3(0.35, 0.03, 0.00), vec3(0.95, 0.35, 0.03), smoothstep(0.05, 0.45, temp));
    c = mix(c, vec3(1.0, 0.75, 0.25), smoothstep(0.45, 0.8, temp));
    return mix(c, vec3(1.0, 0.97, 0.88), smoothstep(0.8, 1.0, temp));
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
    vec2 parallax = vec2(uTilt.x * 0.025 + uTilt.z * 0.08, uTilt.y * 0.02);

    vec2 pd = vec2((p.x - mp.x) * aspect, p.y - mp.y);
    float md = length(pd);

    // Gravity lens pull while holding
    vec2 sp = p + parallax * 0.35;
    float lens = pressed * smoothstep(0.55, 0.0, md);
    sp += normalize(pd + 0.00001) * lens * lens * 0.05;

    // Tap shockwave distortion
    float rAge = uRipple.z;
    float rStr = uRipple.w * uTilt.w;
    vec2 rp = vec2((p.x - uRipple.x) * aspect, p.y - uRipple.y);
    float rd = length(rp);
    float rRadius = rAge * 0.75;
    float rDist = (rd - rRadius) * 20.0;
    float rRing = exp(-(rDist * rDist)) * exp(-rAge * 2.2) * rStr;
    sp += normalize(rp + 0.00001) * rRing * 0.015;

    // --- night sky + ocean ---
    float horizon = 0.36;
    vec2 q = vec2(sp.x * aspect, sp.y);
    float skyGrad = clamp((sp.y - horizon) / 0.64, 0.0, 1.0);
    vec3 col = mix(vec3(0.11, 0.14, 0.18), vec3(0.045, 0.06, 0.10), smoothstep(0.0, 0.4, skyGrad));
    col = mix(col, vec3(0.015, 0.02, 0.04), smoothstep(0.3, 1.0, skyGrad));

    // Ringed moon adapted for both portrait and landscape
    vec2 moonPos = vec2(aspect * 0.28 + parallax.x * 0.5, 0.76 + parallax.y * 0.4);
    float mDist = length(q - moonPos);
    float rings = abs(sin(mDist * 46.0));
    float ringLine = (1.0 - smoothstep(0.0, 0.10, rings)) * (1.0 - smoothstep(0.03, 0.22, mDist));
    col += vec3(0.30, 0.20, 0.50) * ringLine * 0.85;
    col += vec3(0.85, 0.88, 1.0) * (1.0 - smoothstep(0.045, 0.062, mDist)) * 0.95;
    col += vec3(0.35, 0.38, 0.55) * exp(-mDist * 6.0) * (0.55 + uAudio.x * 0.45);

    // Twinkling stars
    vec2 cell = floor((q + parallax * 0.2) * 160.0);
    float starRnd = hash21(cell);
    float star = step(0.996, starRnd) * smoothstep(0.30, 0.80, skyGrad);
    col += vec3(0.82, 0.88, 1.0) * star * (0.5 + 0.5 * sin(t * 2.0 + starRnd * 60.0)) * (1.0 + uAudio.z * 0.6);

    if (sp.y < horizon) {
        float depth = clamp((horizon - sp.y) / 0.36, 0.0, 1.0);
        float persp = 1.0 / (depth + 0.08);
        vec2 wuv = vec2(sp.x * persp * 1.4, persp * 2.2 + t * 0.55);
        float w1 = noise(wuv * vec2(1.5, 3.0));
        float w2 = noise(wuv * vec2(3.2, 6.5) - vec2(t * 0.3, 0.0));
        vec3 water = mix(vec3(0.05, 0.08, 0.12), vec3(0.01, 0.02, 0.04), depth);
        float crest = smoothstep(0.62, 0.85, w1 * 0.65 + w2 * 0.35) * (1.0 - depth * 0.8);
        water += vec3(0.30, 0.38, 0.50) * crest * 0.7;
        // Moonlight glitter path aligned beneath moon
        float glit = smoothstep(0.75, 0.98, noise(vec2(sp.x * 90.0, persp * 6.0 - t * 1.5)));
        water += vec3(0.45, 0.52, 0.70) * glit * exp(-abs(sp.x - 0.28) * 5.0) * (1.0 - depth);
        float horAA = smoothstep(horizon - 0.004, horizon + 0.004, sp.y);
        col = mix(water, col, horAA);
    }

    // Drifting mist over the horizon
    float mist = fbm(vec2(q.x * 1.6 + t * 0.03, sp.y * 5.0));
    col += vec3(0.10, 0.13, 0.18) * mist * smoothstep(0.25, 0.55, skyGrad) * (1.0 - skyGrad) * 0.55;

    // Gentle floating orb when idle, follows touch when active
    vec2 idlePos = vec2(0.5 + sin(t * 0.45) * 0.20, 0.46 + cos(t * 0.62) * 0.06);
    vec2 orbCenter = mix(idlePos, mp, onDisplay);
    vec2 od = vec2((p.x - orbCenter.x) * aspect, p.y - orbCenter.y);
    float om = length(od);

    float bass = uAudio.x;
    float orbPulse = 0.85 + 0.30 * sin(t * 6.0) + bass * 0.8;
    float orbR = mix(0.028, 0.085, pressed) * orbPulse;
    float ang = atan(od.y, od.x);
    float spiral = abs(sin(ang * 3.0 + om * 60.0 - t * (6.0 + pressed * 22.0)));
    float filaments = smoothstep(0.55, 0.95, spiral);
    float orbCore = smoothstep(orbR, orbR * 0.25, om);
    float orbGlow = exp(-om * om / max(orbR * orbR * 2.4, 0.00001));
    vec3 orbCol = mix(vec3(0.15, 0.5, 1.0), vec3(0.7, 0.95, 1.0), filaments);
    float orbVis = mix(0.45, 1.0, onDisplay);
    col += orbCol * orbGlow * (0.35 + pressed * 0.9) * orbVis;
    col = mix(col, orbCol * 1.2 + vec3(0.9), orbCore * (0.35 + pressed * 0.55) * filaments * orbVis);
    col += vec3(0.9, 0.98, 1.0) * exp(-om * om * 900.0) * (0.4 + pressed * 1.2) * orbVis;

    // Expanding shockwave rings while held
    float ringPhase = fract(t * 0.9 - om * 2.4);
    float ring = (1.0 - smoothstep(0.0, 0.03, abs(om - ringPhase * 0.4))) * pressed;
    col += vec3(0.55, 0.85, 1.0) * ring * (1.0 - ringPhase) * 1.2;

    // Tap shockwave glow
    col += vec3(0.45, 0.85, 1.0) * rRing * 1.1;

    // Fire wisps orbiting the orb
    for (int i = 0; i < 5; i++) {
        float fi = float(i);
        float speed = 2.2 + fi * 0.7;
        float radius = 0.035 + 0.016 * fract(fi * 0.37);
        float a = t * speed + fi * 1.2566;
        vec2 wispPos = vec2(cos(a) * radius, sin(a * 1.3) * radius) + od;
        float wd = length(wispPos);
        float wob = noise(vec2(ang * 2.0 + t * 3.0, om * 30.0 - t * 4.0));
        float flame = exp(-wd * wd * 1400.0) * (0.6 + 0.4 * wob);
        col += fireRamp(0.35 + 0.65 * exp(-wd * 18.0)) * flame * (0.65 + pressed * 1.0) * orbVis;
    }

    // Vignette, ACES tonemap, subtle dither
    vec2 vc = sp - 0.5;
    col *= clamp(1.0 - dot(vc * vec2(aspect, 1.0), vc * vec2(aspect, 1.0)) * 0.52, 0.0, 1.0);
    col = (col * (2.51 * col + 0.03)) / (col * (2.43 * col + 0.59) + 0.14);
    float dither = (hash21(floor(vUv * uViewport.xy)) - 0.5) * (1.0 / 255.0);
    gl_FragColor = vec4(clamp(col + dither, 0.0, 1.0) * uTint.rgb, 1.0);
}
