package com.auralis.music.ui.playlist

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import coil.load
import com.auralis.music.AuralisApplication
import com.auralis.music.R
import com.auralis.music.core.model.Track
import com.auralis.music.databinding.FragmentPlaylistDetailBinding
import com.auralis.music.ui.adapter.PlaylistTrackAdapter
import kotlinx.coroutines.launch

class PlaylistDetailFragment : Fragment() {

    private var _binding: FragmentPlaylistDetailBinding? = null
    private val binding get() = _binding!!

    private val container by lazy {
        (requireActivity().application as AuralisApplication).container
    }

    private var playlistId: Long = 0L
    private var playlistTitle: String = ""
    private var playlistDesc: String = ""
    private var playlistCover: String = ""

    private lateinit var trackAdapter: PlaylistTrackAdapter
    private var currentTracks: List<Track> = emptyList()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentPlaylistDetailBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        playlistId = arguments?.getLong(ARG_PLAYLIST_ID) ?: 0L
        playlistTitle = arguments?.getString(ARG_PLAYLIST_TITLE) ?: "Playlist"
        playlistDesc = arguments?.getString(ARG_PLAYLIST_DESC) ?: ""
        playlistCover = arguments?.getString(ARG_PLAYLIST_COVER) ?: ""

        setupViews()
        setupRecyclerView()
        setupListeners()
        observePlaylistTracks()
    }

    private fun setupViews() {
        binding.tvDetailTitle.text = playlistTitle
        binding.tvDetailDesc.text = if (playlistDesc.isNotBlank()) playlistDesc else "Dibuat di Auralis"

        if (playlistCover.isNotBlank()) {
            binding.ivDetailCover.load(playlistCover) {
                crossfade(true)
                placeholder(R.drawable.ic_playlist)
                error(R.drawable.ic_playlist)
            }
        } else {
            binding.ivDetailCover.setImageResource(R.drawable.ic_playlist)
        }
    }

    private fun setupRecyclerView() {
        trackAdapter = PlaylistTrackAdapter(
            onTrackClick = { clickedTrack ->
                val index = currentTracks.indexOfFirst { it.id == clickedTrack.id }.coerceAtLeast(0)
                container.globalMusicPlayer.playQueue(currentTracks, index)
                Toast.makeText(requireContext(), "Memutar: ${clickedTrack.title}", Toast.LENGTH_SHORT).show()
            },
            onRemoveClick = { trackToRemove ->
                viewLifecycleOwner.lifecycleScope.launch {
                    container.playlistRepository.removeTrackFromPlaylist(playlistId, trackToRemove.id)
                    Toast.makeText(requireContext(), "\"${trackToRemove.title}\" dihapus dari playlist", Toast.LENGTH_SHORT).show()
                }
            }
        )

        binding.rvDetailTracks.adapter = trackAdapter
    }

    private fun setupListeners() {
        binding.btnBackDetail.setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        binding.btnPlayAll.setOnClickListener {
            if (currentTracks.isNotEmpty()) {
                container.globalMusicPlayer.playQueue(currentTracks, 0)
                Toast.makeText(requireContext(), "Memutar playlist: $playlistTitle", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(requireContext(), "Tambahkan lagu terlebih dahulu", Toast.LENGTH_SHORT).show()
            }
        }

        binding.btnShuffleAll.setOnClickListener {
            if (currentTracks.isNotEmpty()) {
                val shuffled = currentTracks.shuffled()
                container.globalMusicPlayer.playQueue(shuffled, 0)
                Toast.makeText(requireContext(), "Memutar acak playlist", Toast.LENGTH_SHORT).show()
            }
        }

        binding.btnAddTrackToPlaylist.setOnClickListener {
            openTrackPicker()
        }

        binding.btnAddFirstTrack.setOnClickListener {
            openTrackPicker()
        }
    }

    private fun openTrackPicker() {
        SelectTrackBottomSheet.newInstance(playlistId).show(
            parentFragmentManager,
            "select_track_dialog"
        )
    }

    private fun observePlaylistTracks() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                container.playlistRepository.getTracksForPlaylist(playlistId).collect { tracks ->
                    currentTracks = tracks
                    binding.tvDetailCount.text = "${tracks.size} lagu tersimpan"

                    if (tracks.isEmpty()) {
                        binding.layoutEmptyDetail.visibility = View.VISIBLE
                        binding.rvDetailTracks.visibility = View.GONE
                    } else {
                        binding.layoutEmptyDetail.visibility = View.GONE
                        binding.rvDetailTracks.visibility = View.VISIBLE
                        trackAdapter.submitList(tracks)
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
        private const val ARG_PLAYLIST_ID = "arg_playlist_id"
        private const val ARG_PLAYLIST_TITLE = "arg_playlist_title"
        private const val ARG_PLAYLIST_DESC = "arg_playlist_desc"
        private const val ARG_PLAYLIST_COVER = "arg_playlist_cover"

        fun newInstance(id: Long, title: String, desc: String, cover: String): PlaylistDetailFragment {
            return PlaylistDetailFragment().apply {
                arguments = Bundle().apply {
                    putLong(ARG_PLAYLIST_ID, id)
                    putString(ARG_PLAYLIST_TITLE, title)
                    putString(ARG_PLAYLIST_DESC, desc)
                    putString(ARG_PLAYLIST_COVER, cover)
                }
            }
        }
    }
}
