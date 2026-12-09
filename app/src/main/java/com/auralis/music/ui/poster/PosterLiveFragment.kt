package com.auralis.music.ui.poster

import android.app.ProgressDialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.auralis.music.AuralisApplication
import com.auralis.music.R
import com.auralis.music.core.model.Track
import com.auralis.music.databinding.FragmentPosterLiveBinding
import com.auralis.music.databinding.ItemPosterLayerRowBinding
import com.auralis.music.ui.MainActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PosterLiveFragment : Fragment() {

    private var _binding: FragmentPosterLiveBinding? = null
    private val binding get() = _binding!!

    private var activeTheme: PosterTheme = PosterTheme.ALL[3] // Ungu Galaksi
    private val musicCards = mutableListOf<PosterMusicCard>()
    private var photoLayer = PosterPhotoLayer()
    private var currentSelection: PosterLayerSelection = PosterLayerSelection.None
    private var videoSettings = PosterVideoSettings()
    private var isSyncingSliders = false

    private val defaultCardSlots = listOf(
        Triple(0.24f, 0.27f, -7f),
        Triple(0.76f, 0.25f, 6f),
        Triple(0.22f, 0.72f, -6f),
        Triple(0.78f, 0.74f, 5f)
    )

    private val vipManager by lazy {
        (requireActivity().application as AuralisApplication).container.vipManager
    }

    private val pickPhotoLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            loadAndProcessUserPhoto(uri)
        }
    }

    private val pickCustomBgLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            viewLifecycleOwner.lifecycleScope.launch {
                val bmp = withContext(Dispatchers.IO) { decodeSampledBitmap(uri, maxDim = 1280) }
                if (bmp != null && _binding != null) {
                    videoSettings = videoSettings.copy(customBgBitmap = bmp)
                    binding.posterLiveCanvas.videoSettings = videoSettings
                    Toast.makeText(requireContext(), "Background custom diterapkan", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private val pickCustomAudioLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null && _binding != null) {
            val name = uri.lastPathSegment?.substringAfterLast('/') ?: "Lagu Custom"
            videoSettings = videoSettings.copy(audioUri = uri.toString(), audioTitle = name, audioStartSec = 0)
            binding.panelCustomAudioTrim.visibility = View.VISIBLE
            binding.tvCustomAudioName.text = name
            binding.seekAudioStartSec.progress = 0
            binding.tvAudioStartValue.text = "Mulai: 0 dtk"
            Toast.makeText(requireContext(), "Lagu video dipilih: $name", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentPosterLiveBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        ensureDefaultFiveCards()
        setupCanvasCallbacks()
        setupThemeUi()
        setupActions()
        setupTransformAndVideoSettingSliders()
        renderCardStyleChips()
        syncUi()
    }

    private fun ensureDefaultFiveCards() {
        if (musicCards.isNotEmpty()) return
        for (slotNum in 1..4) {
            val (defX, defY, defRot) = defaultCardSlots[slotNum - 1]
            musicCards.add(
                PosterMusicCard(
                    slotId = "card_$slotNum",
                    slotNumber = slotNum,
                    normX = defX,
                    normY = defY,
                    scale = 1.0f,
                    baseRotationDeg = defRot,
                    floatPhase = slotNum * 1.1f
                )
            )
        }
    }

    private fun setupCanvasCallbacks() {
        binding.posterLiveCanvas.apply {
            theme = activeTheme
            musicCards = this@PosterLiveFragment.musicCards.toList()
            photoLayer = this@PosterLiveFragment.photoLayer
            selection = currentSelection

            onPhotoPlaceholderTapped = {
                pickPhotoLauncher.launch("image/*")
            }

            onEmptyCardTapped = { slotId ->
                openTrackSearchForSlot(slotId)
            }

            onSelectionChanged = { newSel ->
                currentSelection = newSel
                rebuildLayerStackRows()
                syncCardTransformPanel()
            }

            onPhotoTransformChanged = { nx, ny, sc ->
                this@PosterLiveFragment.photoLayer =
                    this@PosterLiveFragment.photoLayer.copy(normX = nx, normY = ny, scale = sc)
            }

            onCardTransformChanged = { slotId, nx, ny, sc ->
                val idx = this@PosterLiveFragment.musicCards.indexOfFirst { it.slotId == slotId }
                if (idx >= 0) {
                    this@PosterLiveFragment.musicCards[idx] =
                        this@PosterLiveFragment.musicCards[idx].copy(normX = nx, normY = ny, scale = sc)
                }
            }
        }
    }

    private fun setupThemeUi() {
        updateActiveThemeHeader()
        buildThemeCircleGrid()

        binding.btnChangePosterBg.setOnClickListener {
            val panel = binding.panelThemePaletteSquare
            panel.visibility = if (panel.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        }
    }

    private fun updateActiveThemeHeader() {
        binding.tvActiveThemeName.text = activeTheme.name
        val dot = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(activeTheme.startColor, activeTheme.midColor)
        ).apply {
            shape = GradientDrawable.OVAL
            setStroke((1.5f * resources.displayMetrics.density).toInt(), Color.WHITE)
        }
        binding.viewActiveThemeDot.background = dot
    }

    private fun buildThemeCircleGrid() {
        val grid = binding.gridThemeCircles
        grid.removeAllViews()
        val d = resources.displayMetrics.density

        PosterTheme.ALL.forEachIndexed { idx, themeOption ->
            val cell = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding((4 * d).toInt(), (6 * d).toInt(), (4 * d).toInt(), (6 * d).toInt())
                layoutParams = GridLayout.LayoutParams().apply {
                    width = 0
                    columnSpec = GridLayout.spec(idx % 4, 1f)
                    rowSpec = GridLayout.spec(idx / 4)
                }
            }

            val circleSize = (42 * d).toInt()
            val circle = View(requireContext()).apply {
                layoutParams = LinearLayout.LayoutParams(circleSize, circleSize)
                val isSelected = themeOption.id == activeTheme.id
                background = GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    intArrayOf(themeOption.startColor, themeOption.midColor, themeOption.endColor)
                ).apply {
                    shape = GradientDrawable.OVAL
                    setStroke(
                        ((if (isSelected) 2.8f else 1.2f) * d).toInt(),
                        if (isSelected) Color.WHITE else Color.argb(120, 255, 255, 255)
                    )
                }
            }

            val label = TextView(requireContext()).apply {
                text = themeOption.name
                textSize = 10f
                maxLines = 1
                gravity = Gravity.CENTER
                setTextColor(if (themeOption.id == activeTheme.id) Color.WHITE else Color.argb(190, 255, 255, 255))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (4 * d).toInt() }
            }

            cell.addView(circle)
            cell.addView(label)
            cell.setOnClickListener {
                activeTheme = themeOption
                binding.posterLiveCanvas.theme = themeOption
                updateActiveThemeHeader()
                buildThemeCircleGrid()
            }
            grid.addView(cell)
        }
    }

    private fun setupActions() {
        binding.btnPosterBack.setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        binding.switchAutoRemoveBg.setOnCheckedChangeListener { _, isChecked ->
            if (photoLayer.autoRemoveBg != isChecked) {
                photoLayer = photoLayer.copy(autoRemoveBg = isChecked)
                binding.posterLiveCanvas.photoLayer = photoLayer
            }
        }

        binding.btnAddMusicCard.setOnClickListener {
            val emptySlot = musicCards.firstOrNull { !it.hasTrack }?.slotId
            if (emptySlot == null && musicCards.size >= 4) {
                Toast.makeText(requireContext(), "Maksimal 4 kartu musik", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            openTrackSearchForSlot(emptySlot)
        }

        binding.btnExportPosterMp4.setOnClickListener {
            if (requireVipForFeature("Ekspor Video Poster Live 1080p MP4")) {
                exportPosterAsMp4()
            }
        }

        binding.btnPickCustomBg.setOnClickListener {
            if (requireVipForFeature("Background Poster Custom")) {
                pickCustomBgLauncher.launch("image/*")
            }
        }

        binding.btnPickCustomAudio.setOnClickListener {
            if (requireVipForFeature("Lagu Video Custom")) {
                pickCustomAudioLauncher.launch("audio/*")
            }
        }
    }

    private fun requireVipForFeature(featureName: String): Boolean {
        if (vipManager.isVipActiveNow()) return true
        android.app.AlertDialog.Builder(requireContext())
            .setTitle("Khusus Zellora VIP")
            .setMessage("Fitur \"$featureName\" hanya tersedia untuk pengguna VIP. Upgrade mulai Rp 5.000 melalui BCA atau QRIS.")
            .setPositiveButton("Lihat Paket VIP") { _, _ ->
                (activity as? MainActivity)?.openVipUpgrade()
            }
            .setNegativeButton("Nanti", null)
            .show()
        return false
    }

    private fun renderCardStyleChips() {
        val row = binding.layoutCardStyleChips
        row.removeAllViews()
        val d = resources.displayMetrics.density
        PosterCardStyle.entries.forEach { style ->
            val selected = videoSettings.cardStyle == style
            val chip = TextView(requireContext()).apply {
                text = if (style.isVipOnly) "${style.label} • VIP" else style.label
                textSize = 12f
                setTextColor(Color.WHITE)
                setPadding((11 * d).toInt(), (6 * d).toInt(), (11 * d).toInt(), (6 * d).toInt())
                setBackgroundResource(if (selected) R.drawable.bg_chip_selected else R.drawable.bg_chip_unselected)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = (8 * d).toInt() }
                setOnClickListener {
                    if (style.isVipOnly && !requireVipForFeature("Format Kartu ${style.label}")) return@setOnClickListener
                    videoSettings = videoSettings.copy(cardStyle = style)
                    binding.posterLiveCanvas.videoSettings = videoSettings
                    renderCardStyleChips()
                }
            }
            row.addView(chip)
        }
    }

    private fun openTrackSearchForSlot(targetSlotId: String?) {
        PosterTrackSearchBottomSheet.newInstance().apply {
            onTrackChosen = { track ->
                if (targetSlotId != null) {
                    fillMusicCardSlot(targetSlotId, track)
                } else {
                    addMusicCardFromTrack(track)
                }
            }
        }.show(parentFragmentManager, "poster_track_search")
    }

    private fun fillMusicCardSlot(slotId: String, track: Track) {
        val idx = musicCards.indexOfFirst { it.slotId == slotId }
        if (idx < 0) {
            addMusicCardFromTrack(track)
            return
        }
        musicCards[idx] = musicCards[idx].copy(
            trackId = track.id,
            title = track.displayTitle,
            artist = track.artistName,
            coverUrl = track.coverImageUrl,
            coverBitmap = null
        )
        currentSelection = PosterLayerSelection.MusicCard(slotId)
        syncUi()
        loadCoverForSlot(slotId, track.coverImageUrl)
    }

    private fun loadCoverForSlot(slotId: String, coverUrl: String) {
        if (coverUrl.isBlank()) return
        viewLifecycleOwner.lifecycleScope.launch {
            val bmp = loadBitmapFromUrl(coverUrl)
            if (bmp != null) {
                val idx = musicCards.indexOfFirst { it.slotId == slotId }
                if (idx >= 0) {
                    musicCards[idx] = musicCards[idx].copy(coverBitmap = bmp)
                    if (_binding != null) {
                        binding.posterLiveCanvas.musicCards = musicCards.toList()
                    }
                }
            }
        }
    }

    private fun addMusicCardFromTrack(track: Track) {
        if (musicCards.size >= 4) return
        val usedNums = musicCards.map { it.slotNumber }.toSet()
        val nextNum = (1..4).first { it !in usedNums }
        val (defX, defY, defRot) = defaultCardSlots[nextNum - 1]
        val slotId = "card_$nextNum"

        val newCard = PosterMusicCard(
            slotId = slotId,
            slotNumber = nextNum,
            trackId = track.id,
            title = track.displayTitle,
            artist = track.artistName,
            coverUrl = track.coverImageUrl,
            coverBitmap = null,
            normX = defX,
            normY = defY,
            scale = 1.0f,
            baseRotationDeg = defRot,
            floatPhase = nextNum * 1.1f
        )
        musicCards.add(newCard)
        currentSelection = PosterLayerSelection.MusicCard(slotId)
        syncUi()
        loadCoverForSlot(slotId, track.coverImageUrl)
    }

    private fun loadAndProcessUserPhoto(uri: Uri) {
        viewLifecycleOwner.lifecycleScope.launch {
            val raw = withContext(Dispatchers.IO) {
                decodeSampledBitmap(uri, maxDim = 1080)
            } ?: return@launch

            val cutout = PosterBackgroundRemover.removeBackground(raw)
            photoLayer = photoLayer.copy(
                rawBitmap = raw,
                cutoutBitmap = cutout,
                autoRemoveBg = binding.switchAutoRemoveBg.isChecked,
                normX = 0.50f,
                normY = 0.63f,
                scale = 1.0f
            )
            currentSelection = PosterLayerSelection.Photo
            syncUi()
        }
    }

    private fun decodeSampledBitmap(uri: Uri, maxDim: Int): Bitmap? {
        val resolver = requireContext().contentResolver
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        val origW = boundsOpts.outWidth
        val origH = boundsOpts.outHeight
        if (origW <= 0 || origH <= 0) return null

        var sampleSize = 1
        while (origW / sampleSize > maxDim * 2 || origH / sampleSize > maxDim * 2) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return null

        val maxCurrent = maxOf(decoded.width, decoded.height)
        if (maxCurrent <= maxDim) return decoded

        val ratio = maxDim.toFloat() / maxCurrent.toFloat()
        val targetW = (decoded.width * ratio).toInt().coerceAtLeast(1)
        val targetH = (decoded.height * ratio).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
        if (scaled != decoded) decoded.recycle()
        return scaled
    }

    private suspend fun loadBitmapFromUrl(url: String): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val req = ImageRequest.Builder(requireContext())
                .data(url)
                .size(256)
                .allowHardware(false)
                .build()
            val res = ImageLoader(requireContext()).execute(req)
            if (res is SuccessResult) (res.drawable as? BitmapDrawable)?.bitmap else null
        } catch (_: Exception) {
            null
        }
    }

    private fun syncUi() {
        if (_binding == null) return
        binding.posterLiveCanvas.theme = activeTheme
        binding.posterLiveCanvas.musicCards = musicCards.toList()
        binding.posterLiveCanvas.photoLayer = photoLayer
        binding.posterLiveCanvas.selection = currentSelection
        binding.posterLiveCanvas.videoSettings = videoSettings

        binding.layoutAutoBgToggle.visibility = if (photoLayer.hasPhoto) View.VISIBLE else View.GONE
        val hasAvailableSlot = musicCards.size < 4 || musicCards.any { !it.hasTrack }
        binding.btnAddMusicCard.visibility = if (hasAvailableSlot) View.VISIBLE else View.GONE

        rebuildLayerStackRows()
        syncCardTransformPanel()
    }

    private fun setupTransformAndVideoSettingSliders() {
        val updateSelectedCard: ((PosterMusicCard) -> PosterMusicCard) -> Unit = { transform ->
            val selId = (currentSelection as? PosterLayerSelection.MusicCard)?.slotId
            if (selId != null) {
                val idx = musicCards.indexOfFirst { it.slotId == selId }
                if (idx >= 0) {
                    musicCards[idx] = transform(musicCards[idx])
                    binding.posterLiveCanvas.musicCards = musicCards.toList()
                }
            }
        }

        binding.seekRotX.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                val deg = (progress - 35).toFloat()
                binding.tvRotXValue.text = "${deg.toInt()}°"
                if (fromUser && !isSyncingSliders) updateSelectedCard { it.copy(rotXDeg = deg) }
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        binding.seekRotY.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                val deg = (progress - 35).toFloat()
                binding.tvRotYValue.text = "${deg.toInt()}°"
                if (fromUser && !isSyncingSliders) updateSelectedCard { it.copy(rotYDeg = deg) }
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        binding.seekRotZ.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                val deg = (progress - 45).toFloat()
                binding.tvRotZValue.text = "${deg.toInt()}°"
                if (fromUser && !isSyncingSliders) updateSelectedCard { it.copy(baseRotationDeg = deg) }
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        binding.seekCardOpacity.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                val pct = (progress + 15).coerceIn(15, 100)
                binding.tvCardOpacityValue.text = "$pct%"
                if (fromUser && !isSyncingSliders) updateSelectedCard { it.copy(opacity = pct / 100f) }
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        binding.seekVideoDuration.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                val sec = (progress + 5).coerceIn(5, 20)
                binding.tvVideoDurationValue.text = "$sec detik"
                if (fromUser) {
                    videoSettings = videoSettings.copy(durationSec = sec)
                    binding.posterLiveCanvas.videoSettings = videoSettings
                }
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        binding.seekMotionFrequency.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                val freq = 0.5f + progress * 0.1f
                binding.tvMotionFrequencyValue.text = String.format("%.1fx", freq)
                if (fromUser) {
                    videoSettings = videoSettings.copy(motionFrequency = freq)
                    binding.posterLiveCanvas.videoSettings = videoSettings
                }
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        binding.seekAudioStartSec.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                binding.tvAudioStartValue.text = "Mulai: $progress dtk"
                if (fromUser) {
                    videoSettings = videoSettings.copy(audioStartSec = progress)
                }
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })
    }

    private fun syncCardTransformPanel() {
        if (_binding == null) return
        val selId = (currentSelection as? PosterLayerSelection.MusicCard)?.slotId
        val selectedCard = selId?.let { id -> musicCards.firstOrNull { it.slotId == id && it.hasTrack } }
        if (selectedCard == null) {
            binding.panelCardTransformControls.visibility = View.GONE
            return
        }

        binding.panelCardTransformControls.visibility = View.VISIBLE
        binding.tvTransformCardTitle.text = "Atur Kartu ${selectedCard.slotNumber} • ${selectedCard.title}"

        isSyncingSliders = true
        val rx = selectedCard.rotXDeg.toInt().coerceIn(-35, 35)
        val defaultRy = if (selectedCard.normX < 0.5f) 10f else -10f
        val ry = (selectedCard.rotYDeg ?: defaultRy).toInt().coerceIn(-35, 35)
        val rz = selectedCard.baseRotationDeg.toInt().coerceIn(-45, 45)
        val opPct = (selectedCard.opacity * 100f).toInt().coerceIn(15, 100)

        binding.seekRotX.progress = rx + 35
        binding.tvRotXValue.text = "${rx}°"
        binding.seekRotY.progress = ry + 35
        binding.tvRotYValue.text = "${ry}°"
        binding.seekRotZ.progress = rz + 45
        binding.tvRotZValue.text = "${rz}°"
        binding.seekCardOpacity.progress = opPct - 15
        binding.tvCardOpacityValue.text = "$opPct%"
        isSyncingSliders = false
    }

    private fun rebuildLayerStackRows() {
        if (_binding == null) return
        val container = binding.layoutPosterLayersStack
        container.removeAllViews()

        val inflater = LayoutInflater.from(requireContext())

        // Only show layers currently in the poster (no title, no +Foto, click-only)
        if (photoLayer.hasPhoto) {
            val rowBinding = ItemPosterLayerRowBinding.inflate(inflater, container, false)
            val isSelected = currentSelection is PosterLayerSelection.Photo
            rowBinding.tvLayerLabel.text = "Foto Kamu"
            rowBinding.viewLayerActiveDot.visibility = if (isSelected) View.VISIBLE else View.INVISIBLE
            rowBinding.root.alpha = if (isSelected) 1f else 0.85f
            rowBinding.root.setOnClickListener {
                currentSelection = PosterLayerSelection.Photo
                binding.posterLiveCanvas.selection = currentSelection
                rebuildLayerStackRows()
                syncCardTransformPanel()
            }
            rowBinding.btnLayerDelete.setOnClickListener {
                photoLayer = PosterPhotoLayer(autoRemoveBg = photoLayer.autoRemoveBg)
                if (currentSelection is PosterLayerSelection.Photo) {
                    currentSelection = PosterLayerSelection.None
                }
                syncUi()
            }
            container.addView(rowBinding.root)
        }

        musicCards.sortedBy { it.slotNumber }.forEach { card ->
            val rowBinding = ItemPosterLayerRowBinding.inflate(inflater, container, false)
            val isSelected = (currentSelection as? PosterLayerSelection.MusicCard)?.slotId == card.slotId
            rowBinding.tvLayerLabel.text = if (card.hasTrack) {
                "Kartu ${card.slotNumber} • ${card.title}"
            } else {
                "Kartu ${card.slotNumber} • Kosong (Ketuk pilih lagu)"
            }
            rowBinding.viewLayerActiveDot.visibility = if (isSelected) View.VISIBLE else View.INVISIBLE
            rowBinding.root.alpha = if (isSelected) 1f else 0.85f
            rowBinding.root.setOnClickListener {
                if (!card.hasTrack) {
                    openTrackSearchForSlot(card.slotId)
                } else {
                    currentSelection = PosterLayerSelection.MusicCard(card.slotId)
                    binding.posterLiveCanvas.selection = currentSelection
                    rebuildLayerStackRows()
                    syncCardTransformPanel()
                }
            }
            rowBinding.btnLayerDelete.setOnClickListener {
                musicCards.removeAll { it.slotId == card.slotId }
                if ((currentSelection as? PosterLayerSelection.MusicCard)?.slotId == card.slotId) {
                    currentSelection = PosterLayerSelection.None
                }
                syncUi()
            }
            container.addView(rowBinding.root)
        }
    }

    @Suppress("DEPRECATION")
    private fun exportPosterAsMp4() {
        val progressDialog = ProgressDialog(requireContext()).apply {
            setTitle("Mengekspor Poster Live")
            setMessage("Merender 1080x1920 MP4 (${videoSettings.durationSec} detik)...")
            setProgressStyle(ProgressDialog.STYLE_HORIZONTAL)
            max = 100
            setCancelable(false)
            show()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            val savedUri = PosterLiveMp4Exporter.exportToGallery(
                context = requireContext().applicationContext,
                theme = activeTheme,
                musicCards = musicCards.toList(),
                photoLayer = photoLayer,
                durationSec = videoSettings.durationSec,
                motionFrequency = videoSettings.motionFrequency,
                cardStyle = videoSettings.cardStyle,
                customBgBitmap = videoSettings.customBgBitmap,
                audioUri = videoSettings.audioUri,
                audioStartSec = videoSettings.audioStartSec
            ) { pct ->
                if (progressDialog.isShowing) {
                    progressDialog.progress = pct
                }
            }

            if (progressDialog.isShowing) progressDialog.dismiss()
            if (_binding == null) return@launch

            if (savedUri != null) {
                Toast.makeText(
                    requireContext(),
                    "Video Poster Live (1080x1920 MP4) tersimpan di Galeri!",
                    Toast.LENGTH_LONG
                ).show()
                try {
                    val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(savedUri, "video/mp4")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    startActivity(viewIntent)
                } catch (_: Exception) {
                }
            } else {
                Toast.makeText(requireContext(), "Gagal mengekspor video MP4", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        fun newInstance(): PosterLiveFragment = PosterLiveFragment()
    }
}
