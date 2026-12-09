const axios = require('axios');

async function testToken() {
  try {
    const res = await axios.get('https://open.spotify.com/get_access_token', {
      headers: {
        'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36'
      }
    });
    console.log('Token response:', res.data);
    if (res.data?.accessToken) {
      const searchRes = await axios.get('https://api.spotify.com/v1/search?q=' + encodeURIComponent('Tulus Monokrom') + '&type=track&limit=5', {
        headers: {
          'Authorization': `Bearer ${res.data.accessToken}`
        }
      });
      console.log('Tracks count:', searchRes.data?.tracks?.items?.length);
      console.log('First track:', {
        id: searchRes.data?.tracks?.items[0]?.id,
        name: searchRes.data?.tracks?.items[0]?.name,
        artists: searchRes.data?.tracks?.items[0]?.artists?.map(a => a.name),
        preview_url: searchRes.data?.tracks?.items[0]?.preview_url
      });
    }
  } catch (e) {
    console.error('Error:', e.message, e.response?.data);
  }
}

testToken();
