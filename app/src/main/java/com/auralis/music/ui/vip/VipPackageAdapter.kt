package com.auralis.music.ui.vip

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.auralis.music.R
import com.auralis.music.databinding.ItemVipPackageBinding
import com.auralis.music.vip.VipPackage
import java.text.NumberFormat
import java.util.Locale

class VipPackageAdapter(
    private val onSelect: (VipPackage) -> Unit
) : RecyclerView.Adapter<VipPackageAdapter.Holder>() {

    private val items = mutableListOf<VipPackage>()
    var selectedPackageId: String? = null
        private set

    fun submitPackages(list: List<VipPackage>) {
        items.clear()
        items.addAll(list)
        if (selectedPackageId == null || items.none { it.id == selectedPackageId }) {
            selectedPackageId = items.firstOrNull()?.id
        }
        notifyDataSetChanged()
    }

    fun selectPackage(packageId: String) {
        selectedPackageId = packageId
        notifyDataSetChanged()
    }

    fun getSelectedPackage(): VipPackage? = items.firstOrNull { it.id == selectedPackageId }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val binding = ItemVipPackageBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return Holder(binding)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        holder.bind(items[position], items[position].id == selectedPackageId)
    }

    override fun getItemCount(): Int = items.size

    inner class Holder(private val binding: ItemVipPackageBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(pkg: VipPackage, isSelected: Boolean) {
            binding.tvPkgName.text = pkg.name
            val durationLabel = if (pkg.isLifetime) "Selamanya" else "${pkg.durationDays} Hari"
            val statusLabel = if (pkg.active) "Aktif" else "Nonaktif"
            binding.tvPkgDuration.text = "Durasi: $durationLabel • Status: $statusLabel"
            binding.tvPkgPrice.text = formatRupiah(pkg.price)

            if (pkg.badge.isNotBlank()) {
                binding.tvPkgBadge.visibility = View.VISIBLE
                binding.tvPkgBadge.text = pkg.badge
            } else {
                binding.tvPkgBadge.visibility = View.GONE
            }

            binding.tvPkgBenefits.text = pkg.benefits.joinToString("\n") { "• $it" }
            binding.root.setBackgroundResource(
                if (isSelected) R.drawable.bg_card_aurora else R.drawable.bg_glass_card
            )
            binding.root.setOnClickListener {
                selectedPackageId = pkg.id
                notifyDataSetChanged()
                onSelect(pkg)
            }
        }
    }

    companion object {
        fun formatRupiah(amount: Long): String {
            val nf = NumberFormat.getNumberInstance(Locale("id", "ID"))
            return "Rp ${nf.format(amount)}"
        }
    }
}
