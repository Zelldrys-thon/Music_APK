package com.auralis.music.ui.vip

import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.ImageView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.auralis.music.AuralisApplication
import com.auralis.music.R
import com.auralis.music.databinding.FragmentVipUpgradeBinding
import com.auralis.music.vip.VipPaymentConfig
import com.auralis.music.vip.VipStatus
import com.auralis.music.vip.VipTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class VipUpgradeFragment : Fragment() {

    private var _binding: FragmentVipUpgradeBinding? = null
    private val binding get() = _binding!!

    private val vipManager by lazy {
        (requireActivity().application as AuralisApplication).container.vipManager
    }

    private lateinit var packageAdapter: VipPackageAdapter
    private lateinit var transactionAdapter: VipTransactionAdapter
    private var selectedMethod: String = "BCA_TRANSFER"
    private var activeTransaction: VipTransaction? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentVipUpgradeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupRecyclerViews()
        setupActions()
        observeVipState()

        binding.etVipServerUrl.setText(vipManager.getBackendBaseUrl())
        refreshBackendData()
    }

    private fun setupRecyclerViews() {
        packageAdapter = VipPackageAdapter { pkg ->
            binding.etProofNominal.setText(pkg.price.toString())
        }
        binding.rvVipPackages.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = packageAdapter
        }

        transactionAdapter = VipTransactionAdapter { tx ->
            activeTransaction = tx
            selectedMethod = tx.paymentMethod
            updatePaymentMethodButtons()
            renderActiveInvoice(tx, vipManager.paymentConfig.value)
        }
        binding.rvVipTransactions.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = transactionAdapter
        }
    }

    private fun setupActions() {
        binding.btnVipBack.setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        binding.btnRefreshVip.setOnClickListener {
            refreshBackendData()
        }

        binding.btnRetryLoadPackages.setOnClickListener {
            refreshBackendData()
        }

        binding.btnSaveVipServer.setOnClickListener {
            val url = binding.etVipServerUrl.text.toString().trim()
            if (!url.startsWith("http://") && !url.startsWith("https://")) {
                Toast.makeText(requireContext(), "URL harus diawali http:// atau https://", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            vipManager.setBackendBaseUrl(url)
            refreshBackendData()
        }

        binding.btnMethodBca.setOnClickListener {
            selectedMethod = "BCA_TRANSFER"
            updatePaymentMethodButtons()
            activeTransaction?.let { renderActiveInvoice(it, vipManager.paymentConfig.value) }
        }

        binding.btnMethodQris.setOnClickListener {
            val cfg = vipManager.paymentConfig.value
            selectedMethod = if (cfg?.qris?.autoVerifySupported == true) "QRIS_GATEWAY" else "QRIS_STATIC"
            updatePaymentMethodButtons()
            activeTransaction?.let { renderActiveInvoice(it, cfg) }
        }

        binding.btnCreateInvoice.setOnClickListener {
            val selectedPkg = packageAdapter.getSelectedPackage()
            if (selectedPkg == null) {
                Toast.makeText(requireContext(), "Pilih paket VIP terlebih dahulu", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            binding.btnCreateInvoice.isEnabled = false
            viewLifecycleOwner.lifecycleScope.launch {
                val result = vipManager.createTransaction(selectedPkg.id, selectedMethod)
                if (_binding == null) return@launch
                binding.btnCreateInvoice.isEnabled = true
                result.onSuccess { tx ->
                    activeTransaction = tx
                    renderActiveInvoice(tx, vipManager.paymentConfig.value)
                    Toast.makeText(requireContext(), "Invoice ${tx.transactionId} dibuat", Toast.LENGTH_SHORT).show()
                }.onFailure { err ->
                    Toast.makeText(requireContext(), err.message ?: "Gagal membuat invoice", Toast.LENGTH_SHORT).show()
                }
            }
        }

        binding.btnCopyBca.setOnClickListener {
            val acct = binding.tvBcaNumber.text.toString().trim()
            val cm = requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("Rekening BCA", acct))
            Toast.makeText(requireContext(), "No. rekening BCA disalin: $acct", Toast.LENGTH_SHORT).show()
        }

        binding.ivQrisPreview.setOnClickListener { showZoomedQrisDialog() }
        binding.btnZoomQris.setOnClickListener { showZoomedQrisDialog() }
        binding.btnSaveQris.setOnClickListener { saveOriginalQrisToGallery() }

        binding.btnSubmitProof.setOnClickListener {
            val tx = activeTransaction
            if (tx == null) {
                Toast.makeText(requireContext(), "Buat invoice terlebih dahulu", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val ref = binding.etProofReference.text.toString().trim()
            val nominalText = binding.etProofNominal.text.toString().trim()
            val nominal = nominalText.toLongOrNull() ?: 0L
            if (ref.length < 3) {
                Toast.makeText(requireContext(), "Masukkan nama pengirim / referensi transfer", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (nominal != tx.amount) {
                Toast.makeText(
                    requireContext(),
                    "Nominal harus tepat ${VipPackageAdapter.formatRupiah(tx.amount)}",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            binding.btnSubmitProof.isEnabled = false
            viewLifecycleOwner.lifecycleScope.launch {
                val res = vipManager.submitProof(tx.transactionId, ref, "Nominal: Rp $nominal")
                if (_binding == null) return@launch
                binding.btnSubmitProof.isEnabled = true
                res.onSuccess { updated ->
                    activeTransaction = updated
                    renderActiveInvoice(updated, vipManager.paymentConfig.value)
                    Toast.makeText(
                        requireContext(),
                        "Bukti terkirim (WAITING_VERIFICATION). VIP aktif setelah admin memverifikasi mutasi.",
                        Toast.LENGTH_LONG
                    ).show()
                }.onFailure { err ->
                    Toast.makeText(requireContext(), err.message ?: "Gagal mengirim bukti", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun observeVipState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    vipManager.vipStatus.collect { status ->
                        renderVipStatus(status)
                    }
                }
                launch {
                    vipManager.packages.collect { pkgs ->
                        packageAdapter.submitPackages(pkgs)
                        binding.panelPackagesOffline.visibility = if (pkgs.isEmpty()) View.VISIBLE else View.GONE
                        binding.rvVipPackages.visibility = if (pkgs.isEmpty()) View.GONE else View.VISIBLE
                        if (binding.etProofNominal.text.isNullOrBlank()) {
                            pkgs.firstOrNull()?.let { binding.etProofNominal.setText(it.price.toString()) }
                        }
                    }
                }
                launch {
                    vipManager.paymentConfig.collect { cfg ->
                        activeTransaction?.let { renderActiveInvoice(it, cfg) }
                    }
                }
                launch {
                    vipManager.transactions.collect { list ->
                        transactionAdapter.submitList(list)
                        if (activeTransaction == null && list.isNotEmpty()) {
                            activeTransaction = list.first()
                            renderActiveInvoice(list.first(), vipManager.paymentConfig.value)
                        }
                    }
                }
            }
        }
    }

    private fun refreshBackendData() {
        binding.tvVipConnectionNote.visibility = View.VISIBLE
        binding.tvVipConnectionNote.text = "Menghubungkan ke server VIP..."
        viewLifecycleOwner.lifecycleScope.launch {
            val res = vipManager.refreshConfigAndStatus()
            vipManager.refreshTransactions()
            if (_binding == null) return@launch
            res.onSuccess {
                binding.tvVipConnectionNote.visibility = View.GONE
            }.onFailure { err ->
                binding.tvVipConnectionNote.visibility = View.VISIBLE
                binding.tvVipConnectionNote.text =
                    "Belum terhubung ke server VIP (${err.message}). Pastikan backend berjalan dan URL sesuai."
            }
        }
    }

    private fun renderVipStatus(status: VipStatus) {
        val active = vipManager.isVipActiveNow()
        if (active) {
            binding.tvVipStatusBadge.text = if (status.isLifetime) {
                "Status Akun: VIP SELAMANYA"
            } else {
                "Status Akun: VIP AKTIF"
            }
            binding.tvVipStatusBadge.setTextColor(Color.parseColor("#4ADE80"))
            val expiryInfo = if (status.isLifetime) {
                "Masa aktif permanen. Semua fitur kreator & tema aktif."
            } else {
                val fmt = SimpleDateFormat("dd MMM yyyy HH:mm", Locale("id", "ID"))
                val expText = status.vipExpiresAt?.let { fmt.format(Date(it)) } ?: "-"
                "Aktif hingga $expText (diverifikasi server)."
            }
            binding.tvVipStatusDetail.text = expiryInfo
        } else {
            binding.tvVipStatusBadge.text = "Status Akun: Gratis"
            binding.tvVipStatusBadge.setTextColor(Color.WHITE)
            binding.tvVipStatusDetail.text =
                "Upgrade ke VIP untuk ekspor Poster Live MP4 1080p, format kartu lengkap, latar & lagu custom, serta tema warna aplikasi."
        }
    }

    private fun updatePaymentMethodButtons() {
        val isBca = selectedMethod == "BCA_TRANSFER"
        binding.btnMethodBca.alpha = if (isBca) 1.0f else 0.55f
        binding.btnMethodQris.alpha = if (!isBca) 1.0f else 0.55f
    }

    private fun renderActiveInvoice(tx: VipTransaction, cfg: VipPaymentConfig?) {
        binding.panelActiveInvoice.visibility = View.VISIBLE
        binding.tvInvoiceHeader.text = "Invoice ${tx.transactionId} • ${tx.status}"
        binding.tvInvoiceAmount.text = "Nominal: ${VipPackageAdapter.formatRupiah(tx.amount)}"
        binding.etProofNominal.setText(tx.amount.toString())

        val isBca = tx.paymentMethod == "BCA_TRANSFER"
        binding.panelBcaInstructions.visibility = if (isBca) View.VISIBLE else View.GONE
        binding.panelQrisInstructions.visibility = if (!isBca) View.VISIBLE else View.GONE

        if (cfg != null) {
            binding.tvBcaOwner.text = "${cfg.bca.bankName} • ${cfg.bca.accountName}"
            binding.tvBcaNumber.text = cfg.bca.accountNumber
            if (cfg.qris.autoVerifySupported) {
                binding.tvQrisSteps.text =
                    "1. Pindai QRIS dinamis di atas.\n2. Nominal terverifikasi otomatis oleh payment gateway resmi melalui webhook."
            }
        }

        val canSubmitProof = tx.status == "PENDING" || tx.status == "WAITING_VERIFICATION"
        binding.etProofReference.visibility = if (canSubmitProof) View.VISIBLE else View.GONE
        binding.etProofNominal.visibility = if (canSubmitProof) View.VISIBLE else View.GONE
        binding.btnSubmitProof.visibility = if (canSubmitProof) View.VISIBLE else View.GONE
    }

    private fun showZoomedQrisDialog() {
        val dialog = Dialog(requireContext(), android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val img = ImageView(requireContext()).apply {
            setBackgroundColor(Color.WHITE)
            setImageResource(R.drawable.qris_original)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(36, 36, 36, 36)
            setOnClickListener { dialog.dismiss() }
        }
        dialog.setContentView(img)
        dialog.show()
    }

    private fun saveOriginalQrisToGallery() {
        viewLifecycleOwner.lifecycleScope.launch {
            val saved = withContext(Dispatchers.IO) {
                try {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, "Zellora_QRIS_${System.currentTimeMillis()}.jpg")
                        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Zellora")
                            put(MediaStore.Images.Media.IS_PENDING, 1)
                        }
                    }
                    val resolver = requireContext().contentResolver
                    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@withContext false
                    resolver.openOutputStream(uri)?.use { out ->
                        resources.openRawResource(R.drawable.qris_original).use { input ->
                            input.copyTo(out)
                        }
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        values.clear()
                        values.put(MediaStore.Images.Media.IS_PENDING, 0)
                        resolver.update(uri, values, null, null)
                    }
                    true
                } catch (_: Exception) {
                    false
                }
            }
            if (_binding == null) return@launch
            Toast.makeText(
                requireContext(),
                if (saved) "Gambar QRIS asli tersimpan di Galeri (Pictures/Zellora)" else "Gagal menyimpan gambar QRIS",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        fun newInstance(): VipUpgradeFragment = VipUpgradeFragment()
    }
}
