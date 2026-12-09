const assert = require('assert');
const { app, normalizeSpotifyInput, resolveWithScrapr, normalizeToAuralisTracks } = require('./server');

async function runTests() {
  console.log('--- Running Scrapr Bridge Service Tests ---');

  // Test 1: normalizeSpotifyInput
  console.log('\n[Test 1] Testing normalizeSpotifyInput...');
  assert.strictEqual(
    normalizeSpotifyInput('4R9G7azXaZe93KTX65P9fU'),
    'https://open.spotify.com/track/4R9G7azXaZe93KTX65P9fU',
    'Direct 22-char Spotify ID should be converted to track URL'
  );
  assert.strictEqual(
    normalizeSpotifyInput('spotify:track:4R9G7azXaZe93KTX65P9fU'),
    'https://open.spotify.com/track/4R9G7azXaZe93KTX65P9fU',
    'spotify: URI should be converted to track URL'
  );
  assert.strictEqual(
    normalizeSpotifyInput('https://open.spotify.com/track/4R9G7azXaZe93KTX65P9fU?si=abc'),
    'https://open.spotify.com/track/4R9G7azXaZe93KTX65P9fU',
    'Query params should be cleaned'
  );
  console.log('-> normalizeSpotifyInput passed');

  // Test 2: Resolve Indonesian Track (Tulus - Teh Hijau)
  console.log('\n[Test 2] Testing resolution of Indonesian Track (Tulus - Teh Hijau)...');
  const tulusUrl = 'https://open.spotify.com/track/4R9G7azXaZe93KTX65P9fU';
  const tulusRes = await resolveWithScrapr(tulusUrl);
  console.log('Resolver used:', tulusRes.resolverUsed);
  console.log('Title:', tulusRes.data?.title);
  console.log('Artist:', tulusRes.data?.artist);
  console.log('Album:', tulusRes.data?.album);
  console.log('Thumbnail:', tulusRes.data?.thumbnail);
  assert.ok(tulusRes.success, 'Tulus track should resolve successfully');
  assert.ok(tulusRes.data?.title.includes('Teh Hijau'), 'Track title should contain Teh Hijau');
  console.log('-> Indonesian track resolution passed');

  // Test 3: Normalization to Auralis Track Model
  console.log('\n[Test 3] Testing normalization to Auralis Track Model...');
  const fakeEmbed = {
    id: '4R9G7azXaZe93KTX65P9fU',
    title: 'Teh Hijau',
    artist: 'Tulus',
    durationSeconds: 213,
    previewUrl: 'https://p.scdn.co/mp3-preview/test',
    coverUrl: 'https://i.scdn.co/image/test',
    releaseDate: '2026-01-01'
  };
  const normalized = normalizeToAuralisTracks(tulusRes, fakeEmbed, '4R9G7azXaZe93KTX65P9fU');
  assert.ok(Array.isArray(normalized), 'Output should be an array of tracks');
  assert.ok(normalized.length > 0, 'Output should have at least 1 track');
  const track = normalized[0];
  console.log('Normalized Track Sample:', track);
  assert.strictEqual(track.id, 'spotify_4R9G7azXaZe93KTX65P9fU');
  assert.strictEqual(track.source, 'Spotify (Scrapr)');
  assert.strictEqual(track.audioUrl, 'https://p.scdn.co/mp3-preview/test');
  assert.strictEqual(track.playbackInfo.isStreamAvailable, true);
  console.log('-> Normalization passed');

  // Test 4: Resolution of Indonesian Top 50 Playlist
  console.log('\n[Test 4] Testing resolution of Top 50 Indonesia Playlist...');
  const playlistUrl = 'https://open.spotify.com/playlist/37i9dQZEVXbObFQZ3JLcXt';
  const playlistRes = await resolveWithScrapr(playlistUrl);
  console.log('Playlist resolver used:', playlistRes.resolverUsed);
  console.log('Playlist tracks count:', playlistRes.data?.tracks?.length || playlistRes.data?.trackCount);
  assert.ok(playlistRes.success, 'Playlist should resolve successfully');
  console.log('-> Playlist resolution passed');

  // Test 5: Fallback and Error Handling when resolver fails
  console.log('\n[Test 5] Testing error handling when input is invalid...');
  const invalidRes = await resolveWithScrapr('https://open.spotify.com/track/invalidtrackid1234567890');
  console.log('Invalid track result success:', invalidRes.success);
  assert.strictEqual(invalidRes.success, false, 'Invalid track should gracefully fail without crashing');
  console.log('-> Error handling passed');

  console.log('\n=======================================');
  console.log(' ALL SCRAPR BRIDGE SERVICE TESTS PASSED');
  console.log('=======================================');
}

runTests().catch(err => {
  console.error('Test failed:', err);
  process.exit(1);
});
