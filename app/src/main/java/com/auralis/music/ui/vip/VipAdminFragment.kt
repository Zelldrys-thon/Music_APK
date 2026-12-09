package com.auralis.music.ui.vip

import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.auralis.music.AuralisApplication
import com.auralis.music.R
import com.auralis.music.databinding.FragmentVipAdminBinding
import kotlinx.coroutines.launch

class VipAdminFragment : Fragment() {

    private var _binding: FragmentVipAdminBinding? = null
    private val binding get() = _binding!!

    private val vipManager by lazy {
        (requireActivity().application as AuralisApplication).container.vipManager
    }

    private lateinit var adminAdapter: VipAdminAdapter
    private var activeFilter: String? = "WAITING_VERIFICATION"

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentVipAdminBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        adminAdapter = VipAdminAdapter(
            onApprove = { tx -> reviewTransaction(tx.transactionId, approve = true) },
            onReject = { tx -> reviewTransaction(tx.transactionId, approve = false) }
        )
        binding.rvAdminTransactions.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = adminAdapter
        }

        binding.btnAdminBack.setOnClickListener { parentFragmentManager.popBackStack() }
        binding.btnAdminLogin.setOnClickListener { loadTransactions() }
        binding.btnAdminRefresh.setOnClickListener { loadTransactions() }

        renderFilterChips()

        val savedKey = vipManager.getSavedAdminKey()
        if (savedKey.isNotBlank()) {
            binding.etAdminKey.setText(savedKey)
            loadTransactions()
        }
    }

    private fun renderFilterChips() {
        val row = binding.layoutAdminFilters
        row.removeAllViews()
        val d = resources.displayMetrics.density
        val filters = listOf(
            "Menunggu Verifikasi" to "WAITING_VERIFICATION",
            "Pending" to "PENDING",
            "Lunas (PAID)" to "PAID",
            "Semua" to null
        )
        filters.forEach { (label, value) ->
            val selected = activeFilter == value
            val chip = TextView(requireContext()).apply {
                text = label
                textSize = 12f
                setTextColor(Color.WHITE)
                setPadding((11 * d).toInt(), (6 * d).toInt(), (11 * d).toInt(), (6 * d).toInt())
                setBackgroundResource(if (selected) R.drawable.bg_chip_selected else R.drawable.bg_chip_unselected)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = (8 * d).toInt() }
                setOnClickListener {
                    activeFilter = value
                    renderFilterChips()
                    loadTransactions()
                }
            }
            row.addView(chip)
        }
    }

    private fun loadTransactions() {
        val key = binding.etAdminKey.text.toString().trim()
        if (key.isBlank()) {
            Toast.makeText(requireContext(), "Masukkan ADMIN_API_KEY terlebih dahulu", Toast.LENGTH_SHORT).show()
            return
        }
        vipManager.saveAdminKey(key)
        binding.tvAdminStatus.text = "Memuat daftar transaksi..."

        viewLifecycleOwner.lifecycleScope.launch {
            val res = vipManager.fetchAdminTransactions(key, activeFilter)
            if (_binding == null) return@launch
            res.onSuccess { list ->
                adminAdapter.submitList(list)
                binding.tvAdminStatus.text = if (list.isEmpty()) {
                    "Belum ada transaksi pada filter ini."
                } else {
                    "Menampilkan ${list.size} transaksi."
                }
            }.onFailure { err ->
                adminAdapter.submitList(emptyList())
                binding.tvAdminStatus.text = "Gagal memuat: ${err.message}"
            }
        }
    }

    private fun reviewTransaction(txId: String, approve: Boolean) {
        val key = binding.etAdminKey.text.toString().trim()
        if (key.isBlank()) return
        viewLifecycleOwner.lifecycleScope.launch {
            val res = vipManager.adminReviewTransaction(key, txId, approve)
            if (_binding == null) return@launch
            res.onSuccess {
                Toast.makeText(
                    requireContext(),
                    if (approve) "Transaksi disetujui & VIP diaktifkan!" else "Transaksi ditolak.",
                    Toast.LENGTH_SHORT
                ).show()
                loadTransactions()
            }.onFailure { err ->
                Toast.makeText(requireContext(), err.message ?: "Gagal memproses", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        fun newInstance(): VipAdminFragment = VipAdminFragment()
    }
}
