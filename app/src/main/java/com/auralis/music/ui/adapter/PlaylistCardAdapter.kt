package com.auralis.music.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.appcompat.widget.PopupMenu
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.auralis.music.R
import com.auralis.music.core.model.Playlist
import com.auralis.music.databinding.ItemPlaylistCardBinding

class PlaylistCardAdapter(
    private val onPlaylistClick: (Playlist) -> Unit,
    private val onEditPlaylist: (Playlist) -> Unit,
    private val onDeletePlaylist: (Playlist) -> Unit
) : ListAdapter<Playlist, PlaylistCardAdapter.PlaylistViewHolder>(PlaylistDiff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PlaylistViewHolder {
        val binding = ItemPlaylistCardBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return PlaylistViewHolder(binding)
    }

    override fun onBindViewHolder(holder: PlaylistViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class PlaylistViewHolder(
        private val binding: ItemPlaylistCardBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(playlist: Playlist) {
            binding.tvPlaylistTitle.text = playlist.title
            binding.tvPlaylistDescription.text = if (playlist.description.isNotBlank()) {
                playlist.description
            } else {
                "Dibuat di Auralis"
            }
            binding.tvPlaylistCount.text = "${playlist.trackCount} lagu tersimpan"

            if (playlist.coverImageUrl.isNotBlank()) {
                binding.ivPlaylistCover.load(playlist.coverImageUrl) {
                    crossfade(true)
                    placeholder(R.drawable.ic_playlist)
                    error(R.drawable.ic_playlist)
                }
            } else {
                binding.ivPlaylistCover.setImageResource(R.drawable.ic_playlist)
            }

            binding.root.setOnClickListener {
                onPlaylistClick(playlist)
            }

            binding.btnPlaylistOptions.setOnClickListener { view ->
                val popup = PopupMenu(view.context, view)
                popup.menu.add(0, 1, 0, "Edit Playlist")
                popup.menu.add(0, 2, 1, "Hapus Playlist")

                popup.setOnMenuItemClickListener { item ->
                    when (item.itemId) {
                        1 -> onEditPlaylist(playlist)
                        2 -> onDeletePlaylist(playlist)
                    }
                    true
                }
                popup.show()
            }
        }
    }

    object PlaylistDiff : DiffUtil.ItemCallback<Playlist>() {
        override fun areItemsTheSame(oldItem: Playlist, newItem: Playlist): Boolean = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: Playlist, newItem: Playlist): Boolean = oldItem == newItem
    }
}
