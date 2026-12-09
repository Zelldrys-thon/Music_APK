package com.auralis.music.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.auralis.music.R
import com.auralis.music.core.model.Artist
import com.auralis.music.databinding.ItemArtistCircleBinding
import com.auralis.music.ui.common.UiAnimations

class ArtistAdapter(
    private val onArtistClick: (Artist) -> Unit
) : ListAdapter<Artist, ArtistAdapter.ArtistViewHolder>(ArtistDiff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ArtistViewHolder {
        val binding = ItemArtistCircleBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ArtistViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ArtistViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ArtistViewHolder(
        private val binding: ItemArtistCircleBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(artist: Artist) {
            binding.tvArtistName.text = artist.name
            binding.tvArtistMeta.text = if (artist.trackCount > 0) "${artist.trackCount} lagu" else "Artis"

            binding.ivArtistAvatar.load(artist.imageUrl) {
                crossfade(true)
                placeholder(R.drawable.ic_person)
                error(R.drawable.ic_person)
            }

            UiAnimations.applyPressFeedback(binding.root)
            binding.root.setOnClickListener { onArtistClick(artist) }
        }
    }

    object ArtistDiff : DiffUtil.ItemCallback<Artist>() {
        override fun areItemsTheSame(oldItem: Artist, newItem: Artist): Boolean = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: Artist, newItem: Artist): Boolean = oldItem == newItem
    }
}
