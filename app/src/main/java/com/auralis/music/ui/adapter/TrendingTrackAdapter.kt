package com.auralis.music.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.auralis.music.R
import com.auralis.music.core.model.Track
import com.auralis.music.databinding.ItemTrackTrendingCardBinding

class TrendingTrackAdapter(
    private val onTrackClick: (Track) -> Unit,
    private val onPlayClick: (Track) -> Unit
) : ListAdapter<Track, TrendingTrackAdapter.TrendingViewHolder>(TrackDiff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TrendingViewHolder {
        val binding = ItemTrackTrendingCardBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return TrendingViewHolder(binding)
    }

    override fun onBindViewHolder(holder: TrendingViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class TrendingViewHolder(
        private val binding: ItemTrackTrendingCardBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(track: Track) {
            binding.tvTrendingTitle.text = track.displayTitle
            binding.tvTrendingArtist.text = track.artistName

            binding.ivTrendingCover.load(track.coverImageUrl) {
                crossfade(true)
                placeholder(R.drawable.ic_music_note)
                error(R.drawable.ic_music_note)
            }

            binding.root.setOnClickListener {
                onTrackClick(track)
            }

            binding.btnTrendingPlay.setOnClickListener {
                onPlayClick(track)
            }
        }
    }

    object TrackDiff : DiffUtil.ItemCallback<Track>() {
        override fun areItemsTheSame(oldItem: Track, newItem: Track): Boolean = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: Track, newItem: Track): Boolean = oldItem == newItem
    }
}
