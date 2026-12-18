package com.m7wall.livewallpaper.data

enum class WallpaperType {
    SHADER,
    VIDEO
}

enum class ScaleMode(val label: String) {
    FILL("Fill"),
    FIT("Fit"),
    STRETCH("Stretch");

    companion object {
        fun fromName(value: String?): ScaleMode =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: FILL
    }
}

enum class AudioMode(val label: String) {
    OFF("Off"),
    MIC("Visualizer (Mic)"),
    DEMO("Demo Pulse");

    companion object {
        fun fromName(value: String?): AudioMode =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: OFF
    }
}

data class WallpaperItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val type: WallpaperType,
    /** For built-in shaders: asset path under assets/shaders/. For imported videos/shaders: absolute file path. */
    val source: String,
    val isBuiltIn: Boolean = false,
    val isFavorite: Boolean = false,
    val thumbnailPath: String? = null,
    val accentColorHex: String = "#5B8CFF"
)

data class AppSettings(
    val activeWallpaperId: String = "shader_anime_multiverse",
    val scaleMode: ScaleMode = ScaleMode.FILL,
    val audioMode: AudioMode = AudioMode.OFF,
    val tintR: Float = 1.0f,
    val tintG: Float = 1.0f,
    val tintB: Float = 1.0f,
    val speed: Float = 1.0f,
    val touchInteractive: Boolean = true,
    val rippleStrength: Float = 1.0f,
    val tiltParallax: Boolean = true,
    val launcherParallax: Boolean = true,
    val videoMuted: Boolean = true,
    /** 0 = display refresh rate, otherwise 30 or 60 */
    val fpsCap: Int = 60,
    val pauseOnPowerSave: Boolean = true,
    val pauseOnLowBattery: Boolean = true
)
