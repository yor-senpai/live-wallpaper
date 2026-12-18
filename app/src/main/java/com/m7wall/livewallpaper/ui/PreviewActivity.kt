package com.m7wall.livewallpaper.ui

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.m7wall.livewallpaper.R
import com.m7wall.livewallpaper.data.ScaleMode
import com.m7wall.livewallpaper.data.WallpaperRepository
import com.m7wall.livewallpaper.databinding.ActivityPreviewBinding
import com.m7wall.livewallpaper.service.M7WallpaperService
import java.util.Locale

class PreviewActivity : AppCompatActivity() {

    private lateinit var binding: ActivityPreviewBinding
    private lateinit var repo: WallpaperRepository
    private var wallpaperId: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPreviewBinding.inflate(layoutInflater)
        setContentView(binding.root)

        repo = WallpaperRepository(this)
        wallpaperId = intent.getStringExtra(EXTRA_WALLPAPER_ID)
            ?: repo.getActiveWallpaper().id

        val item = repo.getWallpaperById(wallpaperId) ?: repo.getActiveWallpaper()
        var settings = repo.getSettings()

        binding.tvPreviewTitle.text = item.title
        binding.tvPreviewSubtitle.text = item.subtitle
        binding.fullPreview.setWallpaper(item)
        binding.fullPreview.updateSettings(settings)
        binding.fullPreview.onShaderError = { msg ->
            Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
        }

        // Initial control state
        binding.sliderPreviewSpeed.value = settings.speed
        binding.tvPreviewSpeed.text = String.format(Locale.US, "Speed %.1f×", settings.speed)
        when (settings.scaleMode) {
            ScaleMode.FILL -> binding.chipPreviewFill.isChecked = true
            ScaleMode.FIT -> binding.chipPreviewFit.isChecked = true
            ScaleMode.STRETCH -> binding.chipPreviewStretch.isChecked = true
        }

        binding.sliderPreviewSpeed.addOnChangeListener { _, value, fromUser ->
            if (!fromUser) return@addOnChangeListener
            binding.tvPreviewSpeed.text = String.format(Locale.US, "Speed %.1f×", value)
            settings = settings.copy(speed = value)
            binding.fullPreview.updateSettings(settings)
            repo.saveSettings(settings)
        }

        binding.chipGroupPreviewScale.setOnCheckedStateChangeListener { _, checkedIds ->
            val mode = when (checkedIds.firstOrNull()) {
                R.id.chipPreviewFit -> ScaleMode.FIT
                R.id.chipPreviewStretch -> ScaleMode.STRETCH
                else -> ScaleMode.FILL
            }
            settings = settings.copy(scaleMode = mode)
            binding.fullPreview.updateSettings(settings)
            repo.saveSettings(settings)
        }

        binding.btnBack.setOnClickListener { finish() }

        binding.btnSetActiveOnly.setOnClickListener {
            repo.setActiveWallpaper(item.id)
            Toast.makeText(this, "${item.title} set as active", Toast.LENGTH_SHORT).show()
        }

        binding.btnApplyLive.setOnClickListener {
            repo.setActiveWallpaper(item.id)
            launchWallpaperPicker()
        }
    }

    private fun launchWallpaperPicker() {
        val component = ComponentName(this, M7WallpaperService::class.java)
        val wm = WallpaperManager.getInstance(this)
        val alreadyActive = wm.wallpaperInfo?.component == component
        if (alreadyActive) {
            Toast.makeText(this, "Live wallpaper updated!", Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        try {
            val intent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
                putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, component)
            }
            startActivity(intent)
        } catch (_: Exception) {
            runCatching {
                startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))
            }.onFailure {
                Toast.makeText(this, "Open system Wallpaper settings to apply M7Wallpaper.", Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        binding.fullPreview.onResume()
    }

    override fun onPause() {
        binding.fullPreview.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        binding.fullPreview.stopResources()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_WALLPAPER_ID = "extra_wallpaper_id"
    }
}
