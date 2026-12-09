package com.auralis.music.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.auralis.music.R
import com.auralis.music.databinding.ItemCategoryChipBinding
import com.auralis.music.ui.common.GlassGlintEffect

class CategoryChipAdapter(
    private val categories: List<String>,
    private val onCategorySelected: (String) -> Unit
) : RecyclerView.Adapter<CategoryChipAdapter.ChipViewHolder>() {

    var selectedIndex: Int = 0
        private set

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ChipViewHolder {
        val binding = ItemCategoryChipBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ChipViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ChipViewHolder, position: Int) {
        holder.bind(categories[position], position == selectedIndex)
    }

    override fun getItemCount(): Int = categories.size

    inner class ChipViewHolder(
        private val binding: ItemCategoryChipBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(category: String, isSelected: Boolean) {
            binding.tvCategoryName.text = category
            val context = binding.root.context

            if (isSelected) {
                binding.tvCategoryName.setBackgroundResource(R.drawable.bg_chip_selected)
                binding.tvCategoryName.setTextColor(ContextCompat.getColor(context, R.color.white))
            } else {
                binding.tvCategoryName.setBackgroundResource(R.drawable.bg_chip_unselected)
                binding.tvCategoryName.setTextColor(ContextCompat.getColor(context, R.color.chip_text_inactive))
            }

            GlassGlintEffect.attachToView(binding.tvCategoryName)

            binding.root.setOnClickListener {
                val previousIndex = selectedIndex
                selectedIndex = bindingAdapterPosition
                notifyItemChanged(previousIndex)
                notifyItemChanged(selectedIndex)
                onCategorySelected(category)
            }
        }
    }
}
