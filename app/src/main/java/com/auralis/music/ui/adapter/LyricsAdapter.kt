package com.auralis.music.ui.adapter

import android.graphics.Color
import android.graphics.Typeface
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.auralis.music.data.repository.LyricLine
import com.auralis.music.databinding.ItemLyricLineBinding

class LyricsAdapter(
    private val onLineClick: (LyricLine) -> Unit
) : RecyclerView.Adapter<LyricsAdapter.LyricViewHolder>() {

    private var lines: List<LyricLine> = emptyList()
    private var isSynced: Boolean = false
    private var activeIndex: Int = -1
    private var accentColor: Int = Color.parseColor("#00E599")

    fun submitLyrics(newLines: List<LyricLine>, synced: Boolean) {
        lines = newLines
        isSynced = synced
        activeIndex = -1
        notifyDataSetChanged()
    }

    fun setAccentColor(color: Int) {
        if (accentColor != color) {
            accentColor = color
            notifyDataSetChanged()
        }
    }

    fun updateActiveIndex(index: Int): Boolean {
        if (!isSynced || index == activeIndex) return false
        val prev = activeIndex
        activeIndex = index
        if (prev in lines.indices) notifyItemChanged(prev)
        if (activeIndex in lines.indices) notifyItemChanged(activeIndex)
        return true
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): LyricViewHolder {
        val binding = ItemLyricLineBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return LyricViewHolder(binding)
    }

    override fun onBindViewHolder(holder: LyricViewHolder, position: Int) {
        holder.bind(lines[position], position)
    }

    override fun getItemCount(): Int = lines.size

    inner class LyricViewHolder(
        private val binding: ItemLyricLineBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(line: LyricLine, position: Int) {
            binding.tvLyricLine.text = line.text
            if (isSynced) {
                val isActive = position == activeIndex
                binding.tvLyricLine.alpha = if (isActive) 1f else 0.42f
                binding.tvLyricLine.textSize = if (isActive) 19f else 16f
                binding.tvLyricLine.setTypeface(null, if (isActive) Typeface.BOLD else Typeface.NORMAL)
                binding.tvLyricLine.setTextColor(if (isActive) Color.WHITE else Color.parseColor("#CBD5E1"))
                binding.tvLyricLine.setOnClickListener { onLineClick(line) }
            } else {
                binding.tvLyricLine.alpha = 0.88f
                binding.tvLyricLine.textSize = 16f
                binding.tvLyricLine.setTypeface(null, Typeface.NORMAL)
                binding.tvLyricLine.setTextColor(Color.WHITE)
                binding.tvLyricLine.setOnClickListener(null)
            }
        }
    }
}
