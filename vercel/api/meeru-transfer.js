// Vercel Serverless Function for Meeru QR custom-car photo transfer.
// Deploy this folder to Vercel, then set "Transfer server URL" in Meeru Settings
// to your deployment origin (e.g. https://your-project.vercel.app).
//
// GET  /api/meeru-transfer?c=123456       -> {"image":"<base64>"} when a photo is waiting
// GET  /?c=123456                          -> phone upload page
// POST /api/meeru-transfer?c=123456       -> multipart photo upload (field "photo")

const store = new Map(); // ephemeral per-instance store; for multi-instance use Vercel KV/Blob
const TTL = 15 * 60 * 1000;

module.exports = async function handler(req, res) {
  res.setHeader('Cache-Control', 'no-store');
  const code = String((req.query && req.query.c) || '').replace(/[^0-9]/g, '').slice(0, 6);

  if (req.method === 'GET') {
    if (!code) return res.status(400).send('Missing pairing code');
    const item = store.get(code);
    if (!item) return res.status(204).end();
    if (Date.now() - item.at > TTL) { store.delete(code); return res.status(204).end(); }
    res.setHeader('Content-Type', 'application/json');
    return res.status(200).send(JSON.stringify({ image: item.image, mime: item.mime }));
  }

  if (req.method === 'POST') {
    if (!code) return res.status(400).send('Missing pairing code');
    const body = req.body;
    let bytes = null;
    let mime = 'image/png';
    if (Buffer.isBuffer(body)) {
      bytes = body;
      mime = (req.headers['content-type'] || mime).split(';')[0];
    } else if (body && body.photo) {
      const raw = typeof body.photo === 'string' ? body.photo : body.photo.data || '';
      const idx = raw.indexOf(',');
      bytes = Buffer.from(idx >= 0 ? raw.slice(idx + 1) : raw, 'base64');
      mime = body.photo.mimetype || mime;
    }
    if (!bytes || bytes.length < 512 || bytes.length > 25 * 1024 * 1024) {
      return res.status(400).send('Photo missing or too large (max 25 MB)');
    }
    store.set(code, { image: bytes.toString('base64'), mime, at: Date.now() });
    return res.status(200).send('Sent! Look at your Meeru head unit screen.');
  }

  return res.status(405).send('Method not allowed');
};
