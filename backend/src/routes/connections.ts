import { Router } from 'express';
import { User } from '../models/User';
import requireAuth from '../middleware/auth';

export const router = Router();

export type ConnectionCategory = 'gaming' | 'music' | 'social' | 'developer' | 'anime';

export interface ProviderMeta {
  id: string;
  name: string;
  category: ConnectionCategory;
  description: string;
  color: string;
  supportsRichPresence: boolean;
  activityType?: 'playing' | 'listening' | 'streaming' | 'watching' | 'competing';
  urlTemplate: string;
  badgeLabel: string;
}

/**
 * All external connections (including Xbox) are currently disabled.
 */
export const PROVIDERS: Record<string, ProviderMeta> = {};

/**
 * GET /api/connections
 */
router.get('/', requireAuth, async (_req: any, res: any) => {
  return res.json({
    ok: true,
    connections: [],
    activity: null,
    providers: PROVIDERS
  });
});

/**
 * GET /api/connections/providers
 */
router.get('/providers', (_req: any, res: any) => {
  return res.json({ ok: true, providers: PROVIDERS });
});

/**
 * GET /api/connections/user/:userId
 */
router.get('/user/:userId', requireAuth, async (req: any, res: any) => {
  try {
    const { userId } = req.params;
    const target = await User.findOne({ userId }).select('username displayName avatar status');
    if (!target) return res.status(404).json({ ok: false, message: 'User not found' });

    return res.json({
      ok: true,
      userId: target.userId,
      username: target.username,
      displayName: target.displayName,
      avatar: target.avatar,
      status: target.status,
      connections: [],
      activity: null
    });
  } catch (error) {
    console.error('Failed to get user public connections', error);
    return res.status(500).json({ ok: false, message: 'Failed to get user connections' });
  }
});

/**
 * POST /api/connections/connect
 */
router.post('/connect', requireAuth, async (_req: any, res: any) => {
  return res.status(400).json({ ok: false, message: 'External connections are currently disabled.' });
});

/**
 * PATCH /api/connections/:connectionId
 */
router.patch('/:connectionId', requireAuth, async (_req: any, res: any) => {
  return res.status(400).json({ ok: false, message: 'External connections are currently disabled.' });
});

/**
 * DELETE /api/connections/:connectionId
 */
router.delete('/:connectionId', requireAuth, async (req: any, res: any) => {
  try {
    const user = await User.findById(req.user.id);
    if (user) {
      user.connections = [];
      await user.save();
    }
    return res.json({ ok: true, message: 'Connection removed' });
  } catch (error) {
    return res.status(500).json({ ok: false, message: 'Failed to remove connection' });
  }
});

/**
 * POST /api/connections/sync/:connectionId
 */
router.post('/sync/:connectionId', requireAuth, async (_req: any, res: any) => {
  return res.status(400).json({ ok: false, message: 'External connections are currently disabled.' });
});

/**
 * POST /api/connections/activity
 * Custom in-app rich presence (not a third-party integration).
 */
router.post('/activity', requireAuth, async (req: any, res: any) => {
  try {
    const { activity } = req.body;
    const user = await User.findById(req.user.id);
    if (!user) return res.status(404).json({ ok: false, message: 'User not found' });

    if (!activity) {
      user.activity = undefined;
    } else {
      user.activity = {
        type: activity.type || 'playing',
        provider: 'custom',
        name: String(activity.name || '').slice(0, 100),
        details: activity.details ? String(activity.details).slice(0, 120) : undefined,
        state: activity.state ? String(activity.state).slice(0, 120) : undefined,
        url: activity.url ? String(activity.url) : undefined,
        assets: activity.assets || undefined,
        timestamps: {
          start: activity.timestamps?.start || Date.now(),
          end: activity.timestamps?.end || undefined
        },
        syncStatus: 'active',
        updatedAt: new Date()
      };
    }

    await user.save();

    const io = req.app.get('io');
    if (io) io.emit('user:activity', { userId: user.userId, activity: user.activity || null });

    return res.json({
      ok: true,
      message: activity ? 'Activity updated' : 'Activity cleared',
      activity: user.activity || null
    });
  } catch (error) {
    console.error('Failed to update activity', error);
    return res.status(500).json({ ok: false, message: 'Failed to update activity' });
  }
});
