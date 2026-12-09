const axios = require('axios');
const cheerio = require('cheerio');

async function searchSpotify(query) {
  try {
    const q = `${query} site:open.spotify.com/track`;
    const res = await axios.get('https://html.duckduckgo.com/html/', {
      params: { q },
      headers: {
        'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36'
      },
      timeout: 8000
    });
    const $ = cheerio.load(res.data);
    const urls = [];
    $('a.result__url, a.result__snippet').each((i, el) => {
      const href = $(el).attr('href') || $(el).text() || '';
      const match = href.match(/https?:\/\/open\.spotify\.com\/track\/[a-zA-Z0-9]+/);
      if (match && !urls.includes(match[0])) {
        urls.push(match[0]);
      }
    });
    return urls;
  } catch (e) {
    console.error('DDG search error:', e.message);
    return [];
  }
}

async function run() {
  const r1 = await searchSpotify('Tulus Teh Hijau');
  console.log('Tulus Teh Hijau search:', r1);
  const r2 = await searchSpotify('Sheila on 7 Dan');
  console.log('Sheila on 7 Dan search:', r2);
}

run();
