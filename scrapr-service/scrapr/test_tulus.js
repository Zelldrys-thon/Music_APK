const scrapr = require('./index');

async function testTulusTrack() {
  const url = 'https://open.spotify.com/track/4R9G7azXaZe93KTX65P9fU'; // Tulus - Teh Hijau
  console.log('Testing Tulus - Teh Hijau across all 4 scrapr Spotify methods:');

  for (const method of ['spotisaver', 'spotidown', 'spotmate', 'soundloaders']) {
    try {
      console.log(`\n--- Testing ${method} ---`);
      const res = await scrapr.spotify[method](url);
      console.log(`${method} result:`, {
        status: res.status,
        title: res.result?.title,
        artist: res.result?.artist,
        album: res.result?.album,
        thumbnail: res.result?.thumbnail,
        downloadCount: res.result?.downloads?.length
      });
    } catch (e) {
      console.log(`${method} threw:`, e.message);
    }
  }
}

testTulusTrack();
