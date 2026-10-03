package com.auralis.music.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.auralis.music.R
import com.auralis.music.core.model.Playlist
import com.auralis.music.databinding.ItemPlaylistSimpleBinding

class SelectPlaylistAdapter(
    private val playlists: List<Playlist>,
    private val onPlaylistSelected: (Playlist) -> Unit
) : RecyclerView.Adapter<SelectPlaylistAdapter.ViewHolder>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemPlaylistSimpleBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val playlist = playlists[position]
        holder.binding.tvPlaylistTitle.text = playlist.title
        holder.binding.tvPlaylistSubtitle.text = "${playlist.trackCount} lagu tersimpan"

        if (playlist.coverImageUrl.isNotBlank()) {
            holder.binding.ivPlaylistIcon.load(playlist.coverImageUrl) {
                crossfade(true)
                placeholder(R.drawable.ic_playlist)
                error(R.drawable.ic_playlist)
            }
        } else {
            holder.binding.ivPlaylistIcon.setImageResource(R.drawable.ic_playlist)
        }

        holder.binding.root.setOnClickListener {
            onPlaylistSelected(playlist)
        }
    }

    override fun getItemCount(): Int = playlists.size

    class ViewHolder(val binding: ItemPlaylistSimpleBinding) : RecyclerView.ViewHolder(binding.root)
}
