package com.auralis.music.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.auralis.music.R
import com.auralis.music.core.model.Track
import com.auralis.music.databinding.ItemTrackRowBinding

class TrackRowAdapter(
    private val onTrackClick: (Track) -> Unit,
    private val onFavoriteToggle: (Track) -> Unit,
    private val onMoreOptionsClick: (Track) -> Unit
) : ListAdapter<Track, TrackRowAdapter.TrackRowViewHolder>(TrackDiff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TrackRowViewHolder {
        val binding = ItemTrackRowBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return TrackRowViewHolder(binding)
    }

    override fun onBindViewHolder(holder: TrackRowViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class TrackRowViewHolder(
        private val binding: ItemTrackRowBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(track: Track) {
            binding.tvTrackTitle.text = track.title
            binding.tvTrackArtist.text = "${track.artistName} • ${track.genre}"

            binding.ivTrackCover.load(track.coverImageUrl) {
                crossfade(true)
                placeholder(R.drawable.ic_music_note)
                error(R.drawable.ic_music_note)
            }

            val favIcon = if (track.isFavorite) R.drawable.ic_heart_filled else R.drawable.ic_heart_outline
            binding.btnTrackFavorite.setImageResource(favIcon)

            binding.btnTrackFavorite.setOnClickListener {
                onFavoriteToggle(track)
            }

            binding.btnTrackMore.setOnClickListener {
                onMoreOptionsClick(track)
            }

            binding.root.setOnClickListener {
                onTrackClick(track)
            }
        }
    }

    object TrackDiff : DiffUtil.ItemCallback<Track>() {
        override fun areItemsTheSame(oldItem: Track, newItem: Track): Boolean = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: Track, newItem: Track): Boolean = oldItem == newItem
    }
}
