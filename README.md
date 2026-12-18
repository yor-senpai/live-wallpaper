<div align="center">

<img src="app/src/main/res/drawable-nodpi/m7wall_logo.png" width="112" alt="M7Wallpaper logo">

# M7Wallpaper — Android Live Wallpaper

**Your phone, alive.** Native Android live wallpaper engine inspired by [M7Wall](https://github.com/aamir-dev7/M7Wall), rebuilt in Kotlin + OpenGL ES 2.0 with cloud APK builds via GitHub Actions.

</div>

## ✨ Features

- **4 Built-in Interactive Shaders (GLSL ES 2.0)**
  - **Anime Multiverse** — Night ocean under a ringed moon, swirling chakra orb, orbiting fire wisps, gravity lens & tap shockwaves
  - **Nebula Drift** — Domain-warped gas clouds, parallax star layers, shooting stars & touch halo
  - **Synthwave Grid** — Retro striped sunset, mountain silhouette & scrolling neon perspective floor with pulse waves
  - **Cosmic Touch** — Bonus interactive fluid energy vortex, double shockwave ripples & floating sparks
- **Custom Video Wallpapers** — Import MP4, WebM, or MKV videos with automatic validation, thumbnail generation, looping playback, Fit/Fill/Stretch scaling, and mute toggle
- **Custom Shader Import** — Import your own GLSL `.frag` / `.glsl` fragment shaders using the M7 uniform contract
- **Interactive Controls** — Touch drag & tap ripples, tilt/gyroscope parallax, home-screen swipe parallax, RGB color tint, and animation speed control
- **Audio-Reactive Mode** — Android Visualizer (optional mic permission) or Demo Pulse mode
- **Battery Friendly** — Zero CPU usage while hidden, configurable FPS cap (30 / 60 / Display Max), auto-pause in Battery Saver & below 20% battery

## 📥 Download APK

The APK is built automatically in the cloud via **GitHub Actions** (not locally on device):
- **Latest APK:** Go to the **Releases** tab on GitHub and download `M7Wallpaper-LiveWallpaper.apk`
- Or open **Actions → Build Android APK** to download the workflow artifact

## 🧩 Custom Shader Uniform Contract

```glsl
precision highp float;
varying vec2 vUv;
uniform vec4 uViewport; // xy = pixels, z = seconds, w = aspect
uniform vec4 uTint;     // rgb = tint multiplier
uniform vec4 uAudio;    // bass, low-mid, high-mid, overall
uniform vec4 uGeometry; // xy = canvas scale
uniform vec4 uMouse;    // xy = touch uv, z = pressed, w = active
uniform vec4 uRipple;   // xy = last tap uv, z = seconds since tap, w = strength
uniform vec4 uTilt;     // xy = tilt parallax, z = launcher offset, w = interactivity
```

## 📄 License

MIT License — ported from M7Wall's open-source concept and example shaders.
