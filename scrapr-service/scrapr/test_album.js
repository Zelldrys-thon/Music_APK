const axios = require('axios');
const cheerio = require('cheerio');

async function testAlbum() {
  try {
    const res = await axios.get('https://open.spotify.com/embed/album/50jpHn49w9qL1s0GgG2q8G'); // Monokrom by Tulus
    const $ = cheerio.load(res.data);
    $('script').each((i, el) => {
      const text = $(el).html() || '';
      if (text.includes('"entity":{')) {
        const json = JSON.parse(text);
        const entity = json.props?.pageProps?.state?.data?.entity;
        console.log('Album entity name:', entity?.name);
        console.log('Album trackList length:', entity?.trackList?.length);
        if (entity?.trackList?.length) {
          console.log('First track in album:', entity.trackList[0]);
        }
      }
    });
  } catch (e) {
    console.error('Album Error:', e.message);
  }
}

testAlbum();
