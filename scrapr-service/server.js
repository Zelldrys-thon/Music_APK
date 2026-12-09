const express = require('express');
const cors = require('cors');
const axios = require('axios');
const cheerio = require('cheerio');
const path = require('path');
const { VipStore } = require('./vip/vipStore');
const { createVipRouter } = require('./vip/vipRoutes');

// Import exact Spotify scrapers from @coflyn/scrapr
const { spotisaver, spotidown, spotmate, soundloaders } = require('./scrapr/lib/spotify');

const app = express();
const PORT = process.env.PORT || 3000;

app.use(cors());
app.use(express.json());
app.use(express.urlencoded({ extended: true }));

// Safe debugging logger (no credentials, no tokens)
function logDebug(message, extra = {}) {
  const timestamp = new Date().toISOString();
  console.log(`[${timestamp}] [ScraprBridge] ${message}`, Object.keys(extra).length ? JSON.stringify(extra) : '');
}

/**
 * Normalizes user input into a canonical Spotify URL.
 * Accepts full URLs, spotify: URIs, or 22-char track IDs.
 */
function normalizeSpotifyInput(rawInput) {
  if (!rawInput || typeof rawInput !== 'string') return '';
  const trimmed = rawInput.trim();

  // Handle spotify:track:id or spotify:album:id or spotify:playlist:id
  if (trimmed.startsWith('spotify:')) {
    const parts = trimmed.split(':');
    if (parts.length >= 3) {
      const type = parts[1];
      const id = parts[2];
      return `https://open.spotify.com/${type}/${id}`;
    }
  }

  // Handle direct 22-character alphanumeric Spotify ID
  if (/^[a-zA-Z0-9]{22}$/.test(trimmed)) {
    return `https://open.spotify.com/track/${trimmed}`;
  }

  // Handle URL
  if (trimmed.startsWith('http://') || trimmed.startsWith('https://')) {
    return trimmed.split('?')[0];
  }

  return trimmed;
}

/**
 * Extracts Spotify Track ID from a Spotify URL.
 */
function extractSpotifyTrackId(url) {
  const match = url.match(/spotify\.com\/track\/([a-zA-Z0-9]+)/i);
  return match ? match[1] : null;
}

/**
 * Fetches official, legal audio preview and metadata from Spotify embed.
 */
async function fetchSpotifyEmbedMetadata(trackId) {
  if (!trackId) return null;
  try {
    const embedUrl = `https://open.spotify.com/embed/track/${trackId}`;
    const res = await axios.get(embedUrl, {
      headers: {
        'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36'
      },
      timeout: 8000
    });

    const $ = cheerio.load(res.data);
    let embedEntity = null;

    $('script').each((_, el) => {
      const text = $(el).html() || '';
      if (text.includes('"entity":{')) {
        try {
          const json = JSON.parse(text);
          embedEntity = json.props?.pageProps?.state?.data?.entity;
        } catch (_) {}
      }
    });

    if (embedEntity) {
      const previewUrl = embedEntity.audioPreview?.url || '';
      const artistNames = Array.isArray(embedEntity.artists)
        ? embedEntity.artists.map(a => a.name).join(', ')
        : (embedEntity.artists || '');

      let coverUrl = '';
      if (embedEntity.visualIdentity?.image && Array.isArray(embedEntity.visualIdentity.image)) {
        coverUrl = embedEntity.visualIdentity.image[0]?.url || '';
      }

      return {
        id: embedEntity.id || trackId,
        title: embedEntity.title || embedEntity.name || '',
        artist: artistNames,
        durationSeconds: embedEntity.duration ? Math.round(embedEntity.duration / 1000) : 0,
        previewUrl,
        coverUrl,
        releaseDate: embedEntity.releaseDate?.isoString || ''
      };
    }
  } catch (err) {
    logDebug('Embed metadata fetch failed (non-fatal)', { trackId, error: err.message });
  }
  return null;
}

/**
 * Runs a scraper function with a strict timeout.
 */
