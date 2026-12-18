package com.m7wall.livewallpaper.ui

import android.graphics.BitmapFactory
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.m7wall.livewallpaper.R
import com.m7wall.livewallpaper.data.WallpaperItem
import com.m7wall.livewallpaper.data.WallpaperType
import com.m7wall.livewallpaper.databinding.ItemWallpaperCardBinding
import java.io.File

class WallpaperAdapter(
    private val onClick: (WallpaperItem) -> Unit,
    private val onToggleFavorite: (WallpaperItem) -> Unit,
    private val onDelete: (WallpaperItem) -> Unit
) : RecyclerView.Adapter<WallpaperAdapter.VH>() {

    private var items: List<WallpaperItem> = emptyList()
    private var activeId: String = ""

    fun submitList(newItems: List<WallpaperItem>, newActiveId: String) {
        items = newItems
        activeId = newActiveId
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemWallpaperCardBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return VH(binding)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        holder.bind(items[position], items[position].id == activeId)
    }

    override fun getItemCount(): Int = items.size

    inner class VH(private val binding: ItemWallpaperCardBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(item: WallpaperItem, isActive: Boolean) {
            val ctx = binding.root.context
            binding.tvTitle.text = item.title
            binding.tvSubtitle.text = item.subtitle
            binding.tvTypeBadge.text = if (item.type == WallpaperType.VIDEO) "VIDEO" else "SHADER"

            // Preview image or shader gradient
            val thumb = item.thumbnailPath?.let { File(it) }
            if (thumb != null && thumb.exists()) {
                val bmp = BitmapFactory.decodeFile(thumb.absolutePath)
                if (bmp != null) {
                    binding.ivThumb.setImageBitmap(bmp)
                } else {
                    binding.ivThumb.setImageResource(R.drawable.preview_nebula)
                }
            } else {
                val res = when (item.id) {
                    "shader_anime_multiverse" -> R.drawable.preview_anime
                    "shader_nebula_drift" -> R.drawable.preview_nebula
                    "shader_synthwave_grid" -> R.drawable.preview_synthwave
                    "shader_cosmic_touch" -> R.drawable.preview_cosmic
                    else -> R.drawable.preview_nebula
                }
                binding.ivThumb.setImageResource(res)
            }

            // Active state highlight
            binding.tvActiveBadge.visibility = if (isActive) View.VISIBLE else View.GONE
            val strokeColor = if (isActive) R.color.status_active else R.color.border_subtle
            binding.cardRoot.strokeColor = ContextCompat.getColor(ctx, strokeColor)
            binding.cardRoot.strokeWidth = if (isActive) 3 else 1

            // Favorite star
            binding.btnFavorite.setImageResource(
                if (item.isFavorite) R.drawable.ic_star_filled else R.drawable.ic_star_outline
            )
            binding.btnFavorite.setOnClickListener { onToggleFavorite(item) }

            // Delete button for imported items
            binding.btnDelete.visibility = if (!item.isBuiltIn) View.VISIBLE else View.GONE
            binding.btnDelete.setOnClickListener { onDelete(item) }

            binding.cardRoot.setOnClickListener { onClick(item) }
        }
    }
}
