package com.auralis.music.ui.adapter

import android.os.SystemClock
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.auralis.music.R
import com.auralis.music.core.model.Track
import com.auralis.music.databinding.ItemTrackRowBinding
import com.auralis.music.ui.common.GlassGlintEffect
import com.auralis.music.ui.common.UiAnimations

class TrackRowAdapter(
    private val onTrackClick: (Track) -> Unit,
    private val onFavoriteToggle: (Track) -> Unit,
    private val onMoreOptionsClick: (Track) -> Unit,
    private val onArtistClick: ((Track) -> Unit)? = null
) : ListAdapter<Track, TrackRowAdapter.TrackRowViewHolder>(TrackDiff) {

    private val animatedTrackIds = HashSet<String>()
    private val rowInterpolator = DecelerateInterpolator(1.6f)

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
            binding.tvTrackTitle.text = track.displayTitle
            binding.tvTrackArtist.text = if (track.playCount > 0L) {
                "${track.artistName} • ${formatListenerCount(track.playCount)}"
            } else {
                "${track.artistName} • ${track.genre}"
            }

            if (track.durationSeconds > 0) {
                binding.tvTrackDurationBadge.visibility = View.VISIBLE
                binding.tvTrackDurationBadge.text = track.formattedDuration
            } else {
                binding.tvTrackDurationBadge.visibility = View.GONE
            }

            binding.ivTrackCover.load(track.coverImageUrl) {
                crossfade(true)
                placeholder(R.drawable.ic_music_note)
                error(R.drawable.ic_music_note)
            }

            val favIcon = if (track.isFavorite) R.drawable.ic_heart_filled else R.drawable.ic_heart_outline
            binding.btnTrackFavorite.setImageResource(favIcon)

            UiAnimations.applyPressFeedback(binding.root, 0.98f)
            GlassGlintEffect.attachToView(binding.btnTrackPlayPill)
            animateEntranceIfNew(binding.root, track.id)
            binding.btnTrackPlayPill.setOnClickListener { onTrackClick(track) }
            binding.btnTrackFavorite.setOnClickListener { onFavoriteToggle(track) }
            binding.btnTrackMore.setOnClickListener { onMoreOptionsClick(track) }
            if (onArtistClick != null && track.artistName.isNotBlank()) {
                binding.tvTrackArtist.setOnClickListener { onArtistClick.invoke(track) }
            } else {
                binding.tvTrackArtist.setOnClickListener(null)
            }
            binding.root.setOnClickListener { onTrackClick(track) }
        }
        private fun animateEntranceIfNew(rowView: View, trackId: String) {
            if (!animatedTrackIds.add(trackId)) {
                rowView.alpha = 1f
                rowView.translationY = 0f
                return
            }
            val startY = rowView.resources.displayMetrics.density * 14f
            rowView.alpha = 0f
            rowView.translationY = startY
            val startTime = SystemClock.uptimeMillis()
            val durationMs = 240L
            val step = object : Runnable {
                override fun run() {
                    if (!rowView.isAttachedToWindow) return
                    val raw = ((SystemClock.uptimeMillis() - startTime).toFloat() / durationMs).coerceIn(0f, 1f)
                    val eased = rowInterpolator.getInterpolation(raw)
                    rowView.alpha = eased
                    rowView.translationY = startY * (1f - eased)
                    if (raw < 1f) {
                        rowView.postOnAnimation(this)
                    } else {
                        rowView.alpha = 1f
                        rowView.translationY = 0f
                    }
                }
            }
            rowView.postOnAnimation(step)
        }
    }

    object TrackDiff : DiffUtil.ItemCallback<Track>() {
        override fun areItemsTheSame(oldItem: Track, newItem: Track): Boolean = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: Track, newItem: Track): Boolean = oldItem == newItem
    }

    companion object {
        private fun formatListenerCount(count: Long): String {
            return when {
                count >= 1_000_000_000L -> String.format("%.1f M didengar", count / 1_000_000_000.0)
                count >= 1_000_000L -> String.format("%.1f jt didengar", count / 1_000_000.0)
                count >= 1_000L -> "${count / 1_000L} rb didengar"
                else -> "$count didengar"
            }
        }
    }
}
