package com.auralis.music.ui.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.widget.PopupMenu
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.auralis.music.R
import com.auralis.music.core.model.Track
import com.auralis.music.databinding.ItemPlaylistTrackBinding
import com.auralis.music.ui.common.UiAnimations

class PlaylistTrackAdapter(
    private val onTrackClick: (Track) -> Unit,
    private val onAddToQueueClick: (Track) -> Unit,
    private val onToggleOfflineClick: (Track, Boolean) -> Unit,
    private val onRemoveClick: (Track) -> Unit
) : ListAdapter<Track, PlaylistTrackAdapter.PlaylistTrackViewHolder>(TrackDiff) {

    var activeTrackId: String? = null
        set(value) {
            if (field != value) {
                field = value
                notifyDataSetChanged()
            }
        }

    private var offlineIds: Set<String> = emptySet()
    private var downloadingIds: Set<String> = emptySet()

    fun updateOfflineStates(offline: Set<String>, downloading: Set<String>) {
        if (offline != offlineIds || downloading != downloadingIds) {
            offlineIds = offline
            downloadingIds = downloading
            notifyDataSetChanged()
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PlaylistTrackViewHolder {
        val binding = ItemPlaylistTrackBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return PlaylistTrackViewHolder(binding)
    }

    override fun onBindViewHolder(holder: PlaylistTrackViewHolder, position: Int) {
        holder.bind(getItem(position), position)
    }

    inner class PlaylistTrackViewHolder(
        private val binding: ItemPlaylistTrackBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(track: Track, position: Int) {
            val isCurrent = track.id == activeTrackId
            val isOffline = offlineIds.contains(track.id)
            val isDownloading = downloadingIds.contains(track.id)
            val ctx = binding.root.context

            binding.tvTrackIndex.text = if (isCurrent) "▶" else "%02d".format(position + 1)
            binding.tvTrackIndex.setTextColor(
                ContextCompat.getColor(
                    ctx,
                    if (isCurrent) R.color.brand_accent else R.color.text_muted
                )
            )

            binding.tvTrackTitle.text = track.displayTitle
            binding.tvTrackTitle.setTextColor(
                ContextCompat.getColor(
                    ctx,
                    if (isCurrent) R.color.brand_accent else R.color.text_primary
                )
            )

            val metaParts = buildList {
                add(track.artistName)
                if (isOffline) add("Offline")
                else if (track.albumTitle.isNotBlank()) add(track.albumTitle)
                else if (track.genre.isNotBlank()) add(track.genre)
            }
            binding.tvTrackArtist.text = metaParts.joinToString(" • ")
            binding.tvTrackDuration.text = if (track.durationSeconds > 0) track.formattedDuration else "--:--"

            binding.ivTrackCover.load(track.coverImageUrl) {
                crossfade(true)
                placeholder(R.drawable.ic_music_note)
                error(R.drawable.ic_music_note)
            }

            if (isDownloading) {
                binding.btnTrackOffline.visibility = View.INVISIBLE
                binding.pbTrackDownloading.visibility = View.VISIBLE
            } else {
                binding.pbTrackDownloading.visibility = View.GONE
                binding.btnTrackOffline.visibility = View.VISIBLE
                binding.btnTrackOffline.setImageResource(
                    if (isOffline) R.drawable.ic_offline_done else R.drawable.ic_download
                )
                binding.btnTrackOffline.setColorFilter(
                    ContextCompat.getColor(
                        ctx,
                        if (isOffline) R.color.brand_accent else R.color.text_muted
                    )
                )
            }

            binding.btnTrackOffline.setOnClickListener {
                if (!isDownloading) {
                    onToggleOfflineClick(track, isOffline)
                }
            }

            UiAnimations.applyPressFeedback(binding.root, 0.98f)
            binding.root.setOnClickListener {
                onTrackClick(track)
            }

            binding.btnTrackOptions.setOnClickListener { view ->
                val popup = PopupMenu(view.context, view)
                popup.menu.add(0, 1, 0, "Putar Sekarang")
                popup.menu.add(0, 2, 1, "Tambahkan ke Antrean")
                popup.menu.add(0, 3, 2, if (isOffline) "Hapus dari Offline" else "Setel Offline")
                popup.menu.add(0, 4, 3, "Hapus dari Playlist")

                popup.setOnMenuItemClickListener { item ->
                    when (item.itemId) {
                        1 -> onTrackClick(track)
                        2 -> onAddToQueueClick(track)
                        3 -> onToggleOfflineClick(track, isOffline)
                        4 -> onRemoveClick(track)
                    }
                    true
                }
                popup.show()
            }
        }
    }

    object TrackDiff : DiffUtil.ItemCallback<Track>() {
        override fun areItemsTheSame(oldItem: Track, newItem: Track): Boolean = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: Track, newItem: Track): Boolean = oldItem == newItem
    }
}
