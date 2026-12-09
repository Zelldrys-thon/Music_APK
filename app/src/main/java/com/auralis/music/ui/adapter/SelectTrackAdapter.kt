package com.auralis.music.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.auralis.music.R
import com.auralis.music.core.model.Track
import com.auralis.music.databinding.ItemTrackSimpleBinding

class SelectTrackAdapter(
    private val tracks: List<Track>,
    private val onTrackSelected: (Track) -> Unit
) : RecyclerView.Adapter<SelectTrackAdapter.ViewHolder>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemTrackSimpleBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val track = tracks[position]
        holder.binding.tvTrackTitle.text = track.displayTitle
        holder.binding.tvTrackArtist.text = "${track.artistName} • ${track.genre}"
        holder.binding.tvTrackDuration.text = track.formattedDuration

        holder.binding.ivTrackCover.load(track.coverImageUrl) {
            crossfade(true)
            placeholder(R.drawable.ic_music_note)
            error(R.drawable.ic_music_note)
        }

        holder.binding.root.setOnClickListener {
            onTrackSelected(track)
        }
    }

    override fun getItemCount(): Int = tracks.size

    class ViewHolder(val binding: ItemTrackSimpleBinding) : RecyclerView.ViewHolder(binding.root)
}
