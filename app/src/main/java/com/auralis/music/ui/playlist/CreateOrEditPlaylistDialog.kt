package com.auralis.music.ui.playlist

import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import coil.load
import com.auralis.music.AuralisApplication
import com.auralis.music.R
import com.auralis.music.databinding.DialogCreatePlaylistBinding
import com.auralis.music.ui.common.ZelloraBottomSheetDialogFragment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class CreateOrEditPlaylistDialog : ZelloraBottomSheetDialogFragment() {

    private var _binding: DialogCreatePlaylistBinding? = null
    private val binding get() = _binding!!

    private val container by lazy {
        (requireActivity().application as AuralisApplication).container
    }

    private var playlistId: Long = 0L
    private var initialTitle: String = ""
    private var initialDesc: String = ""
    private var selectedCoverPath: String = ""
    private var isEditMode: Boolean = false

    private val pickImageLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            copyImageToAppStorage(uri)
        }
    }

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
        selectedCoverPath = arguments?.getString(ARG_COVER) ?: ""
        isEditMode = playlistId > 0L

        if (isEditMode) {
            binding.tvDialogTitle.text = "Edit Playlist"
            binding.etPlaylistName.setText(initialTitle)
            binding.etPlaylistDesc.setText(initialDesc)
            binding.btnSavePlaylist.text = "Perbarui"
        } else {
            binding.tvDialogTitle.text = "Buat Playlist Baru"
            binding.etPlaylistName.setText("")
            binding.btnSavePlaylist.text = "Simpan"
        }

        updateCoverPreview()

        binding.btnPickCoverImage.setOnClickListener {
            pickImageLauncher.launch("image/*")
        }

        binding.btnClearCoverImage.setOnClickListener {
            selectedCoverPath = ""
            updateCoverPreview()
        }

        binding.btnCancelPlaylist.setOnClickListener {
            dismiss()
        }

        binding.btnSavePlaylist.setOnClickListener {
            val title = binding.etPlaylistName.text?.toString()?.trim() ?: ""
            val desc = binding.etPlaylistDesc.text?.toString()?.trim() ?: ""

            if (title.isBlank()) {
                binding.tilPlaylistName.error = "Nama playlist harus diisi secara manual"
                return@setOnClickListener
            }
            binding.tilPlaylistName.error = null

            lifecycleScope.launch {
                if (isEditMode) {
                    container.playlistRepository.updatePlaylist(
                        playlistId = playlistId,
                        title = title,
                        description = desc,
                        coverImageUrl = selectedCoverPath
                    )
                    Toast.makeText(requireContext(), "Playlist diperbarui", Toast.LENGTH_SHORT).show()
                } else {
                    container.playlistRepository.createPlaylist(
                        title = title,
                        description = desc,
                        coverImageUrl = selectedCoverPath
                    )
                    Toast.makeText(requireContext(), "Playlist \"$title\" dibuat", Toast.LENGTH_SHORT).show()
                }
                dismiss()
            }
        }
    }

    private fun copyImageToAppStorage(uri: Uri) {
        viewLifecycleOwner.lifecycleScope.launch {
            val savedPath = withContext(Dispatchers.IO) {
                try {
                    val coversDir = File(requireContext().filesDir, "playlist_covers")
                    if (!coversDir.exists()) coversDir.mkdirs()
                    val destFile = File(coversDir, "cover_${System.currentTimeMillis()}.jpg")
                    requireContext().contentResolver.openInputStream(uri)?.use { input ->
                        destFile.outputStream().use { output ->
                            input.copyTo(output)
                        }
                    }
                    Uri.fromFile(destFile).toString()
                } catch (_: Exception) {
                    ""
                }
            }

            if (savedPath.isNotBlank()) {
                selectedCoverPath = savedPath
                if (_binding != null) updateCoverPreview()
            } else {
                Toast.makeText(requireContext(), "Gagal memuat gambar", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun updateCoverPreview() {
        if (selectedCoverPath.isNotBlank()) {
            binding.ivPlaylistCoverPreview.load(selectedCoverPath) {
                crossfade(true)
                placeholder(R.drawable.ic_playlist)
                error(R.drawable.ic_playlist)
            }
            binding.btnClearCoverImage.visibility = View.VISIBLE
        } else {
            binding.ivPlaylistCoverPreview.setImageResource(R.drawable.ic_playlist)
            binding.btnClearCoverImage.visibility = View.GONE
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
        private const val ARG_COVER = "arg_cover"

        fun newInstance(
            id: Long = 0L,
            title: String = "",
            desc: String = "",
            cover: String = ""
        ): CreateOrEditPlaylistDialog {
            return CreateOrEditPlaylistDialog().apply {
                arguments = Bundle().apply {
                    putLong(ARG_ID, id)
                    putString(ARG_TITLE, title)
                    putString(ARG_DESC, desc)
                    putString(ARG_COVER, cover)
                }
            }
        }
    }
}
