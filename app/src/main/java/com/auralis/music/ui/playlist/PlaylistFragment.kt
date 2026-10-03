package com.auralis.music.ui.playlist

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.auralis.music.AuralisApplication
import com.auralis.music.R
import com.auralis.music.core.model.Playlist
import com.auralis.music.databinding.FragmentPlaylistBinding
import com.auralis.music.ui.adapter.PlaylistCardAdapter
import kotlinx.coroutines.launch

class PlaylistFragment : Fragment() {

    private var _binding: FragmentPlaylistBinding? = null
    private val binding get() = _binding!!

    private val viewModel: PlaylistViewModel by viewModels {
        val container = (requireActivity().application as AuralisApplication).container
        PlaylistViewModel.Factory(container.playlistRepository)
    }

    private lateinit var playlistAdapter: PlaylistCardAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentPlaylistBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupRecyclerView()
        setupListeners()
        observeViewModel()
    }

    private fun setupRecyclerView() {
        playlistAdapter = PlaylistCardAdapter(
            onPlaylistClick = { playlist ->
                navigateToPlaylistDetail(playlist)
            },
            onEditPlaylist = { playlist ->
                CreateOrEditPlaylistDialog.newInstance(
                    id = playlist.id,
                    title = playlist.title,
                    desc = playlist.description
                ).show(parentFragmentManager, "edit_playlist_dialog")
            },
            onDeletePlaylist = { playlist ->
                showDeleteConfirmationDialog(playlist)
            }
        )

        binding.rvPlaylists.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = playlistAdapter
        }
    }

    private fun setupListeners() {
        binding.btnCreatePlaylist.setOnClickListener {
            openCreatePlaylistDialog()
        }

        binding.btnCreateFirstPlaylist.setOnClickListener {
            openCreatePlaylistDialog()
        }
    }

    private fun openCreatePlaylistDialog() {
        CreateOrEditPlaylistDialog.newInstance().show(
            parentFragmentManager,
            "create_playlist_dialog"
        )
    }

    private fun navigateToPlaylistDetail(playlist: Playlist) {
        val detailFragment = PlaylistDetailFragment.newInstance(
            id = playlist.id,
            title = playlist.title,
            desc = playlist.description,
            cover = playlist.coverImageUrl
        )

        parentFragmentManager.beginTransaction()
            .setCustomAnimations(
                android.R.anim.fade_in,
                android.R.anim.fade_out,
                android.R.anim.fade_in,
                android.R.anim.fade_out
            )
            .replace(R.id.fragment_container, detailFragment)
            .addToBackStack("playlist_detail")
            .commit()
    }

    private fun showDeleteConfirmationDialog(playlist: Playlist) {
        AlertDialog.Builder(requireContext(), com.google.android.material.R.style.Theme_MaterialComponents_DayNight_Dialog_Alert)
            .setTitle("Hapus Playlist?")
            .setMessage("Apakah Anda yakin ingin menghapus playlist \"${playlist.title}\"?")
            .setPositiveButton("Hapus") { _, _ ->
                viewModel.deletePlaylist(playlist.id)
                Toast.makeText(requireContext(), "Playlist dihapus", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun observeViewModel() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.playlists.collect { list ->
                    if (list.isEmpty()) {
                        binding.layoutEmptyPlaylists.visibility = View.VISIBLE
                        binding.rvPlaylists.visibility = View.GONE
                    } else {
                        binding.layoutEmptyPlaylists.visibility = View.GONE
                        binding.rvPlaylists.visibility = View.VISIBLE
                        playlistAdapter.submitList(list)
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        fun newInstance(): PlaylistFragment = PlaylistFragment()
    }
}
