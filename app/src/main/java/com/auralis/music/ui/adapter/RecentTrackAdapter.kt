package com.auralis.music.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.auralis.music.R
import com.auralis.music.core.model.Track
import com.auralis.music.databinding.ItemRecentTrackCardBinding
import com.auralis.music.ui.common.UiAnimations

class RecentTrackAdapter(
    private val onTrackClick: (Track) -> Unit
) : ListAdapter<Track, RecentTrackAdapter.RecentViewHolder>(TrackDiff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecentViewHolder {
        val binding = ItemRecentTrackCardBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return RecentViewHolder(binding)
    }

    override fun onBindViewHolder(holder: RecentViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class RecentViewHolder(
        private val binding: ItemRecentTrackCardBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(track: Track) {
            binding.tvRecentTitle.text = track.displayTitle
            binding.tvRecentArtist.text = track.artistName

            binding.ivRecentCover.load(track.coverImageUrl) {
                crossfade(true)
                placeholder(R.drawable.ic_music_note)
                error(R.drawable.ic_music_note)
            }

            UiAnimations.applyPressFeedback(binding.root)
            binding.root.setOnClickListener { onTrackClick(track) }
        }
    }

    object TrackDiff : DiffUtil.ItemCallback<Track>() {
        override fun areItemsTheSame(oldItem: Track, newItem: Track): Boolean = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: Track, newItem: Track): Boolean = oldItem == newItem
    }
}
