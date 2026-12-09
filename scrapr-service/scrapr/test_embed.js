const axios = require('axios');
const cheerio = require('cheerio');

async function test() {
  try {
    const res = await axios.get('https://open.spotify.com/embed/track/2FZIabCRMEWAYfN69Ijn1U');
    const $ = cheerio.load(res.data);
    let found = false;
    $('script').each((i, el) => {
      const text = $(el).html() || '';
      if (text.includes('"entity":{')) {
        const json = JSON.parse(text);
        const entity = json.props?.pageProps?.state?.data?.entity;
        console.log('Entity:', JSON.stringify(entity, null, 2));
        found = true;
      }
    });
  } catch (e) {
    console.error('Error:', e.message);
  }
}

test();
