package com.auralis.music.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.auralis.music.R
import com.auralis.music.core.model.Track
import com.auralis.music.databinding.ItemPlaylistTrackBinding

class PlaylistTrackAdapter(
    private val onTrackClick: (Track) -> Unit,
    private val onRemoveClick: (Track) -> Unit
) : ListAdapter<Track, PlaylistTrackAdapter.PlaylistTrackViewHolder>(TrackDiff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PlaylistTrackViewHolder {
        val binding = ItemPlaylistTrackBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return PlaylistTrackViewHolder(binding)
    }

    override fun onBindViewHolder(holder: PlaylistTrackViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class PlaylistTrackViewHolder(
        private val binding: ItemPlaylistTrackBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(track: Track) {
            binding.tvTrackTitle.text = track.title
            binding.tvTrackArtist.text = "${track.artistName} • ${track.genre}"
            binding.tvTrackDuration.text = track.formattedDuration

            binding.ivTrackCover.load(track.coverImageUrl) {
                crossfade(true)
                placeholder(R.drawable.ic_music_note)
                error(R.drawable.ic_music_note)
            }

            binding.root.setOnClickListener {
                onTrackClick(track)
            }

            binding.btnRemoveTrack.setOnClickListener {
                onRemoveClick(track)
            }
        }
    }

    object TrackDiff : DiffUtil.ItemCallback<Track>() {
        override fun areItemsTheSame(oldItem: Track, newItem: Track): Boolean = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: Track, newItem: Track): Boolean = oldItem == newItem
    }
}
