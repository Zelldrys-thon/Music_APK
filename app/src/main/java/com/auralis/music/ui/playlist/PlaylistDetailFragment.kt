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
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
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
        observeActiveTrack()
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
                (activity as? com.auralis.music.ui.MainActivity)?.openNowPlayingPlayer()
            },
            onAddToQueueClick = { track ->
                container.globalMusicPlayer.addToQueue(track)
                Toast.makeText(requireContext(), "\"${track.title}\" ditambahkan ke antrean", Toast.LENGTH_SHORT).show()
            },
            onToggleOfflineClick = { track, currentlyOffline ->
                if (currentlyOffline) {
                    container.offlineTrackManager.removeOfflineTrack(track.id)
                    Toast.makeText(requireContext(), "\"${track.title}\" dihapus dari offline", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(requireContext(), "Mengunduh \"${track.title}\" untuk mode offline...", Toast.LENGTH_SHORT).show()
                    container.offlineTrackManager.enqueueDownload(track) { ok ->
                        if (context != null) {
                            val msg = if (ok) "\"${track.title}\" siap diputar offline" else "Gagal mengunduh \"${track.title}\""
                            Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            },
            onRemoveClick = { trackToRemove ->
                viewLifecycleOwner.lifecycleScope.launch {
                    container.playlistRepository.removeTrackFromPlaylist(playlistId, trackToRemove.id)
                    Toast.makeText(requireContext(), "\"${trackToRemove.title}\" dihapus dari playlist", Toast.LENGTH_SHORT).show()
                }
            }
        )

        binding.rvDetailTracks.adapter = trackAdapter

        val touchHelper = ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(
            ItemTouchHelper.UP or ItemTouchHelper.DOWN,
            0
        ) {
            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean {
                val from = viewHolder.bindingAdapterPosition
                val to = target.bindingAdapterPosition
                if (from in currentTracks.indices && to in currentTracks.indices) {
                    val mutable = currentTracks.toMutableList()
                    val moved = mutable.removeAt(from)
                    mutable.add(to, moved)
                    currentTracks = mutable
                    trackAdapter.submitList(mutable)
                    return true
                }
                return false
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) = Unit

            override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
                super.clearView(recyclerView, viewHolder)
                val snapshot = currentTracks.toList()
                viewLifecycleOwner.lifecycleScope.launch {
                    container.playlistRepository.reorderPlaylistTracks(playlistId, snapshot)
                }
            }
        })
        touchHelper.attachToRecyclerView(binding.rvDetailTracks)
    }

    private fun setupListeners() {
        binding.btnBackDetail.setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        binding.btnPlayAll.setOnClickListener {
            if (currentTracks.isNotEmpty()) {
                container.globalMusicPlayer.playQueue(currentTracks, 0)
                (activity as? com.auralis.music.ui.MainActivity)?.openNowPlayingPlayer()
            } else {
                Toast.makeText(requireContext(), "Tambahkan lagu terlebih dahulu", Toast.LENGTH_SHORT).show()
            }
        }

        binding.btnShuffleAll.setOnClickListener {
            if (currentTracks.isNotEmpty()) {
                val shuffled = currentTracks.shuffled()
                container.globalMusicPlayer.playQueue(shuffled, 0)
                (activity as? com.auralis.music.ui.MainActivity)?.openNowPlayingPlayer()
            }
        }

        binding.btnAddTrackToPlaylist.setOnClickListener {
            openTrackPicker()
        }

        binding.btnOfflinePlaylist.setOnClickListener {
            if (currentTracks.isEmpty()) {
                Toast.makeText(requireContext(), "Playlist masih kosong", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val offlineIds = container.offlineTrackManager.offlineTrackIds.value
            val allOffline = currentTracks.all { offlineIds.contains(it.id) }
            if (allOffline) {
                currentTracks.forEach { container.offlineTrackManager.removeOfflineTrack(it.id) }
                Toast.makeText(requireContext(), "Penyimpanan offline playlist dihapus", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(requireContext(), "Menyimpan ${currentTracks.size} lagu ke mode offline...", Toast.LENGTH_SHORT).show()
                container.offlineTrackManager.downloadAll(currentTracks) { okCount, total ->
                    if (context != null) {
                        Toast.makeText(
                            requireContext(),
                            "$okCount dari $total lagu siap diputar offline",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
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
                    val totalSeconds = tracks.sumOf { it.durationSeconds }
                    val totalMins = totalSeconds / 60
                    val remSecs = totalSeconds % 60
                    binding.tvDetailCount.text = if (totalSeconds > 0) {
                        "${tracks.size} lagu • %d:%02d".format(totalMins, remSecs)
                    } else {
                        "${tracks.size} lagu tersimpan"
                    }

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

    private fun observeActiveTrack() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    container.globalMusicPlayer.playerState.collect { state ->
                        trackAdapter.activeTrackId = state.currentTrack?.id
                    }
                }
                launch {
                    kotlinx.coroutines.flow.combine(
                        container.offlineTrackManager.offlineTrackIds,
                        container.offlineTrackManager.downloadingTrackIds
                    ) { offline, downloading -> offline to downloading }
                        .collect { (offline, downloading) ->
                            trackAdapter.updateOfflineStates(offline, downloading)
                            val allOffline = currentTracks.isNotEmpty() && currentTracks.all { offline.contains(it.id) }
                            binding.btnOfflinePlaylist.setIconResource(
                                if (allOffline) R.drawable.ic_offline_done else R.drawable.ic_download
                            )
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
