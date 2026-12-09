const axios = require('axios');
const cheerio = require('cheerio');

async function findIndoTracks() {
  const queries = ['Tulus Spotify', 'Mahalini Spotify', 'Hindia Spotify'];
  for (const q of queries) {
    try {
      const res = await axios.get('https://html.duckduckgo.com/html/?q=' + encodeURIComponent(q), {
        headers: {
          'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36'
        }
      });
      const $ = cheerio.load(res.data);
      const links = [];
      $('a.result__url').each((i, el) => {
        const href = $(el).attr('href') || '';
        if (href.includes('spotify.com')) {
          links.push(href.trim());
        }
      });
      console.log(`Results for ${q}:`, links.slice(0, 3));
    } catch (e) {
      console.error('Error querying:', e.message);
    }
  }
}

findIndoTracks();
