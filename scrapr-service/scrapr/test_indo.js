const scrapr = require('./index');

async function testIndo() {
  const url = 'https://open.spotify.com/track/3T6l36YxS4xY6H2uH0O9kC'; // Sheila on 7 - Dan...
  console.log('Testing Sheila On 7 - Dan... with scrapr.spotify methods:');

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
        downloadCount: res.result?.downloads?.length,
        downloads: res.result?.downloads
      });
    } catch (e) {
      console.log(`${method} threw:`, e.message);
    }
  }
}

testIndo();
