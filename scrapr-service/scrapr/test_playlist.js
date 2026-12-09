const scrapr = require('./index');

async function testPlaylist() {
  const url = 'https://open.spotify.com/playlist/37i9dQZEVXbObFQZ3JLcXt';
  console.log('Testing Top 50 Indonesia with spotisaver:');
  try {
    const res = await scrapr.spotify.spotisaver(url);
    console.log('Status:', res.status);
    if (res.status) {
      console.log('Playlist Title:', res.result?.title);
      console.log('Track Count:', res.result?.trackCount);
      console.log('Sample Tracks:');
      console.dir(res.result?.tracks?.slice(0, 5), { depth: 3 });
    } else {
      console.log('Error message:', res.message);
    }
  } catch (e) {
    console.log('Threw:', e.message);
  }
}

testPlaylist();