async function runWithTimeout(fn, arg, timeoutMs = 12000) {
  return Promise.race([
    fn(arg),
    new Promise((_, reject) =>
      setTimeout(() => reject(new Error(`Resolver timeout after ${timeoutMs}ms`)), timeoutMs)
    )
  ]);
}

/**
 * Resolves a Spotify URL using the 4 resolvers from @coflyn/scrapr with automatic fallback:
 * 1. spotisaver
 * 2. spotidown
 * 3. spotmate
 * 4. soundloaders
 */
async function resolveWithScrapr(spotifyUrl) {
  const resolvers = [
    { name: 'spotisaver', fn: spotisaver },
    { name: 'spotidown', fn: spotidown },
    { name: 'spotmate', fn: spotmate },
    { name: 'soundloaders', fn: soundloaders }
  ];

  let lastError = null;

  for (const resolver of resolvers) {
    try {
      logDebug(`Attempting resolver: ${resolver.name}`, { url: spotifyUrl });
      const res = await runWithTimeout(resolver.fn, spotifyUrl);
      if (res && res.status && res.result) {
        logDebug(`Resolver succeeded: ${resolver.name}`, { title: res.result.title });
        return {
          success: true,
          resolverUsed: resolver.name,
          data: res.result
        };
      } else {
        logDebug(`Resolver returned failure: ${resolver.name}`, { message: res?.message || 'No result' });
        lastError = res?.message || 'No result';
      }
    } catch (err) {
      logDebug(`Resolver threw error: ${resolver.name}`, { error: err.message });
      lastError = err.message;
    }
  }

  return {
    success: false,
    message: lastError || 'All Scrapr Spotify resolvers failed to resolve target URL'
  };
}

/**
 * Maps Scrapr and embed results into Auralis's standard Track model JSON.
 */
function normalizeToAuralisTracks(scraprResult, embedMeta, fallbackTrackId) {
  const result = scraprResult.data;
  const tracks = [];

  // Multi-track (Playlist or Album from spotisaver / spotidown)
  if (Array.isArray(result.tracks) && result.tracks.length > 0) {
    for (const t of result.tracks) {
      const trackId = t.id || `spotify_item_${t.index}`;
      const title = t.title || t.name || 'Unknown Title';
      const artist = t.artist || result.artist || 'Unknown Artist';
      const album = t.album || result.album || result.title || '';
      const duration = t.duration || 0;
      const thumbnail = t.thumbnail || result.thumbnail || '';

      tracks.push({
        id: `spotify_${trackId}`,
        title,
        artistName: artist,
        albumTitle: album,
        durationSeconds: duration,
        audioUrl: '', // Will be updated if preview is found
        coverImageUrl: thumbnail,
        releaseDate: '',
        genre: 'Music',
        playCount: 0,
        isFavorite: false,
        source: 'Spotify (Scrapr)',
        playbackInfo: {
          streamUrl: '',
          mimeType: 'audio/mpeg',
          bitrate: 160000,
          isStreamAvailable: false,
          statusMessage: 'Preview audio tidak tersedia. Full-track Spotify dilindungi hak cipta.'
        }
      });
    }
    return tracks;
  }

  // Single track
  const trackId = fallbackTrackId || embedMeta?.id || 'spotify_track';
  const title = embedMeta?.title || result.title || 'Unknown Title';
  const artist = embedMeta?.artist || result.artist || '';
  const album = result.album || '';
  const duration = embedMeta?.durationSeconds || (result.duration ? Number(result.duration) : 0);
  const cover = embedMeta?.coverUrl || result.thumbnail || '';
  const preview = embedMeta?.previewUrl || '';
  const hasPreview = Boolean(preview && preview.startsWith('http'));

  tracks.push({
    id: `spotify_${trackId}`,
    title,
    artistName: artist.ifBlank ? artist : (artist || 'Unknown Artist'),
    albumTitle: album,
    durationSeconds: duration,
    audioUrl: hasPreview ? preview : '',
    coverImageUrl: cover,
    releaseDate: embedMeta?.releaseDate || '',
    genre: 'Music',
    playCount: 0,
    isFavorite: false,
    source: 'Spotify (Scrapr)',
    playbackInfo: {
      streamUrl: hasPreview ? preview : '',
      mimeType: 'audio/mpeg',
      bitrate: 160000,
      isStreamAvailable: hasPreview,
      statusMessage: hasPreview
        ? 'Preview resmi Spotify (30 detik)'
        : 'Preview audio tidak tersedia. Full-track Spotify dilindungi hak cipta.'
    }
  });

  return tracks;
}

