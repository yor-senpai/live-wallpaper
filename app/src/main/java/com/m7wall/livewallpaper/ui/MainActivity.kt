package com.m7wall.livewallpaper.ui

import android.Manifest
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import com.m7wall.livewallpaper.R
import com.m7wall.livewallpaper.data.AppSettings
import com.m7wall.livewallpaper.data.AudioMode
import com.m7wall.livewallpaper.data.ScaleMode
import com.m7wall.livewallpaper.data.WallpaperItem
import com.m7wall.livewallpaper.data.WallpaperRepository
import com.m7wall.livewallpaper.data.WallpaperType
import com.m7wall.livewallpaper.databinding.ActivityMainBinding
import com.m7wall.livewallpaper.service.M7WallpaperService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var repo: WallpaperRepository
    private lateinit var adapter: WallpaperAdapter

    private var currentFilter = Filter.ALL
    private var searchQuery = ""
    private var bindingControls = false

    private enum class Filter { ALL, SHADERS, VIDEOS, FAVORITES }

    private val importVideoLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) handleVideoImport(uri)
        }

    private val importShaderLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) handleShaderImport(uri)
        }

    private val micPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val current = repo.getSettings()
            if (granted) {
                val updated = current.copy(audioMode = AudioMode.MIC)
                repo.saveSettings(updated)
                binding.customizePreview.updateSettings(updated)
                Toast.makeText(this, "Audio Visualizer enabled!", Toast.LENGTH_SHORT).show()
            } else {
                val updated = current.copy(audioMode = AudioMode.DEMO)
                repo.saveSettings(updated)
                binding.customizePreview.updateSettings(updated)
                binding.chipAudioDemo.isChecked = true
                Toast.makeText(
                    this,
                    "Mic permission denied — switched to Demo Pulse mode.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        repo = WallpaperRepository(this)
        setupHeader()
        setupLibraryTab()
        setupCustomizeTab()
        setupSettingsTab()
        setupBottomNav()
        refreshLibrary()
        syncControlsFromSettings()
    }

    override fun onResume() {
        super.onResume()
        updateServiceStatusPill()
        refreshLibrary()
        syncControlsFromSettings()
        if (binding.pageCustomize.visibility == View.VISIBLE) {
            binding.customizePreview.setWallpaper(repo.getActiveWallpaper())
            binding.customizePreview.onResume()
        }
    }

    override fun onPause() {
        binding.customizePreview.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        binding.customizePreview.stopResources()
        super.onDestroy()
    }

    private fun setupHeader() {
        binding.tvStatusPill.setOnClickListener {
            launchWallpaperPicker()
        }
    }

    private fun updateServiceStatusPill() {
        val component = ComponentName(this, M7WallpaperService::class.java)
        val isActive = WallpaperManager.getInstance(this).wallpaperInfo?.component == component
        if (isActive) {
            binding.tvStatusPill.text = getString(R.string.wallpaper_active)
            binding.tvStatusPill.setBackgroundResource(R.drawable.bg_pill_active)
            binding.tvStatusPill.setTextColor(ContextCompat.getColor(this, R.color.status_active))
        } else {
            binding.tvStatusPill.text = getString(R.string.wallpaper_not_set)
            binding.tvStatusPill.setBackgroundResource(R.drawable.bg_pill)
            binding.tvStatusPill.setTextColor(ContextCompat.getColor(this, R.color.accent_blue))
        }
    }

    private fun setupBottomNav() {
        binding.bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_library -> {
                    binding.pageLibrary.visibility = View.VISIBLE
                    binding.pageCustomize.visibility = View.GONE
                    binding.pageSettings.visibility = View.GONE
                    binding.fabImport.show()
                    binding.customizePreview.onPause()
                    refreshLibrary()
                    true
                }
                R.id.nav_customize -> {
                    binding.pageLibrary.visibility = View.GONE
                    binding.pageCustomize.visibility = View.VISIBLE
                    binding.pageSettings.visibility = View.GONE
                    binding.fabImport.hide()
                    syncControlsFromSettings()
                    binding.customizePreview.setWallpaper(repo.getActiveWallpaper())
                    binding.customizePreview.onResume()
                    true
                }
                R.id.nav_settings -> {
                    binding.pageLibrary.visibility = View.GONE
                    binding.pageCustomize.visibility = View.GONE
                    binding.pageSettings.visibility = View.VISIBLE
                    binding.fabImport.hide()
                    binding.customizePreview.onPause()
                    syncControlsFromSettings()
                    true
                }
                else -> false
            }
        }
    }

    private fun setupLibraryTab() {
        adapter = WallpaperAdapter(
            onClick = { item ->
                val intent = Intent(this, PreviewActivity::class.java).apply {
                    putExtra(PreviewActivity.EXTRA_WALLPAPER_ID, item.id)
                }
                startActivity(intent)
            },
            onToggleFavorite = { item ->
                repo.toggleFavorite(item.id)
                refreshLibrary()
            },
            onDelete = { item ->
                confirmDelete(item)
            }
        )

        binding.rvWallpapers.layoutManager = GridLayoutManager(this, 2)
        binding.rvWallpapers.adapter = adapter

        binding.etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                searchQuery = s?.toString()?.trim().orEmpty()
                refreshLibrary()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        binding.chipGroupFilter.setOnCheckedStateChangeListener { _, checkedIds ->
            currentFilter = when (checkedIds.firstOrNull()) {
                R.id.chipShaders -> Filter.SHADERS
                R.id.chipVideos -> Filter.VIDEOS
                R.id.chipFavorites -> Filter.FAVORITES
                else -> Filter.ALL
            }
            refreshLibrary()
        }

        binding.fabImport.setOnClickListener { showImportDialog() }
    }

    private fun refreshLibrary() {
        val activeId = repo.getActiveWallpaper().id
        val q = searchQuery.lowercase(Locale.ROOT)
        val filtered = repo.getAllWallpapers().filter { item ->
            val matchesFilter = when (currentFilter) {
                Filter.ALL -> true
                Filter.SHADERS -> item.type == WallpaperType.SHADER
                Filter.VIDEOS -> item.type == WallpaperType.VIDEO
                Filter.FAVORITES -> item.isFavorite
            }
            val matchesSearch = q.isEmpty() ||
                item.title.lowercase(Locale.ROOT).contains(q) ||
                item.subtitle.lowercase(Locale.ROOT).contains(q)
            matchesFilter && matchesSearch
        }
        adapter.submitList(filtered, activeId)
        binding.tvEmptyState.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
        binding.rvWallpapers.visibility = if (filtered.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun showImportDialog() {
        val options = arrayOf(
            "Import Video (MP4 / WebM / MKV)",
            "Import Custom GLSL Shader (.frag / .glsl)"
        )
        AlertDialog.Builder(this)
            .setTitle("Import to Library")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> importVideoLauncher.launch(arrayOf("video/*"))
                    1 -> importShaderLauncher.launch(arrayOf("*/*"))
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun handleVideoImport(uri: Uri) {
        Toast.makeText(this, "Validating & importing video…", Toast.LENGTH_SHORT).show()
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) { repo.importVideo(uri) }
            result.onSuccess { item ->
                Toast.makeText(this@MainActivity, "Added: ${item.title}", Toast.LENGTH_SHORT).show()
                refreshLibrary()
            }.onFailure { err ->
                Toast.makeText(
                    this@MainActivity,
                    "Import failed: ${err.message ?: "Unsupported video"}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun handleShaderImport(uri: Uri) {
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) { repo.importShader(uri) }
            result.onSuccess { item ->
                Toast.makeText(this@MainActivity, "Added shader: ${item.title}", Toast.LENGTH_SHORT).show()
                refreshLibrary()
            }.onFailure { err ->
                Toast.makeText(
                    this@MainActivity,
                    "Shader import failed: ${err.message ?: "Invalid file"}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun confirmDelete(item: WallpaperItem) {
        AlertDialog.Builder(this)
            .setTitle("Delete ${item.title}?")
            .setMessage("This removes the imported file from M7Wallpaper.")
            .setPositiveButton("Delete") { _, _ ->
                repo.deleteCustomWallpaper(item.id)
                refreshLibrary()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun setupCustomizeTab() {
        binding.customizePreview.setWallpaper(repo.getActiveWallpaper())
        binding.btnCustomizeApply.setOnClickListener { launchWallpaperPicker() }

        binding.chipGroupScale.setOnCheckedStateChangeListener { _, checkedIds ->
            if (bindingControls) return@setOnCheckedStateChangeListener
            val mode = when (checkedIds.firstOrNull()) {
                R.id.chipFit -> ScaleMode.FIT
                R.id.chipStretch -> ScaleMode.STRETCH
                else -> ScaleMode.FILL
            }
            updateSettings { it.copy(scaleMode = mode) }
        }

        binding.sliderSpeed.addOnChangeListener { _, value, fromUser ->
            if (!fromUser || bindingControls) return@addOnChangeListener
            binding.tvSpeedLabel.text = String.format(Locale.US, "Animation Speed: %.1f×", value)
            updateSettings { it.copy(speed = value) }
        }

        binding.swTouchInteractive.setOnCheckedChangeListener { _, checked ->
            if (bindingControls) return@setOnCheckedChangeListener
            updateSettings { it.copy(touchInteractive = checked) }
        }

        binding.sliderRipple.addOnChangeListener { _, value, fromUser ->
            if (!fromUser || bindingControls) return@addOnChangeListener
            binding.tvRippleLabel.text = String.format(Locale.US, "Ripple Intensity: %.1f×", value)
            updateSettings { it.copy(rippleStrength = value) }
        }

        binding.swTiltParallax.setOnCheckedChangeListener { _, checked ->
            if (bindingControls) return@setOnCheckedChangeListener
            updateSettings { it.copy(tiltParallax = checked) }
        }

        binding.swVideoMuted.setOnCheckedChangeListener { _, checked ->
            if (bindingControls) return@setOnCheckedChangeListener
            updateSettings { it.copy(videoMuted = checked) }
        }

        binding.chipGroupAudio.setOnCheckedStateChangeListener { _, checkedIds ->
            if (bindingControls) return@setOnCheckedStateChangeListener
            when (checkedIds.firstOrNull()) {
                R.id.chipAudioMic -> {
                    val hasMic = ContextCompat.checkSelfPermission(
                        this,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    if (hasMic) {
                        updateSettings { it.copy(audioMode = AudioMode.MIC) }
                    } else {
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                }
                R.id.chipAudioDemo -> updateSettings { it.copy(audioMode = AudioMode.DEMO) }
                else -> updateSettings { it.copy(audioMode = AudioMode.OFF) }
            }
        }

        binding.sliderTintR.addOnChangeListener { _, value, fromUser ->
            if (!fromUser || bindingControls) return@addOnChangeListener
            updateSettings { it.copy(tintR = value) }
        }
        binding.sliderTintG.addOnChangeListener { _, value, fromUser ->
            if (!fromUser || bindingControls) return@addOnChangeListener
            updateSettings { it.copy(tintG = value) }
        }
        binding.sliderTintB.addOnChangeListener { _, value, fromUser ->
            if (!fromUser || bindingControls) return@addOnChangeListener
            updateSettings { it.copy(tintB = value) }
        }

        binding.btnResetTint.setOnClickListener {
            updateSettings { it.copy(tintR = 1f, tintG = 1f, tintB = 1f) }
            syncControlsFromSettings()
        }
    }

    private fun setupSettingsTab() {
        binding.chipGroupFps.setOnCheckedStateChangeListener { _, checkedIds ->
            if (bindingControls) return@setOnCheckedStateChangeListener
            val fps = when (checkedIds.firstOrNull()) {
                R.id.chipFps30 -> 30
                R.id.chipFpsMax -> 0
                else -> 60
            }
            updateSettings { it.copy(fpsCap = fps) }
        }

        binding.swPausePowerSave.setOnCheckedChangeListener { _, checked ->
            if (bindingControls) return@setOnCheckedChangeListener
            updateSettings { it.copy(pauseOnPowerSave = checked) }
        }

        binding.swPauseLowBattery.setOnCheckedChangeListener { _, checked ->
            if (bindingControls) return@setOnCheckedChangeListener
            updateSettings { it.copy(pauseOnLowBattery = checked) }
        }

        binding.swLauncherParallax.setOnCheckedChangeListener { _, checked ->
            if (bindingControls) return@setOnCheckedChangeListener
            updateSettings { it.copy(launcherParallax = checked) }
        }

        binding.btnOpenGithub.setOnClickListener {
            runCatching {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(getString(R.string.about_github_url))))
            }
        }

        binding.btnResetSettings.setOnClickListener {
            repo.resetDefaults()
            syncControlsFromSettings()
            Toast.makeText(this, "Settings reset to defaults", Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val updated = transform(repo.getSettings())
        repo.saveSettings(updated)
        binding.customizePreview.updateSettings(updated)
    }

    private fun syncControlsFromSettings() {
        val s = repo.getSettings()
        bindingControls = true
        when (s.scaleMode) {
            ScaleMode.FILL -> binding.chipFill.isChecked = true
            ScaleMode.FIT -> binding.chipFit.isChecked = true
            ScaleMode.STRETCH -> binding.chipStretch.isChecked = true
        }
        binding.sliderSpeed.value = s.speed
        binding.tvSpeedLabel.text = String.format(Locale.US, "Animation Speed: %.1f×", s.speed)
        binding.swTouchInteractive.isChecked = s.touchInteractive
        binding.sliderRipple.value = s.rippleStrength
        binding.tvRippleLabel.text = String.format(Locale.US, "Ripple Intensity: %.1f×", s.rippleStrength)
        binding.swTiltParallax.isChecked = s.tiltParallax
        binding.swVideoMuted.isChecked = s.videoMuted
        when (s.audioMode) {
            AudioMode.OFF -> binding.chipAudioOff.isChecked = true
            AudioMode.MIC -> binding.chipAudioMic.isChecked = true
            AudioMode.DEMO -> binding.chipAudioDemo.isChecked = true
        }
        binding.sliderTintR.value = s.tintR
        binding.sliderTintG.value = s.tintG
        binding.sliderTintB.value = s.tintB

        when (s.fpsCap) {
            30 -> binding.chipFps30.isChecked = true
            0 -> binding.chipFpsMax.isChecked = true
            else -> binding.chipFps60.isChecked = true
        }
        binding.swPausePowerSave.isChecked = s.pauseOnPowerSave
        binding.swPauseLowBattery.isChecked = s.pauseOnLowBattery
        binding.swLauncherParallax.isChecked = s.launcherParallax
        binding.customizePreview.updateSettings(s)
        bindingControls = false
    }

    private fun launchWallpaperPicker() {
        val component = ComponentName(this, M7WallpaperService::class.java)
        try {
            val intent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
                putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, component)
            }
            startActivity(intent)
        } catch (_: Exception) {
            runCatching {
                startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))
            }.onFailure {
                Toast.makeText(
                    this,
                    "Open your phone's Wallpaper settings and choose M7Wallpaper.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }
}
