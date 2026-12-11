import express from 'express';
import rateLimit from 'express-rate-limit';
import requireAuth from '../middleware/auth';

const router = express.Router();
const gifSearchLimiter = rateLimit({
  windowMs: 60_000,
  limit: 30,
  standardHeaders: true,
  legacyHeaders: false,
});

router.get('/', requireAuth, gifSearchLimiter, async (req: any, res: any) => {
  const apiKey = process.env.KLIPY_API_KEY?.trim();
  if (!apiKey) {
    return res.status(503).json({ ok: false, message: 'GIF search is not configured on this server.' });
  }
  const query = typeof req.query.q === 'string' ? req.query.q.trim().slice(0, 100) : '';
  const endpoint = query ? `search?q=${encodeURIComponent(query)}` : 'trending';

  try {
    const response = await fetch(`https://api.klipy.com/api/v1/${encodeURIComponent(apiKey)}/gifs/${endpoint}?limit=30`, {
      signal: AbortSignal.timeout(10_000),
    });
    if (!response.ok) {
      console.error(`Klipy GIF search failed with HTTP ${response.status}.`);
      return res.status(502).json({ ok: false, message: 'GIF search provider is unavailable.' });
    }

    const root = await response.json() as any;
    const data = root?.data;
    const items = Array.isArray(data?.data) ? data.data : Array.isArray(data?.gifs) ? data.gifs : [];
    const gifs = items.flatMap((item: any) => {
      const file = item?.file;
      const hd = file?.hd?.gif?.url;
      const medium = file?.md?.gif?.url;
      const small = file?.sm?.gif?.url;
      const url = hd || medium || small || item?.url;
      const preview = small || url;
      if (typeof url !== 'string' || !/^https:\/\//i.test(url)) return [];
      return [{
        title: typeof item?.title === 'string' ? item.title.slice(0, 120) : 'GIF',
        url,
        preview: typeof preview === 'string' && /^https:\/\//i.test(preview) ? preview : url,
      }];
    });
    return res.json({ ok: true, gifs });
  } catch (error) {
    console.error('Klipy GIF search request failed:', error);
    return res.status(502).json({ ok: false, message: 'GIF search provider is unavailable.' });
  }
});

export default router;
