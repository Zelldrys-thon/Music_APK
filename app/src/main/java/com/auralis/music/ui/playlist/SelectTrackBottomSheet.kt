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
import com.auralis.music.core.result.Resource
import com.auralis.music.databinding.DialogSelectTrackBinding
import com.auralis.music.ui.adapter.SelectTrackAdapter
import com.auralis.music.ui.common.ZelloraBottomSheetDialogFragment
import kotlinx.coroutines.launch

class SelectTrackBottomSheet : ZelloraBottomSheetDialogFragment() {

    private var _binding: DialogSelectTrackBinding? = null
    private val binding get() = _binding!!

    private val container by lazy {
        (requireActivity().application as AuralisApplication).container
    }

    private var targetPlaylistId: Long = 0L

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = DialogSelectTrackBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        targetPlaylistId = arguments?.getLong(ARG_PLAYLIST_ID) ?: 0L
        binding.rvSelectTracks.layoutManager = LinearLayoutManager(requireContext())

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                container.musicRepository.getAllTracks().collect { resource ->
                    if (resource is Resource.Success) {
                        binding.rvSelectTracks.adapter = SelectTrackAdapter(resource.data) { chosenTrack ->
                            viewLifecycleOwner.lifecycleScope.launch {
                                container.playlistRepository.addTrackToPlaylist(targetPlaylistId, chosenTrack)
                                container.offlineTrackManager.enqueueDownload(chosenTrack)
                                Toast.makeText(
                                    requireContext(),
                                    "\"${chosenTrack.title}\" ditambahkan & disetel offline",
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

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val ARG_PLAYLIST_ID = "arg_playlist_id"

        fun newInstance(playlistId: Long): SelectTrackBottomSheet {
            return SelectTrackBottomSheet().apply {
                arguments = Bundle().apply {
                    putLong(ARG_PLAYLIST_ID, playlistId)
                }
            }
        }
    }
}
