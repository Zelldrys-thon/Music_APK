package com.auralis.music.ui.profile

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.auralis.music.AuralisApplication
import com.auralis.music.BuildConfig
import com.auralis.music.R
import com.auralis.music.core.model.Track
import com.auralis.music.databinding.FragmentProfileBinding
import com.auralis.music.ui.adapter.TrackRowAdapter
import com.auralis.music.ui.playlist.SelectPlaylistBottomSheet
import com.auralis.music.ui.update.UpdateBottomSheetDialogFragment
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class ProfileFragment : Fragment() {

    private var _binding: FragmentProfileBinding? = null
    private val binding get() = _binding!!

    private val container by lazy {
        (requireActivity().application as AuralisApplication).container
    }

    private val viewModel: ProfileViewModel by viewModels {
        ProfileViewModel.Factory(
            playlistRepository = container.playlistRepository,
            historyRepository = container.historyRepository
        )
    }

    private lateinit var trackAdapter: TrackRowAdapter
    private var displayedTracks: List<Track> = emptyList()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentProfileBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupRecyclerView()
        setupListeners()
        observeViewModel()
    }

    private fun setupRecyclerView() {
        trackAdapter = TrackRowAdapter(
            onTrackClick = { clickedTrack ->
                val index = displayedTracks.indexOfFirst { it.id == clickedTrack.id }.coerceAtLeast(0)
                container.globalMusicPlayer.playQueue(displayedTracks, index)
                (activity as? com.auralis.music.ui.MainActivity)?.openNowPlayingPlayer()
            },
            onFavoriteToggle = { track ->
                viewModel.toggleFavorite(track)
            },
            onMoreOptionsClick = { track ->
                SelectPlaylistBottomSheet.newInstance(track).show(
                    parentFragmentManager,
                    "select_playlist_dialog"
                )
            }
        )

        binding.rvProfileTracks.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = trackAdapter
            isNestedScrollingEnabled = false
        }
    }

    private fun setupListeners() {
        binding.tvBannerVersionCode.text = "v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE}) • Periksa GitHub Release"

        binding.btnOpenSettings.setOnClickListener {
            SettingsBottomSheetDialogFragment.newInstance().show(
                parentFragmentManager,
                "settings_dialog"
            )
        }

        binding.cardProfileVipBanner.setOnClickListener {
            (activity as? com.auralis.music.ui.MainActivity)?.openVipUpgrade()
        }

        renderAppThemeChips()

        binding.cardProfileUpdateBanner.setOnClickListener {
            UpdateBottomSheetDialogFragment.newInstance().show(
                parentFragmentManager,
                "update_dialog"
            )
        }

        binding.btnTabFavorites.setOnClickListener {
            viewModel.selectTab(ProfileTab.FAVORITES)
        }

        binding.btnTabHistory.setOnClickListener {
            viewModel.selectTab(ProfileTab.HISTORY)
        }
    }

    private fun observeViewModel() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    container.vipManager.vipStatus.collect { status ->
                        val isVip = container.vipManager.isVipActiveNow()
                        binding.tvProfileVipTitle.text = if (isVip) {
                            if (status.isLifetime) "Zellora VIP Selamanya" else "Zellora VIP Aktif"
                        } else {
                            "Upgrade ke Zellora VIP"
                        }
                        binding.tvProfileVipCta.text = if (isVip) "Kelola" else "Upgrade"
                    }
                }
                // Combine stats and active tab tracks
                launch {
                    viewModel.favorites.collect { favs ->
                        binding.tvStatFavorites.text = favs.size.toString()
                    }
                }

                launch {
                    viewModel.playlists.collect { playlists ->
                        binding.tvStatPlaylists.text = playlists.size.toString()
                    }
                }

                launch {
                    viewModel.history.collect { history ->
                        binding.tvStatHistory.text = history.size.toString()
                    }
                }

                launch {
                    combine(
                        viewModel.selectedTab,
                        viewModel.favorites,
                        viewModel.history
                    ) { tab, favs, history ->
                        Triple(tab, favs, history)
                    }.collect { (tab, favs, history) ->
                        updateTabUi(tab, favs, history)
                    }
                }
            }
        }
    }

    private fun updateTabUi(tab: ProfileTab, favs: List<Track>, history: List<Track>) {
        val colorPrimary = ContextCompat.getColor(requireContext(), R.color.brand_primary)
        val colorSurface = ContextCompat.getColor(requireContext(), R.color.glass_surface)
        val colorTextActive = ContextCompat.getColor(requireContext(), R.color.white)
        val colorTextInactive = ContextCompat.getColor(requireContext(), R.color.chip_text_inactive)

        when (tab) {
            ProfileTab.FAVORITES -> {
                binding.btnTabFavorites.backgroundTintList = ColorStateList.valueOf(colorPrimary)
                binding.btnTabFavorites.setTextColor(colorTextActive)

                binding.btnTabHistory.backgroundTintList = ColorStateList.valueOf(colorSurface)
                binding.btnTabHistory.setTextColor(colorTextInactive)

                displayedTracks = favs
                trackAdapter.submitList(favs)

                if (favs.isEmpty()) {
                    binding.layoutEmptyProfileTracks.visibility = View.VISIBLE
                    binding.rvProfileTracks.visibility = View.GONE
                    binding.tvEmptyProfileTitle.text = "Belum Ada Lagu Favorit"
                    binding.tvEmptyProfileDesc.text = "Ketuk ikon hati pada lagu apa pun untuk menyimpannya di sini."
                } else {
                    binding.layoutEmptyProfileTracks.visibility = View.GONE
                    binding.rvProfileTracks.visibility = View.VISIBLE
                }
            }

            ProfileTab.HISTORY -> {
                binding.btnTabHistory.backgroundTintList = ColorStateList.valueOf(colorPrimary)
                binding.btnTabHistory.setTextColor(colorTextActive)

                binding.btnTabFavorites.backgroundTintList = ColorStateList.valueOf(colorSurface)
                binding.btnTabFavorites.setTextColor(colorTextInactive)

                displayedTracks = history
                trackAdapter.submitList(history)

                if (history.isEmpty()) {
                    binding.layoutEmptyProfileTracks.visibility = View.VISIBLE
                    binding.rvProfileTracks.visibility = View.GONE
                    binding.tvEmptyProfileTitle.text = "Riwayat Putar Kosong"
                    binding.tvEmptyProfileDesc.text = "Lagu yang kamu dengarkan akan otomatis tercatat di sini."
                } else {
                    binding.layoutEmptyProfileTracks.visibility = View.GONE
                    binding.rvProfileTracks.visibility = View.VISIBLE
                }
            }
        }
    }

    private fun renderAppThemeChips() {
        val row = binding.layoutAppThemeChips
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
                    if (theme.id == activeId) R.drawable.bg_chip_selected else R.drawable.bg_chip_unselected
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
                        (activity as? com.auralis.music.ui.MainActivity)?.openVipUpgrade()
                    } else {
                        themeManager.selectTheme(theme.id)
                        renderAppThemeChips()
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
        fun newInstance(): ProfileFragment = ProfileFragment()
    }
}
