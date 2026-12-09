const scrapr = require('./index');

async function testIndo() {
  const url = 'https://open.spotify.com/track/2Ih29un2Pvmp7snAVItND9'; // Tulus - Hati-Hati di Jalan

  for (const method of ['spotisaver', 'spotidown', 'spotmate', 'soundloaders']) {
    try {
      const res = await scrapr.spotify[method](url);
      console.log(`${method}:`, res.status, res.message || res.result?.title);
    } catch (e) {
      console.log(`${method} error:`, e.message);
    }
  }
}

testIndo();
