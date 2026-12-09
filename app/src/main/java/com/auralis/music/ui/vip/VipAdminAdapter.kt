package com.auralis.music.ui.vip

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.auralis.music.databinding.ItemAdminVipTxBinding
import com.auralis.music.vip.VipTransaction
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class VipAdminAdapter(
    private val onApprove: (VipTransaction) -> Unit,
    private val onReject: (VipTransaction) -> Unit
) : RecyclerView.Adapter<VipAdminAdapter.Holder>() {

    private val items = mutableListOf<VipTransaction>()
    private val dateFmt = SimpleDateFormat("dd MMM HH:mm", Locale("id", "ID"))

    fun submitList(list: List<VipTransaction>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val binding = ItemAdminVipTxBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return Holder(binding)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class Holder(private val binding: ItemAdminVipTxBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(tx: VipTransaction) {
            binding.tvAdminTxTitle.text = "${tx.packageName} • ${VipPackageAdapter.formatRupiah(tx.amount)}"
            binding.tvAdminTxStatus.text = tx.status
            binding.tvAdminTxStatus.setTextColor(
                when (tx.status) {
                    "PAID" -> Color.parseColor("#4ADE80")
                    "WAITING_VERIFICATION" -> Color.parseColor("#FACC15")
                    "REJECTED", "EXPIRED", "REFUNDED" -> Color.parseColor("#F87171")
                    else -> Color.WHITE
                }
            )
            binding.tvAdminTxInfo.text = "ID: ${tx.transactionId} • User: ${tx.userId} • ${tx.paymentMethod} • ${dateFmt.format(Date(tx.createdAt))}"
            binding.tvAdminTxProof.text = if (!tx.proofReference.isNullOrBlank()) {
                "Pengirim/Bukti: ${tx.proofReference} (${tx.proofNote.orEmpty()})"
            } else {
                "Belum ada bukti pengirim"
            }

            val actionable = tx.status == "WAITING_VERIFICATION" || tx.status == "PENDING"
            binding.layoutAdminActions.visibility = if (actionable) View.VISIBLE else View.GONE
            binding.btnAdminApprove.setOnClickListener { onApprove(tx) }
            binding.btnAdminReject.setOnClickListener { onReject(tx) }
        }
    }
}
