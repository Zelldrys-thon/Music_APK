package com.auralis.music.ui.playlist

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.auralis.music.AuralisApplication
import com.auralis.music.core.model.Track
import com.auralis.music.databinding.DialogSelectPlaylistBinding
import com.auralis.music.ui.adapter.SelectPlaylistAdapter
import com.auralis.music.ui.common.ZelloraBottomSheetDialogFragment
import kotlinx.coroutines.launch

class SelectPlaylistBottomSheet : ZelloraBottomSheetDialogFragment() {

    private var _binding: DialogSelectPlaylistBinding? = null
    private val binding get() = _binding!!

    private val container by lazy {
        (requireActivity().application as AuralisApplication).container
    }

    private var trackToAdd: Track? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = DialogSelectPlaylistBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val trackTitle = arguments?.getString(ARG_TRACK_TITLE) ?: ""
        val trackArtist = arguments?.getString(ARG_TRACK_ARTIST) ?: ""
        val trackId = arguments?.getString(ARG_TRACK_ID) ?: ""
        val audioUrl = arguments?.getString(ARG_TRACK_AUDIO) ?: ""
        val coverUrl = arguments?.getString(ARG_TRACK_COVER) ?: ""
        val genre = arguments?.getString(ARG_TRACK_GENRE) ?: "Various"
        val durationSeconds = arguments?.getInt(ARG_TRACK_DURATION) ?: 0
        val albumTitle = arguments?.getString(ARG_TRACK_ALBUM) ?: ""

        trackToAdd = Track(
            id = trackId,
            title = trackTitle,
            artistName = trackArtist,
            albumTitle = albumTitle,
            durationSeconds = durationSeconds,
            audioUrl = audioUrl,
            coverImageUrl = coverUrl,
            genre = genre
        )

        binding.tvDialogTrackTarget.text = "Lagu: $trackTitle ($trackArtist)"

        binding.rvSelectPlaylists.layoutManager = LinearLayoutManager(requireContext())

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                container.playlistRepository.getAllPlaylists().collect { playlists ->
                    if (playlists.isEmpty()) {
                        Toast.makeText(requireContext(), "Buat playlist terlebih dahulu", Toast.LENGTH_SHORT).show()
                        dismiss()
                    } else {
                        binding.rvSelectPlaylists.adapter = SelectPlaylistAdapter(playlists) { selectedPlaylist ->
                            trackToAdd?.let { track ->
                                val saveOffline = binding.cbSaveOffline.isChecked
                                viewLifecycleOwner.lifecycleScope.launch {
                                    container.playlistRepository.addTrackToPlaylist(selectedPlaylist.id, track)
                                    if (saveOffline) {
                                        container.offlineTrackManager.enqueueDownload(track)
                                    }
                                    val offlineNote = if (saveOffline) " & disimpan offline" else ""
                                    Toast.makeText(
                                        requireContext(),
                                        "\"${track.title}\" ditambahkan ke ${selectedPlaylist.title}$offlineNote",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    dismiss()
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val ARG_TRACK_ID = "arg_track_id"
        private const val ARG_TRACK_TITLE = "arg_track_title"
        private const val ARG_TRACK_ARTIST = "arg_track_artist"
        private const val ARG_TRACK_AUDIO = "arg_track_audio"
        private const val ARG_TRACK_COVER = "arg_track_cover"
        private const val ARG_TRACK_GENRE = "arg_track_genre"
        private const val ARG_TRACK_DURATION = "arg_track_duration"
        private const val ARG_TRACK_ALBUM = "arg_track_album"

        fun newInstance(track: Track): SelectPlaylistBottomSheet {
            return SelectPlaylistBottomSheet().apply {
                arguments = Bundle().apply {
                    putString(ARG_TRACK_ID, track.id)
                    putString(ARG_TRACK_TITLE, track.title)
                    putString(ARG_TRACK_ARTIST, track.artistName)
                    putString(ARG_TRACK_AUDIO, track.audioUrl)
                    putString(ARG_TRACK_COVER, track.coverImageUrl)
                    putString(ARG_TRACK_GENRE, track.genre)
                    putInt(ARG_TRACK_DURATION, track.durationSeconds)
                    putString(ARG_TRACK_ALBUM, track.albumTitle)
                }
            }
        }
    }
}
