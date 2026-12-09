const axios = require('axios');
const cheerio = require('cheerio');

async function inspectSearch() {
  try {
    const res = await axios.get('https://open.spotify.com/search/Tulus', {
      headers: {
        'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36'
      }
    });
    const $ = cheerio.load(res.data);
    const cfg = $('script#appServerConfig').html();
    if (cfg) {
      console.log('appServerConfig:', Buffer.from(cfg, 'base64').toString('utf8'));
    }
  } catch (e) {
    console.error(e.message);
  }
}

inspectSearch();
