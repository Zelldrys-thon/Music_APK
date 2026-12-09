const axios = require('axios');
const cheerio = require('cheerio');

async function test(id) {
  try {
    const res = await axios.get(`https://open.spotify.com/embed/track/${id}`);
    const $ = cheerio.load(res.data);
    let found = false;
    $('script').each((i, el) => {
      const text = $(el).html() || '';
      if (text.includes('"entity":{')) {
        const json = JSON.parse(text);
        const entity = json.props?.pageProps?.state?.data?.entity;
        console.log('ID:', id);
        console.log('Name:', entity?.name);
        console.log('Artists:', entity?.artists?.map(a => a.name).join(', '));
        console.log('Audio Preview URL:', entity?.audioPreview?.url);
        console.log('Duration (ms):', entity?.duration);
        found = true;
      }
    });
    if (!found) console.log('Entity not found in embed');
  } catch (e) {
    console.error('Embed error:', e.message);
  }
}

test('4R9G7azXaZe93KTX65P9fU'); // Tulus - Teh Hijau
test('1sVQuuvFDKu6vklPVeiUXT'); // Raim Laode - Dunia Yang Nanti
test('4xoY4lZNoTjEuHsSmhgF1G'); // eńau, Ari Lesmana - Sesi Potret
