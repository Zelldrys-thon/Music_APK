const axios = require('axios');
const cheerio = require('cheerio');

async function testSearch(query) {
  try {
    const res = await axios.get(`https://open.spotify.com/search/${encodeURIComponent(query)}`, {
      headers: {
        'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36'
      }
    });
    console.log('Search page status:', res.status);
    const $ = cheerio.load(res.data);
    const text = $('body').text();
    console.log('Body text snippet:', text.substring(0, 300));
    const scripts = [];
    $('script').each((i, el) => {
      const html = $(el).html() || '';
      if (html.includes('spotify:track:') || html.includes('/track/')) {
        scripts.push(html.substring(0, 200));
      }
    });
    console.log('Scripts with track:', scripts.length);
  } catch (e) {
    console.error('Search error:', e.message);
  }
}

testSearch('Tulus');
