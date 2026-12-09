package com.auralis.music.ui.vip

import android.graphics.Color
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.auralis.music.databinding.ItemVipTransactionBinding
import com.auralis.music.vip.VipTransaction
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class VipTransactionAdapter(
    private val onClick: (VipTransaction) -> Unit
) : RecyclerView.Adapter<VipTransactionAdapter.Holder>() {

    private val items = mutableListOf<VipTransaction>()
    private val dateFmt = SimpleDateFormat("dd MMM yyyy HH:mm", Locale("id", "ID"))

    fun submitList(list: List<VipTransaction>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val binding = ItemVipTransactionBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return Holder(binding)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class Holder(private val binding: ItemVipTransactionBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(tx: VipTransaction) {
            binding.tvTxId.text = tx.transactionId
            binding.tvTxStatus.text = tx.status
            binding.tvTxStatus.setTextColor(
                when (tx.status) {
                    "PAID" -> Color.parseColor("#4ADE80")
                    "WAITING_VERIFICATION" -> Color.parseColor("#FACC15")
                    "REJECTED", "EXPIRED", "REFUNDED" -> Color.parseColor("#F87171")
                    else -> Color.WHITE
                }
            )
            val methodLabel = when (tx.paymentMethod) {
                "BCA_TRANSFER" -> "BCA Transfer"
                "QRIS_GATEWAY" -> "QRIS Dinamis"
                else -> "QRIS"
            }
            binding.tvTxMeta.text = "${tx.packageName} • ${VipPackageAdapter.formatRupiah(tx.amount)} • $methodLabel"
            binding.tvTxExpiry.text = "Dibuat: ${dateFmt.format(Date(tx.createdAt))} • Kedaluwarsa: ${dateFmt.format(Date(tx.expiresAt))}"
            binding.root.setOnClickListener { onClick(tx) }
        }
    }
}
