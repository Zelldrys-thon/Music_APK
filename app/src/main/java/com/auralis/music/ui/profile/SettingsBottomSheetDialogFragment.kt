package com.auralis.music.ui.profile

import android.accounts.AccountManager
import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import com.auralis.music.AuralisApplication
import com.auralis.music.BuildConfig
import com.auralis.music.databinding.DialogSettingsBinding
import com.auralis.music.player.FloatingPlayerService
import com.auralis.music.ui.MainActivity
import com.auralis.music.ui.common.ZelloraBottomSheetDialogFragment
import com.auralis.music.ui.update.UpdateBottomSheetDialogFragment
import java.io.File

class SettingsBottomSheetDialogFragment : ZelloraBottomSheetDialogFragment() {

    private var _binding: DialogSettingsBinding? = null
    private val binding get() = _binding!!

    private val container by lazy {
        (requireActivity().application as AuralisApplication).container
    }

    private val prefs by lazy {
        requireContext().getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val overlayPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        updateOverlayPermissionUi()
    }

    private val googleAccountLoginLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val email = result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME).orEmpty().trim()
            if (email.isNotBlank()) {
                val vipPrefs = requireContext().getSharedPreferences("zellora_vip_prefs", Context.MODE_PRIVATE)
                vipPrefs.edit()
                    .putString("logged_in_google_email", email)
                    .putString(
                        "verified_admin_google_email",
                        if (email.equals("anindrazuhairm@gmail.com", ignoreCase = true)) email else ""
                    )
                    .apply()
                updateAccountLoginUi()
                Toast.makeText(requireContext(), "Login berhasil: $email", Toast.LENGTH_SHORT).show()
            }
        }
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
        setupAccountLogin()
        setupAudioQuality()
        setupFloatingOverlayPreference()
        setupAppThemeSelector()
        setupCacheInfo()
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
        binding.tvSettingsVersionName.text = "Zellora v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})"
    }

    private fun setupAccountLogin() {
        updateAccountLoginUi()
        binding.btnSettingsGoogleLogin.setOnClickListener {
            val vipPrefs = requireContext().getSharedPreferences("zellora_vip_prefs", Context.MODE_PRIVATE)
            val currentEmail = vipPrefs.getString("logged_in_google_email", null).orEmpty()
            if (currentEmail.isNotBlank()) {
                vipPrefs.edit()
                    .remove("logged_in_google_email")
                    .remove("verified_admin_google_email")
                    .apply()
                updateAccountLoginUi()
                Toast.makeText(requireContext(), "Logout berhasil", Toast.LENGTH_SHORT).show()
            } else {
                try {
                    val intent = AccountManager.newChooseAccountIntent(
                        null, null, arrayOf("com.google"), null, null, null, null
                    )
                    googleAccountLoginLauncher.launch(intent)
                } catch (e: Exception) {
                    Toast.makeText(requireContext(), "Tidak dapat membuka pemilih akun Google", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun updateAccountLoginUi() {
        if (_binding == null) return
        val email = requireContext().getSharedPreferences("zellora_vip_prefs", Context.MODE_PRIVATE)
            .getString("logged_in_google_email", null).orEmpty()
        if (email.isNotBlank()) {
            binding.tvSettingsAccountEmail.text = email
            binding.btnSettingsGoogleLogin.text = "Keluar"
        } else {
            binding.tvSettingsAccountEmail.text = "Belum login"
            binding.btnSettingsGoogleLogin.text = "Login"
        }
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

    private fun setupFloatingOverlayPreference() {
        val enabled = prefs.getBoolean(MainActivity.PREF_AUTO_FLOATING_PLAYER, true)
        binding.switchAutoFloating.isChecked = enabled
        updateOverlayPermissionUi()

        binding.switchAutoFloating.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean(MainActivity.PREF_AUTO_FLOATING_PLAYER, isChecked).apply()
            if (isChecked && !FloatingPlayerService.canDrawOverlay(requireContext())) {
                overlayPermissionLauncher.launch(
                    FloatingPlayerService.createOverlayPermissionIntent(requireContext())
                )
            } else {
                val msg = if (isChecked) {
                    "Floating Player otomatis saat keluar aplikasi diaktifkan"
                } else {
                    "Floating Player otomatis dimatikan"
                }
                Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show()
            }
        }

        binding.layoutOverlayPermissionRow.setOnClickListener {
            overlayPermissionLauncher.launch(
                FloatingPlayerService.createOverlayPermissionIntent(requireContext())
            )
        }
    }

    private fun updateOverlayPermissionUi() {
        if (_binding == null) return
        val granted = FloatingPlayerService.canDrawOverlay(requireContext())
        binding.tvOverlayPermissionStatus.text = if (granted) {
            "Izin tampil di atas aplikasi: Aktif"
        } else {
            "Izin tampil di atas aplikasi: Belum aktif"
        }
        binding.tvOverlayPermissionAction.text = if (granted) "Ubah" else "Izinkan"
    }

    override fun onResume() {
        super.onResume()
        updateOverlayPermissionUi()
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

    private fun setupDeveloperBranding() {
        binding.tvDeveloperInfo.text = "Dikembangkan oleh Zell / Zelldrys"
        binding.tvDeveloperEmail.text = "maxzelldrys@gmail.com"
        binding.tvDeveloperPhone.text = "088216166515"

        binding.btnContactEmail.setOnClickListener {
            try {
                val emailIntent = android.content.Intent(android.content.Intent.ACTION_SENDTO).apply {
                    data = android.net.Uri.parse("mailto:maxzelldrys@gmail.com?subject=Zellora Music Support")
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

    private fun setupAppThemeSelector() {
        val row = binding.layoutSettingsThemeChips
        row.removeAllViews()
        val themeManager = container.appThemeManager
        val activeId = themeManager.selectedThemeId.value
        val d = resources.displayMetrics.density

        themeManager.themes.forEach { theme ->
            val chip = android.widget.TextView(requireContext()).apply {
                text = if (theme.isVipOnly) "${theme.name} • VIP" else theme.name
                textSize = 12f
                setTextColor(android.graphics.Color.WHITE)
                setPadding((12 * d).toInt(), (7 * d).toInt(), (12 * d).toInt(), (7 * d).toInt())
                setBackgroundResource(
                    if (theme.id == activeId) com.auralis.music.R.drawable.bg_chip_selected
                    else com.auralis.music.R.drawable.bg_chip_unselected
                )
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = (8 * d).toInt() }
                setOnClickListener {
                    if (theme.isVipOnly && !container.vipManager.isVipActiveNow()) {
                        Toast.makeText(
                            requireContext(),
                            "Tema warna aplikasi khusus pengguna Zellora VIP",
                            Toast.LENGTH_SHORT
                        ).show()
                        dismiss()
                        (activity as? MainActivity)?.openVipUpgrade()
                    } else {
                        themeManager.selectTheme(theme.id)
                        setupAppThemeSelector()
                    }
                }
            }
            row.addView(chip)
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
