package com.auralis.music.ui.playlist

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import com.auralis.music.AuralisApplication
import com.auralis.music.databinding.DialogCreatePlaylistBinding
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import kotlinx.coroutines.launch

class CreateOrEditPlaylistDialog : BottomSheetDialogFragment() {

    private var _binding: DialogCreatePlaylistBinding? = null
    private val binding get() = _binding!!

    private val container by lazy {
        (requireActivity().application as AuralisApplication).container
    }

    private var playlistId: Long = 0L
    private var initialTitle: String = ""
    private var initialDesc: String = ""
    private var isEditMode: Boolean = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = DialogCreatePlaylistBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        playlistId = arguments?.getLong(ARG_ID) ?: 0L
        initialTitle = arguments?.getString(ARG_TITLE) ?: ""
        initialDesc = arguments?.getString(ARG_DESC) ?: ""
        isEditMode = playlistId > 0L

        if (isEditMode) {
            binding.tvDialogTitle.text = "Edit Playlist"
            binding.etPlaylistName.setText(initialTitle)
            binding.etPlaylistDesc.setText(initialDesc)
            binding.btnSavePlaylist.text = "Perbarui"
        } else {
            binding.tvDialogTitle.text = "Buat Playlist Baru"
            binding.btnSavePlaylist.text = "Simpan"
        }

        binding.btnCancelPlaylist.setOnClickListener {
            dismiss()
        }

        binding.btnSavePlaylist.setOnClickListener {
            val title = binding.etPlaylistName.text?.toString()?.trim() ?: ""
            val desc = binding.etPlaylistDesc.text?.toString()?.trim() ?: ""

            if (title.isBlank()) {
                binding.tilPlaylistName.error = "Nama playlist wajib diisi"
                return@setOnClickListener
            }

            lifecycleScope.launch {
                if (isEditMode) {
                    container.playlistRepository.updatePlaylist(playlistId, title, desc)
                    Toast.makeText(requireContext(), "Playlist diperbarui", Toast.LENGTH_SHORT).show()
                } else {
                    container.playlistRepository.createPlaylist(
                        title = title,
                        description = desc,
                        coverImageUrl = "https://images.unsplash.com/photo-1511671782779-c97d3d27a1d4?w=600&auto=format&fit=crop&q=80"
                    )
                    Toast.makeText(requireContext(), "Playlist \"$title\" dibuat", Toast.LENGTH_SHORT).show()
                }
                dismiss()
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val ARG_ID = "arg_id"
        private const val ARG_TITLE = "arg_title"
        private const val ARG_DESC = "arg_desc"

        fun newInstance(id: Long = 0L, title: String = "", desc: String = ""): CreateOrEditPlaylistDialog {
            return CreateOrEditPlaylistDialog().apply {
                arguments = Bundle().apply {
                    putLong(ARG_ID, id)
                    putString(ARG_TITLE, title)
                    putString(ARG_DESC, desc)
                }
            }
        }
    }
}
