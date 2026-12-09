package com.auralis.music.ui.poster

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.auralis.music.AuralisApplication
import com.auralis.music.core.model.Track
import com.auralis.music.core.result.Resource
import com.auralis.music.databinding.DialogPosterTrackSearchBinding
import com.auralis.music.ui.adapter.SearchSuggestionAdapter
import com.auralis.music.ui.adapter.TrackRowAdapter
import com.auralis.music.ui.common.ZelloraBottomSheetDialogFragment
import com.auralis.music.ui.search.SearchSuggestionProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder

class PosterTrackSearchBottomSheet : ZelloraBottomSheetDialogFragment() {

    override val expandFullHeight: Boolean = true

    private var _binding: DialogPosterTrackSearchBinding? = null
    private val binding get() = _binding!!

    private val container by lazy {
        (requireActivity().application as AuralisApplication).container
    }

    private val httpClient by lazy { OkHttpClient() }
    private lateinit var resultsAdapter: TrackRowAdapter
    private lateinit var suggestionAdapter: SearchSuggestionAdapter
    private var searchJob: Job? = null
    private var suggestionJob: Job? = null
    private var isSettingQueryProgrammatically = false
    private var itunesCooldownUntilMs: Long = 0L

    var onTrackChosen: ((Track) -> Unit)? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = DialogPosterTrackSearchBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        resultsAdapter = TrackRowAdapter(
            onTrackClick = { track ->
                onTrackChosen?.invoke(track)
                dismiss()
            },
            onFavoriteToggle = {},
            onMoreOptionsClick = {}
        )
        binding.rvPosterSearchResults.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = resultsAdapter
        }

        suggestionAdapter = SearchSuggestionAdapter { selectedSuggestion ->
            isSettingQueryProgrammatically = true
            binding.etPosterTrackQuery.setText(selectedSuggestion)
            binding.etPosterTrackQuery.setSelection(selectedSuggestion.length)
            isSettingQueryProgrammatically = false
            binding.rvPosterSearchSuggestions.visibility = View.GONE
            triggerSearch(selectedSuggestion, withDebounce = false)
        }
        binding.rvPosterSearchSuggestions.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = suggestionAdapter
        }

        binding.btnClosePosterSearch.setOnClickListener { dismiss() }

        binding.etPosterTrackQuery.doAfterTextChanged { text ->
            if (isSettingQueryProgrammatically) return@doAfterTextChanged
            val q = text?.toString()?.trim().orEmpty()
            updateSuggestions(q)
            triggerSearch(q, withDebounce = true)
        }

        binding.etPosterTrackQuery.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                binding.rvPosterSearchSuggestions.visibility = View.GONE
                triggerSearch(binding.etPosterTrackQuery.text?.toString()?.trim().orEmpty(), withDebounce = false)
                true
            } else {
                false
            }
        }

        // Show Beranda songs immediately on open
        loadBerandaSuggestions()
    }

    private fun updateSuggestions(query: String) {
        suggestionJob?.cancel()
        if (query.length < 2) {
            binding.rvPosterSearchSuggestions.visibility = View.GONE
            return
        }
        suggestionJob = viewLifecycleOwner.lifecycleScope.launch {
            val list = SearchSuggestionProvider.fetchSuggestions(
                query = query,
                localTracks = container.cachedBerandaTracks.value,
                maxItems = 5
            )
            if (_binding == null) return@launch
            if (list.isEmpty()) {
                binding.rvPosterSearchSuggestions.visibility = View.GONE
            } else {
                suggestionAdapter.submitList(list)
                binding.rvPosterSearchSuggestions.visibility = View.VISIBLE
            }
        }
    }

    private fun loadBerandaSuggestions() {
        searchJob?.cancel()
        suggestionJob?.cancel()
        binding.rvPosterSearchSuggestions.visibility = View.GONE
        val cached = container.cachedBerandaTracks.value
        if (cached.isNotEmpty()) {
            binding.pbPosterSearchInline.visibility = View.GONE
            binding.layoutPosterSearchLoading.visibility = View.GONE
            binding.tvPosterSearchEmpty.visibility = View.GONE
            binding.rvPosterSearchResults.visibility = View.VISIBLE
            resultsAdapter.submitList(cached)
            return
        }

        showLoadingState()
        searchJob = viewLifecycleOwner.lifecycleScope.launch {
            container.musicRepository.getTrendingTracks(20).collect { res ->
                if (_binding == null) return@collect
                if (res is Resource.Success && res.data.isNotEmpty()) {
                    binding.pbPosterSearchInline.visibility = View.GONE
                    binding.layoutPosterSearchLoading.visibility = View.GONE
                    binding.tvPosterSearchEmpty.visibility = View.GONE
                    binding.rvPosterSearchResults.visibility = View.VISIBLE
                    resultsAdapter.submitList(res.data)
                }
            }
        }
    }

    private fun triggerSearch(query: String, withDebounce: Boolean) {
        searchJob?.cancel()
        if (query.length < 2) {
            loadBerandaSuggestions()
            return
        }

        // Show loading indicators IMMEDIATELY while debouncing and querying
        showLoadingState()

        searchJob = viewLifecycleOwner.lifecycleScope.launch {
            if (withDebounce) delay(320L)
            val tracks = queryMusicCatalogWithFallback(query)
            if (_binding == null) return@launch

            if (tracks.isEmpty()) {
                showIdleState("Lagu tidak ditemukan untuk \"$query\"")
            } else {
                binding.pbPosterSearchInline.visibility = View.GONE
                binding.layoutPosterSearchLoading.visibility = View.GONE
                binding.tvPosterSearchEmpty.visibility = View.GONE
                binding.rvPosterSearchResults.visibility = View.VISIBLE
                resultsAdapter.submitList(tracks)
            }
        }
    }

    private fun showLoadingState() {
        binding.pbPosterSearchInline.visibility = View.VISIBLE
        binding.layoutPosterSearchLoading.visibility = View.VISIBLE
        binding.tvPosterSearchEmpty.visibility = View.GONE
        binding.rvPosterSearchResults.visibility = View.GONE
    }

    private fun showIdleState(message: String) {
        binding.pbPosterSearchInline.visibility = View.GONE
        binding.layoutPosterSearchLoading.visibility = View.GONE
        binding.rvPosterSearchResults.visibility = View.GONE
        binding.tvPosterSearchEmpty.visibility = View.VISIBLE
        binding.tvPosterSearchEmpty.text = message
    }

    private suspend fun queryMusicCatalogWithFallback(query: String): List<Track> = coroutineScope {
        val repoDeferred = async(Dispatchers.IO) {
            try {
                val res = container.musicRepository.searchTracks(query)
                    .firstOrNull { it is Resource.Success || it is Resource.Error }
                if (res is Resource.Success) res.data else emptyList()
            } catch (_: Exception) {
                emptyList()
            }
        }

        val itunesDeferred = async(Dispatchers.IO) {
            if (System.currentTimeMillis() < itunesCooldownUntilMs) return@async emptyList()
            try {
                val encoded = URLEncoder.encode(query, "UTF-8")
                val req = Request.Builder()
                    .url("https://itunes.apple.com/search?term=$encoded&entity=song&limit=15")
                    .header("User-Agent", "Zellora-Android/1.0.4")
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.code == 429 || resp.code == 403) {
                        itunesCooldownUntilMs = System.currentTimeMillis() + 12_000L
                        emptyList()
                    } else if (resp.isSuccessful) {
                        val raw = resp.body?.string().orEmpty()
                        val results = JSONObject(raw).optJSONArray("results")
                        val list = mutableListOf<Track>()
                        if (results != null) {
                            for (i in 0 until results.length()) {
                                val obj = results.getJSONObject(i)
                                val title = obj.optString("trackName")
                                if (title.isNotBlank()) {
                                    val artist = obj.optString("artistName", "Artis")
                                    val album = obj.optString("collectionName", "")
                                    val art100 = obj.optString("artworkUrl100", "")
                                    val coverHighRes = art100.replace("100x100bb", "600x600bb")
                                    val durationSec = (obj.optLong("trackTimeMillis", 0L) / 1000L).toInt()
                                    val genre = obj.optString("primaryGenreName", "Musik")
                                    val releaseYear = obj.optString("releaseDate", "").take(4)
                                    list.add(
                                        Track(
                                            id = "itunes_${obj.optLong("trackId", i.toLong())}",
                                            title = title,
                                            artistName = artist,
                                            albumTitle = album,
                                            durationSeconds = durationSec,
                                            audioUrl = obj.optString("previewUrl", ""),
                                            coverImageUrl = coverHighRes,
                                            releaseDate = releaseYear,
                                            genre = if (releaseYear.isNotBlank()) "$genre • $releaseYear" else genre,
                                            source = "iTunes"
                                        )
                                    )
                                }
                            }
                        }
                        list
                    } else {
                        emptyList()
                    }
                }
            } catch (_: Exception) {
                emptyList()
            }
        }

        val repoTracks = repoDeferred.await()
        val itunesTracks = itunesDeferred.await()
        (repoTracks + itunesTracks).distinctBy { "${it.title.lowercase().trim()}|${it.artistName.lowercase().trim()}" }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        searchJob?.cancel()
        _binding = null
    }

    companion object {
        fun newInstance(): PosterTrackSearchBottomSheet = PosterTrackSearchBottomSheet()
    }
}
