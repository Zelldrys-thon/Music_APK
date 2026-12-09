package com.auralis.music.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.auralis.music.R
import com.auralis.music.core.model.Playlist
import com.auralis.music.databinding.ItemHomePlaylistCardBinding
import com.auralis.music.ui.common.UiAnimations

class HomePlaylistAdapter(
    private val onPlaylistClick: (Playlist) -> Unit
) : ListAdapter<Playlist, HomePlaylistAdapter.HomePlaylistViewHolder>(PlaylistDiff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): HomePlaylistViewHolder {
        val binding = ItemHomePlaylistCardBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return HomePlaylistViewHolder(binding)
    }

    override fun onBindViewHolder(holder: HomePlaylistViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class HomePlaylistViewHolder(
        private val binding: ItemHomePlaylistCardBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(playlist: Playlist) {
            binding.tvHomePlaylistTitle.text = playlist.title
            binding.tvHomePlaylistCount.text = "${playlist.trackCount} lagu"

            if (playlist.coverImageUrl.isNotBlank()) {
                binding.ivHomePlaylistCover.load(playlist.coverImageUrl) {
                    crossfade(true)
                    placeholder(R.drawable.ic_playlist)
                    error(R.drawable.ic_playlist)
                }
            } else {
                binding.ivHomePlaylistCover.setImageResource(R.drawable.ic_playlist)
            }

            UiAnimations.applyPressFeedback(binding.root)
            binding.root.setOnClickListener { onPlaylistClick(playlist) }
        }
    }

    object PlaylistDiff : DiffUtil.ItemCallback<Playlist>() {
        override fun areItemsTheSame(oldItem: Playlist, newItem: Playlist): Boolean = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: Playlist, newItem: Playlist): Boolean = oldItem == newItem
    }
}
