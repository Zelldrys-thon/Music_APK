package com.auralis.music.ui.profile

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import com.auralis.music.AuralisApplication
import com.auralis.music.BuildConfig
import com.auralis.music.databinding.DialogSettingsBinding
import com.auralis.music.ui.update.UpdateBottomSheetDialogFragment
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import java.io.File

class SettingsBottomSheetDialogFragment : BottomSheetDialogFragment() {

    private var _binding: DialogSettingsBinding? = null
    private val binding get() = _binding!!

    private val container by lazy {
        (requireActivity().application as AuralisApplication).container
    }

    private val prefs by lazy {
        requireContext().getSharedPreferences("auralis_settings_prefs", Context.MODE_PRIVATE)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = DialogSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupVersionInfo()
        setupAudioQuality()
        setupCacheInfo()
        setupPatConfiguration()
        setupDeveloperBranding()

        binding.btnCloseSettings.setOnClickListener {
            dismiss()
        }

        binding.btnCheckUpdateNow.setOnClickListener {
            dismiss()
            UpdateBottomSheetDialogFragment.newInstance().show(
                parentFragmentManager,
                "update_dialog"
            )
        }
    }

    private fun setupVersionInfo() {
        binding.tvSettingsVersionName.text = "Auralis v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})"
    }

    private fun setupAudioQuality() {
        val isHighQuality = prefs.getBoolean("high_audio_quality", true)
        binding.switchAudioQuality.isChecked = isHighQuality

        binding.switchAudioQuality.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("high_audio_quality", isChecked).apply()
            val text = if (isChecked) "Kualitas audio: Tinggi (MP32)" else "Kualitas audio: Standar"
            Toast.makeText(requireContext(), text, Toast.LENGTH_SHORT).show()
        }
    }

    private fun setupCacheInfo() {
        updateCacheSizeText()

        binding.btnClearCache.setOnClickListener {
            try {
                requireContext().cacheDir.deleteRecursively()
                Toast.makeText(requireContext(), "Cache berhasil dibersihkan", Toast.LENGTH_SHORT).show()
                updateCacheSizeText()
            } catch (e: Exception) {
                Toast.makeText(requireContext(), "Gagal membersihkan cache", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun updateCacheSizeText() {
        val sizeBytes = getFolderSize(requireContext().cacheDir)
        val sizeMb = "%.1f".format(sizeBytes / (1024.0 * 1024.0))
        binding.tvCacheSize.text = "Ukuran saat ini: $sizeMb MB"
    }

    private fun getFolderSize(file: File?): Long {
        if (file == null || !file.exists()) return 0L
        if (!file.isDirectory) return file.length()
        var size = 0L
        file.listFiles()?.forEach { child ->
            size += getFolderSize(child)
        }
        return size
    }

    private fun setupPatConfiguration() {
        val currentPat = container.updateManager.getCustomPat()
        if (currentPat.isNotBlank()) {
            binding.etGithubPat.setText(currentPat)
        }

        binding.btnSavePat.setOnClickListener {
            val pat = binding.etGithubPat.text?.toString()?.trim() ?: ""
            container.updateManager.saveCustomPat(pat)
            val msg = if (pat.isNotBlank()) "Token GitHub disimpan dengan aman" else "Token dihapus (akses publik)"
            Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show()
        }
    }

    private fun setupDeveloperBranding() {
        binding.tvDeveloperInfo.text = "Dikembangkan oleh Zell / Zelldrys"
        binding.tvDeveloperEmail.text = "maxzelldrys@gmail.com"
        binding.tvDeveloperPhone.text = "088216166515"

        binding.btnContactEmail.setOnClickListener {
            try {
                val emailIntent = android.content.Intent(android.content.Intent.ACTION_SENDTO).apply {
                    data = android.net.Uri.parse("mailto:maxzelldrys@gmail.com?subject=Auralis Music Support")
                }
                startActivity(emailIntent)
            } catch (e: Exception) {
                Toast.makeText(requireContext(), "Email: maxzelldrys@gmail.com", Toast.LENGTH_SHORT).show()
            }
        }

        binding.btnContactPhone.setOnClickListener {
            try {
                val dialIntent = android.content.Intent(android.content.Intent.ACTION_DIAL).apply {
                    data = android.net.Uri.parse("tel:088216166515")
                }
                startActivity(dialIntent)
            } catch (e: Exception) {
                Toast.makeText(requireContext(), "Nomor: 088216166515", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        fun newInstance(): SettingsBottomSheetDialogFragment = SettingsBottomSheetDialogFragment()
    }
}
