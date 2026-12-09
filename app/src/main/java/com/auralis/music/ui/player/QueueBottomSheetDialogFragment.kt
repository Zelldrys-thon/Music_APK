package com.auralis.music.ui.player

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
import com.auralis.music.databinding.DialogQueueMusicBinding
import com.auralis.music.ui.adapter.SelectTrackAdapter
import com.auralis.music.ui.common.ZelloraBottomSheetDialogFragment
import kotlinx.coroutines.launch

class QueueBottomSheetDialogFragment : ZelloraBottomSheetDialogFragment() {

    private var _binding: DialogQueueMusicBinding? = null
    private val binding get() = _binding!!

    private val container by lazy {
        (requireActivity().application as AuralisApplication).container
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = DialogQueueMusicBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnCloseQueue.setOnClickListener {
            dismiss()
        }

        binding.rvQueueTracks.layoutManager = LinearLayoutManager(requireContext())

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                container.globalMusicPlayer.playerState.collect { state ->
                    val queue = state.queue
                    val currentIndex = state.currentIndex

                    binding.tvQueueCount.text = "Sedang memutar lagu ke-${currentIndex + 1} dari ${queue.size} antrean"

                    binding.rvQueueTracks.adapter = SelectTrackAdapter(queue) { selectedTrack ->
                        val index = queue.indexOfFirst { it.id == selectedTrack.id }.coerceAtLeast(0)
                        container.globalMusicPlayer.playQueue(queue, index)
                        Toast.makeText(requireContext(), "Melompat ke: ${selectedTrack.title}", Toast.LENGTH_SHORT).show()
                        dismiss()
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
        fun newInstance(): QueueBottomSheetDialogFragment = QueueBottomSheetDialogFragment()
    }
}
