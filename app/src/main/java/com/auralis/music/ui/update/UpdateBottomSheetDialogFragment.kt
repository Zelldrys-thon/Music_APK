package com.auralis.music.ui.update

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import com.auralis.music.AuralisApplication
import com.auralis.music.BuildConfig
import com.auralis.music.core.update.UpdateCheckResult
import com.auralis.music.core.update.UpdateManager
import com.auralis.music.databinding.DialogAppUpdateBinding
import com.auralis.music.ui.common.ZelloraBottomSheetDialogFragment
import kotlinx.coroutines.launch
import java.io.File

class UpdateBottomSheetDialogFragment : ZelloraBottomSheetDialogFragment() {

    private var _binding: DialogAppUpdateBinding? = null
    private val binding get() = _binding!!

    private val container by lazy {
        (requireActivity().application as AuralisApplication).container
    }

    private val updateManager by lazy {
        container.updateManager
    }

    private var availableUpdate: UpdateCheckResult.UpdateAvailable? = null
    private var downloadedApkFile: File? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = DialogAppUpdateBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.tvCurrentVersionInfo.text = "Versi terpasang: v${BuildConfig.VERSION_NAME} (Code ${BuildConfig.VERSION_CODE})"

        binding.btnUpdateLater.setOnClickListener {
            dismiss()
        }

        binding.btnActionUpdate.setOnClickListener {
            val update = availableUpdate
            val completedFile = downloadedApkFile

            when {
                completedFile != null && completedFile.exists() -> {
                    updateManager.installApk(completedFile)
                }
                update != null -> {
                    startDownload(update)
                }
                else -> {
                    checkUpdates()
                }
            }
        }

        checkUpdates()
    }

    private fun checkUpdates() {
        binding.tvUpdateStatusTitle.text = "Memeriksa Rilis GitHub..."
        binding.tvUpdateReleaseNotes.text = "Mengambil info terbaru dari ${UpdateManager.REPO_URL}..."
        binding.tvUpdateApkSize.visibility = View.GONE
        binding.layoutDownloadProgress.visibility = View.GONE
        binding.btnActionUpdate.isEnabled = false

        lifecycleScope.launch {
            val result = updateManager.checkForUpdates()
            if (_binding == null) return@launch
            binding.btnActionUpdate.isEnabled = true

            when (result) {
                is UpdateCheckResult.UpdateAvailable -> {
                    availableUpdate = result
                    binding.tvUpdateStatusTitle.text = "Versi Baru Tersedia! (v${result.latestVersion})"
                    binding.tvUpdateReleaseNotes.text = result.releaseNotes
                    if (result.apkSize > 0L) {
                        binding.tvUpdateApkSize.visibility = View.VISIBLE
                        val sizeMb = "%.1f".format(result.apkSize / (1024.0 * 1024.0))
                        binding.tvUpdateApkSize.text = "Ukuran berkas: $sizeMb MB"
                    } else {
                        binding.tvUpdateApkSize.visibility = View.GONE
                    }
                    binding.btnActionUpdate.text = "Perbarui Sekarang"
                }
                is UpdateCheckResult.UpToDate -> {
                    availableUpdate = null
                    binding.tvUpdateStatusTitle.text = "Aplikasi Sudah Versi Terbaru"
                    binding.tvUpdateReleaseNotes.text = "Anda telah menggunakan versi terbaru Zellora (v${result.currentVersion}) sesuai repositori ${UpdateManager.REPO_OWNER}/${UpdateManager.REPO_NAME}."
                    binding.tvUpdateApkSize.visibility = View.GONE
                    binding.btnActionUpdate.text = "Periksa Ulang"
                }
                is UpdateCheckResult.NoReleasesFound -> {
                    availableUpdate = null
                    binding.tvUpdateStatusTitle.text = "Belum Ada Rilis di GitHub"
                    binding.tvUpdateReleaseNotes.text = "Repositori saat ini belum memiliki rilis di GitHub Releases. Versi aplikasi lokal Anda (v${BuildConfig.VERSION_NAME}) sudah aktif."
                    binding.tvUpdateApkSize.visibility = View.GONE
                    binding.btnActionUpdate.text = "Periksa Ulang"
                }
                is UpdateCheckResult.Error -> {
                    availableUpdate = null
                    binding.tvUpdateStatusTitle.text = "Pemeriksaan Selesai"
                    binding.tvUpdateReleaseNotes.text = result.message
                    binding.tvUpdateApkSize.visibility = View.GONE
                    binding.btnActionUpdate.text = "Coba Lagi"
                }
            }
        }
    }

    private fun startDownload(update: UpdateCheckResult.UpdateAvailable) {
        binding.layoutDownloadProgress.visibility = View.VISIBLE
        binding.btnActionUpdate.isEnabled = false
        binding.btnActionUpdate.text = "Mengunduh..."

        lifecycleScope.launch {
            updateManager.downloadAndInstallApk(
                downloadUrl = update.apkDownloadUrl,
                version = update.latestVersion,
                assetApiUrl = update.assetApiUrl
            ).collect { progress ->
                if (_binding == null) return@collect
                if (progress.error != null) {
                    binding.btnActionUpdate.isEnabled = true
                    binding.btnActionUpdate.text = "Coba Unduh Lagi"
                    binding.tvDownloadPercentage.text = progress.error
                    Toast.makeText(requireContext(), progress.error, Toast.LENGTH_LONG).show()
                } else if (progress.isCompleted && progress.apkFile != null) {
                    downloadedApkFile = progress.apkFile
                    binding.pbDownloadUpdate.progress = 100
                    binding.tvDownloadPercentage.text = "Unduhan selesai! Siap dipasang."
                    binding.btnActionUpdate.isEnabled = true
                    binding.btnActionUpdate.text = "Pasang Sekarang"
                    updateManager.installApk(progress.apkFile)
                } else {
                    binding.pbDownloadUpdate.progress = progress.percent
                    binding.tvDownloadPercentage.text = "Mengunduh APK: ${progress.percent}%"
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        fun newInstance(): UpdateBottomSheetDialogFragment = UpdateBottomSheetDialogFragment()
    }
}
