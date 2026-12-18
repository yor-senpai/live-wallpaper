package com.m7wall.livewallpaper.data

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class WallpaperRepository(context: Context) {

    private val appContext = context.applicationContext
    val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val wallpapersDir = File(appContext.filesDir, "wallpapers").apply { mkdirs() }
    private val thumbsDir = File(appContext.filesDir, "thumbs").apply { mkdirs() }

    fun getBuiltInWallpapers(): List<WallpaperItem> = listOf(
        WallpaperItem(
            id = "shader_anime_multiverse",
            title = "Anime Multiverse",
            subtitle = "Night ocean · Chakra orb · Fire wisps",
            type = WallpaperType.SHADER,
            source = "shaders/anime_multiverse.frag",
            isBuiltIn = true,
            accentColorHex = "#3FA2FF"
        ),
        WallpaperItem(
            id = "shader_nebula_drift",
            title = "Nebula Drift",
            subtitle = "Warped gas clouds · Parallax stars",
            type = WallpaperType.SHADER,
            source = "shaders/nebula_drift.frag",
            isBuiltIn = true,
            accentColorHex = "#B65DFF"
        ),
        WallpaperItem(
            id = "shader_synthwave_grid",
            title = "Synthwave Grid",
            subtitle = "Retro sunset · Scrolling neon floor",
            type = WallpaperType.SHADER,
            source = "shaders/synthwave_grid.frag",
            isBuiltIn = true,
            accentColorHex = "#FF5CA8"
        ),
        WallpaperItem(
            id = "shader_cosmic_touch",
            title = "Cosmic Touch",
            subtitle = "Interactive fluid vortex · Tap ripples",
            type = WallpaperType.SHADER,
            source = "shaders/cosmic_touch.frag",
            isBuiltIn = true,
            accentColorHex = "#24E3C9"
        )
    )

    fun getAllWallpapers(): List<WallpaperItem> {
        val favs = getFavorites()
        val builtIns = getBuiltInWallpapers().map { it.copy(isFavorite = it.id in favs) }
        val custom = loadCustomWallpapers().map { it.copy(isFavorite = it.id in favs) }
        return builtIns + custom
    }

    fun getWallpaperById(id: String?): WallpaperItem? {
        if (id == null) return getAllWallpapers().firstOrNull()
        return getAllWallpapers().firstOrNull { it.id == id }
    }

    fun getActiveWallpaper(): WallpaperItem {
        val activeId = prefs.getString(KEY_ACTIVE_ID, DEFAULT_ACTIVE_ID)
        val item = getWallpaperById(activeId)
        if (item != null) {
            if (item.isBuiltIn || File(item.source).exists()) return item
        }
        return getBuiltInWallpapers().first()
    }

    fun loadShaderSource(item: WallpaperItem): String? {
        return try {
            if (item.isBuiltIn) {
                appContext.assets.open(item.source).bufferedReader().use { it.readText() }
            } else {
                val f = File(item.source)
                if (f.exists()) f.readText() else null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun toggleFavorite(id: String): Boolean {
        val favs = getFavorites().toMutableSet()
        val nowFav = if (id in favs) {
            favs.remove(id)
            false
        } else {
            favs.add(id)
            true
        }
        prefs.edit().putStringSet(KEY_FAVORITES, favs).apply()
        return nowFav
    }

    private fun getFavorites(): Set<String> =
        prefs.getStringSet(KEY_FAVORITES, emptySet())?.toSet() ?: emptySet()

    fun getSettings(): AppSettings = AppSettings(
        activeWallpaperId = prefs.getString(KEY_ACTIVE_ID, DEFAULT_ACTIVE_ID) ?: DEFAULT_ACTIVE_ID,
        scaleMode = ScaleMode.fromName(prefs.getString(KEY_SCALE_MODE, ScaleMode.FILL.name)),
        audioMode = AudioMode.fromName(prefs.getString(KEY_AUDIO_MODE, AudioMode.OFF.name)),
        tintR = prefs.getFloat(KEY_TINT_R, 1.0f).coerceIn(0.2f, 1.0f),
        tintG = prefs.getFloat(KEY_TINT_G, 1.0f).coerceIn(0.2f, 1.0f),
        tintB = prefs.getFloat(KEY_TINT_B, 1.0f).coerceIn(0.2f, 1.0f),
        speed = prefs.getFloat(KEY_SPEED, 1.0f).coerceIn(0.2f, 2.5f),
        touchInteractive = prefs.getBoolean(KEY_TOUCH_INTERACTIVE, true),
        rippleStrength = prefs.getFloat(KEY_RIPPLE_STRENGTH, 1.0f).coerceIn(0.0f, 1.5f),
        tiltParallax = prefs.getBoolean(KEY_TILT_PARALLAX, true),
        launcherParallax = prefs.getBoolean(KEY_LAUNCHER_PARALLAX, true),
        videoMuted = prefs.getBoolean(KEY_VIDEO_MUTED, true),
        fpsCap = prefs.getInt(KEY_FPS_CAP, 60),
        pauseOnPowerSave = prefs.getBoolean(KEY_PAUSE_POWER_SAVE, true),
        pauseOnLowBattery = prefs.getBoolean(KEY_PAUSE_LOW_BATTERY, true)
    )

    fun saveSettings(settings: AppSettings) {
        prefs.edit()
            .putString(KEY_ACTIVE_ID, settings.activeWallpaperId)
            .putString(KEY_SCALE_MODE, settings.scaleMode.name)
            .putString(KEY_AUDIO_MODE, settings.audioMode.name)
            .putFloat(KEY_TINT_R, settings.tintR)
            .putFloat(KEY_TINT_G, settings.tintG)
            .putFloat(KEY_TINT_B, settings.tintB)
            .putFloat(KEY_SPEED, settings.speed)
            .putBoolean(KEY_TOUCH_INTERACTIVE, settings.touchInteractive)
            .putFloat(KEY_RIPPLE_STRENGTH, settings.rippleStrength)
            .putBoolean(KEY_TILT_PARALLAX, settings.tiltParallax)
            .putBoolean(KEY_LAUNCHER_PARALLAX, settings.launcherParallax)
            .putBoolean(KEY_VIDEO_MUTED, settings.videoMuted)
            .putInt(KEY_FPS_CAP, settings.fpsCap)
            .putBoolean(KEY_PAUSE_POWER_SAVE, settings.pauseOnPowerSave)
            .putBoolean(KEY_PAUSE_LOW_BATTERY, settings.pauseOnLowBattery)
            .apply()
        notifyWallpaperChanged()
    }

    fun setActiveWallpaper(id: String) {
        prefs.edit().putString(KEY_ACTIVE_ID, id).apply()
        notifyWallpaperChanged()
    }

    fun resetDefaults() {
        val custom = prefs.getString(KEY_CUSTOM_ITEMS, null)
        val favs = prefs.getStringSet(KEY_FAVORITES, emptySet())
        prefs.edit().clear()
            .putString(KEY_CUSTOM_ITEMS, custom)
            .putStringSet(KEY_FAVORITES, favs)
            .apply()
        notifyWallpaperChanged()
    }

    fun importVideo(uri: Uri): Result<WallpaperItem> = runCatching {
        val displayName = queryDisplayName(uri) ?: "video_${System.currentTimeMillis()}.mp4"
        val ext = displayName.substringAfterLast('.', "mp4").lowercase()
        val id = "vid_${UUID.randomUUID().toString().take(8)}"
        val destFile = File(wallpapersDir, "$id.$ext")

        appContext.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(destFile).use { output ->
                input.copyTo(output, bufferSize = 64 * 1024)
            }
        } ?: error("Unable to open selected video file.")

        if (!destFile.exists() || destFile.length() == 0L) {
            destFile.delete()
            error("Imported file is empty.")
        }

        // Validate media decodability & capture thumbnail before adding to library
        val thumbFile = File(thumbsDir, "$id.jpg")
        val retriever = MediaMetadataRetriever()
        var subtitle = "Custom video wallpaper"
        try {
            retriever.setDataSource(destFile.absolutePath)
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val secs = (durationMs / 1000L)
            subtitle = if (width != null && height != null) {
                "${width}×${height} · ${secs}s · ${ext.uppercase()}"
            } else {
                "${secs}s · ${ext.uppercase()}"
            }
            val frame = retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.frameAtTime
            if (frame != null) {
                val scaled = scaleDownBitmap(frame, 480)
                FileOutputStream(thumbFile).use { out ->
                    scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
                }
                if (scaled != frame) scaled.recycle()
                frame.recycle()
            } else {
                destFile.delete()
                error("Could not decode a video frame. Try MP4 (H.264) or WebM.")
            }
        } catch (e: Exception) {
            destFile.delete()
            thumbFile.delete()
            throw e
        } finally {
            runCatching { retriever.release() }
        }

        val cleanTitle = displayName.substringBeforeLast('.').replace('_', ' ').replace('-', ' ')
            .ifBlank { "Custom Video" }
        val item = WallpaperItem(
            id = id,
            title = cleanTitle,
            subtitle = subtitle,
            type = WallpaperType.VIDEO,
            source = destFile.absolutePath,
            isBuiltIn = false,
            thumbnailPath = thumbFile.takeIf { it.exists() }?.absolutePath,
            accentColorHex = "#4CC9F0"
        )
        saveCustomWallpapers(loadCustomWallpapers() + item)
        item
    }

    fun importShader(uri: Uri): Result<WallpaperItem> = runCatching {
        val displayName = queryDisplayName(uri) ?: "custom_shader.frag"
        val text = appContext.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            ?: error("Unable to read selected shader file.")

        if (!text.contains("main") || text.length < 20) {
            error("Invalid GLSL fragment shader (missing main() function).")
        }

        val id = "shd_${UUID.randomUUID().toString().take(8)}"
        val destFile = File(wallpapersDir, "$id.frag")
        destFile.writeText(text)

        val cleanTitle = displayName.substringBeforeLast('.').replace('_', ' ').replace('-', ' ')
            .ifBlank { "Custom Shader" }
        val item = WallpaperItem(
            id = id,
            title = cleanTitle,
            subtitle = "Custom GLSL shader",
            type = WallpaperType.SHADER,
            source = destFile.absolutePath,
            isBuiltIn = false,
            accentColorHex = "#FF9E44"
        )
        saveCustomWallpapers(loadCustomWallpapers() + item)
        item
    }

    fun deleteCustomWallpaper(id: String) {
        val list = loadCustomWallpapers()
        val target = list.firstOrNull { it.id == id } ?: return
        runCatching { File(target.source).delete() }
        target.thumbnailPath?.let { runCatching { File(it).delete() } }
        saveCustomWallpapers(list.filterNot { it.id == id })

        if (prefs.getString(KEY_ACTIVE_ID, DEFAULT_ACTIVE_ID) == id) {
            setActiveWallpaper(DEFAULT_ACTIVE_ID)
        }
    }

    fun notifyWallpaperChanged() {
        val intent = Intent(ACTION_CONFIG_CHANGED).apply {
            setPackage(appContext.packageName)
        }
        appContext.sendBroadcast(intent)
    }

    private fun loadCustomWallpapers(): List<WallpaperItem> {
        val raw = prefs.getString(KEY_CUSTOM_ITEMS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val source = obj.getString("source")
                    if (!File(source).exists()) continue
                    add(
                        WallpaperItem(
                            id = obj.getString("id"),
                            title = obj.getString("title"),
                            subtitle = obj.optString("subtitle", "Custom wallpaper"),
                            type = runCatching {
                                WallpaperType.valueOf(obj.getString("type"))
                            }.getOrDefault(WallpaperType.VIDEO),
                            source = source,
                            isBuiltIn = false,
                            thumbnailPath = obj.optString("thumbnailPath").ifBlank { null },
                            accentColorHex = obj.optString("accentColorHex", "#5B8CFF")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveCustomWallpapers(items: List<WallpaperItem>) {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("subtitle", item.subtitle)
                    put("type", item.type.name)
                    put("source", item.source)
                    put("thumbnailPath", item.thumbnailPath ?: "")
                    put("accentColorHex", item.accentColorHex)
                }
            )
        }
        prefs.edit().putString(KEY_CUSTOM_ITEMS, arr.toString()).apply()
    }

    private fun queryDisplayName(uri: Uri): String? {
        return try {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        } catch (_: Exception) {
            null
        }
    }

    private fun scaleDownBitmap(src: Bitmap, maxWidth: Int): Bitmap {
        if (src.width <= maxWidth) return src
        val ratio = maxWidth.toFloat() / src.width.toFloat()
        val targetH = (src.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, maxWidth, targetH, true)
    }

    companion object {
        const val PREFS_NAME = "m7wall_prefs"
        const val ACTION_CONFIG_CHANGED = "com.m7wall.livewallpaper.ACTION_CONFIG_CHANGED"
        const val DEFAULT_ACTIVE_ID = "shader_anime_multiverse"

        private const val KEY_ACTIVE_ID = "active_wallpaper_id"
        private const val KEY_CUSTOM_ITEMS = "custom_items"
        private const val KEY_FAVORITES = "favorites"
        private const val KEY_SCALE_MODE = "scale_mode"
        private const val KEY_AUDIO_MODE = "audio_mode"
        private const val KEY_TINT_R = "tint_r"
        private const val KEY_TINT_G = "tint_g"
        private const val KEY_TINT_B = "tint_b"
        private const val KEY_SPEED = "speed"
        private const val KEY_TOUCH_INTERACTIVE = "touch_interactive"
        private const val KEY_RIPPLE_STRENGTH = "ripple_strength"
        private const val KEY_TILT_PARALLAX = "tilt_parallax"
        private const val KEY_LAUNCHER_PARALLAX = "launcher_parallax"
        private const val KEY_VIDEO_MUTED = "video_muted"
        private const val KEY_FPS_CAP = "fps_cap"
        private const val KEY_PAUSE_POWER_SAVE = "pause_power_save"
        private const val KEY_PAUSE_LOW_BATTERY = "pause_low_battery"
    }
}