// Health check endpoint
app.get('/health', (req, res) => {
  res.json({
    status: 'ok',
    service: 'auralis-scrapr-bridge',
    timestamp: new Date().toISOString()
  });
});

/**
 * Main resolution endpoint.
 * Accepts:
 * POST /api/spotify/resolve { "input": "https://open.spotify.com/track/..." }
 * GET /api/spotify/resolve?input=...
 */
app.all('/api/spotify/resolve', async (req, res) => {
  const rawInput = req.body?.input || req.query?.input || req.query?.url || '';

  if (!rawInput) {
    return res.status(400).json({
      success: false,
      message: 'Parameter "input" atau "url" diperlukan'
    });
  }

  const spotifyUrl = normalizeSpotifyInput(rawInput);
  logDebug(`Processing resolve request`, { rawInput, normalized: spotifyUrl });

  const trackId = extractSpotifyTrackId(spotifyUrl);

  try {
    // 1. Fetch official legal embed preview in parallel (if trackId exists)
    const embedPromise = trackId ? fetchSpotifyEmbedMetadata(trackId) : Promise.resolve(null);

    // 2. Resolve metadata via @coflyn/scrapr (spotisaver -> spotidown -> spotmate -> soundloaders)
    const scraprPromise = resolveWithScrapr(spotifyUrl);

    const [embedMeta, scraprResult] = await Promise.all([embedPromise, scraprPromise]);

    if (!scraprResult.success && !embedMeta) {
      logDebug(`Resolution failed for input`, { input: spotifyUrl, reason: scraprResult.message });
      return res.status(404).json({
        success: false,
        message: scraprResult.message || 'Lagu/konten Spotify tidak ditemukan'
      });
    }

    // Combine Scrapr metadata and Embed preview
    const effectiveScraprResult = scraprResult.success
      ? scraprResult
      : {
          data: {
            title: embedMeta?.title || 'Spotify Track',
            artist: embedMeta?.artist || '',
            thumbnail: embedMeta?.coverUrl || ''
          }
        };

    const tracks = normalizeToAuralisTracks(effectiveScraprResult, embedMeta, trackId);

    logDebug(`Resolved successfully`, {
      trackCount: tracks.length,
      firstTrack: tracks[0]?.title,
      hasPreview: tracks[0]?.playbackInfo?.isStreamAvailable
    });

    return res.json({
      success: true,
      count: tracks.length,
      resolver: scraprResult.resolverUsed || 'spotify-embed',
      data: tracks
    });
  } catch (err) {
    logDebug(`Internal server error during resolution`, { error: err.message });
    return res.status(500).json({
      success: false,
      message: `Gagal memproses resolver: ${err.message}`
    });
  }
});

// Mount VIP Payment, Verification & Admin Routes
const vipStore = new VipStore();
app.use(createVipRouter(vipStore));

// Start bridge server
if (require.main === module) {
  app.listen(PORT, '0.0.0.0', () => {
    console.log(`=======================================================`);
    console.log(` Auralis Scrapr Spotify Resolver Bridge Service`);
    console.log(` Running on: http://localhost:${PORT}`);
    console.log(` Ready to serve Auralis Android App fallback requests`);
    console.log(`=======================================================`);
  });
}

app.normalizeSpotifyInput = normalizeSpotifyInput;
app.resolveWithScrapr = resolveWithScrapr;
app.normalizeToAuralisTracks = normalizeToAuralisTracks;
app.app = app;
module.exports = app;
