import express from 'express';
import mongoose from 'mongoose';
import requireAuth from '../middleware/auth';
import { Message } from '../models/Message';
import { GroupChat } from '../models/GroupChat';
import { ChannelPin } from '../models/ChannelPin';
import { SavedMessage, SavedMessageKind } from '../models/SavedMessage';
import { canAccessSpaceRoom, parseSpaceRoomId } from '../utils/spacePermissions';

const router = express.Router();

const encryptedMessageLabel = 'Encrypted message';
let previewScrubPromise: Promise<void> | null = null;

const scrubLegacyPreviews = async () => {
  if (!previewScrubPromise) {
    previewScrubPromise = Promise.all([
      ChannelPin.updateMany({ preview: { $ne: encryptedMessageLabel } }, { $set: { preview: encryptedMessageLabel } }),
      SavedMessage.updateMany({ preview: { $ne: encryptedMessageLabel } }, { $set: { preview: encryptedMessageLabel } })
    ]).then(() => undefined).catch(error => {
      previewScrubPromise = null;
      throw error;
    });
  }
  await previewScrubPromise;
};

const canAccessRoom = async (userId: string, roomId: string) => {
  if (parseSpaceRoomId(roomId)) return canAccessSpaceRoom(userId, roomId, 'VIEW_CHANNEL');
  if (mongoose.isValidObjectId(roomId)) {
    const group = await GroupChat.findById(roomId).select('members.userId');
    return Boolean(group?.members.some(member => member.userId === userId));
  }
  const participants = roomId.split('_');
  return participants.length === 2 && participants.includes(userId);
};

const getRoomLabel = async (roomId: string, fallback: string) => {
  const parsed = parseSpaceRoomId(roomId);
  if (parsed) return fallback || 'Space channel';
  if (mongoose.isValidObjectId(roomId)) {
    const group = await GroupChat.findById(roomId).select('name');
    if (group?.name) return group.name;
  }
  return fallback || 'Direct message';
};

const serializePin = (pin: any) => ({
  id: String(pin._id),
  messageId: pin.messageId,
  roomId: pin.roomId,
  spaceId: pin.spaceId,
  channelId: pin.channelId,
  threadId: pin.threadId,
  pinnedBy: pin.pinnedBy,
  pinnedByName: pin.pinnedByName,
  preview: encryptedMessageLabel,
  senderId: pin.senderId,
  senderName: pin.senderName,
  messageCreatedAt: pin.messageCreatedAt,
  pinnedAt: pin.createdAt
});

const serializeSaved = (saved: any) => ({
  id: String(saved._id),
  messageId: saved.messageId,
  roomId: saved.roomId,
  kind: saved.kind,
  preview: encryptedMessageLabel,
  senderId: saved.senderId,
  senderName: saved.senderName,
  roomLabel: saved.roomLabel,
  spaceId: saved.spaceId,
  channelId: saved.channelId,
  threadId: saved.threadId,
  messageCreatedAt: saved.messageCreatedAt,
  createdAt: saved.createdAt
});

// Channel-wide pins — visible to every member, managed by MANAGE_MESSAGES.
router.get('/channel', requireAuth, async (req: any, res: any) => {
  try {
    await scrubLegacyPreviews();
    const roomId = String(req.query.roomId || '');
    if (!roomId) return res.status(400).json({ ok: false, message: 'A room is required.' });
    if (!(await canAccessRoom(req.user.userId, roomId))) {
      return res.status(403).json({ ok: false, message: 'You do not have access to this channel.' });
    }
    const pins = await ChannelPin.find({ roomId }).sort({ createdAt: -1 }).limit(200);
    return res.json({ ok: true, pins: pins.map(serializePin) });
  } catch (error) {
    console.error('Failed to load channel pins', error);
    return res.status(500).json({ ok: false, message: 'Could not load pinned messages.' });
  }
});

router.post('/channel', requireAuth, async (req: any, res: any) => {
  try {
    const { messageId, roomLabel } = req.body || {};
    if (!mongoose.isValidObjectId(messageId)) return res.status(400).json({ ok: false, message: 'Invalid message.' });
    const message = await Message.findById(messageId);
    if (!message) return res.status(404).json({ ok: false, message: 'Message not found.' });
    const parsed = parseSpaceRoomId(message.roomId);
    if (!parsed) return res.status(400).json({ ok: false, message: 'Only Space channels support shared pins.' });
    if (!(await canAccessSpaceRoom(req.user.userId, message.roomId, 'MANAGE_MESSAGES'))) {
      return res.status(403).json({ ok: false, message: 'You need Manage Messages to pin in this channel.' });
    }
    const pin = await ChannelPin.findOneAndUpdate(
      { roomId: message.roomId, messageId: String(message._id) },
      {
        $set: {
          roomId: message.roomId,
          spaceId: parsed.spaceId,
          channelId: parsed.channelId,
          threadId: parsed.threadId,
          messageId: String(message._id),
          pinnedBy: req.user.userId,
          pinnedByName: req.user.username || 'Member',
          preview: encryptedMessageLabel,
          senderId: message.senderId,
          senderName: message.senderName,
          messageCreatedAt: message.createdAt
        }
      },
      { upsert: true, new: true, setDefaultsOnInsert: true }
    );

    const io = req.app.get('io');
    if (io) {
      io.to(message.roomId).emit('space:pins-updated', {
        roomId: message.roomId,
        spaceId: parsed.spaceId,
        channelId: parsed.channelId,
        threadId: parsed.threadId,
        messageId: String(message._id),
        action: 'pinned',
        roomLabel: roomLabel || ''
      });
    }
    return res.status(201).json({ ok: true, pin: serializePin(pin) });
  } catch (error) {
    console.error('Failed to pin message', error);
    return res.status(500).json({ ok: false, message: 'Could not pin this message.' });
  }
});

router.delete('/channel/:messageId', requireAuth, async (req: any, res: any) => {
  try {
    const pin = await ChannelPin.findOne({ messageId: req.params.messageId });
    if (!pin) return res.status(404).json({ ok: false, message: 'Pin not found.' });
    if (!(await canAccessSpaceRoom(req.user.userId, pin.roomId, 'MANAGE_MESSAGES'))) {
      return res.status(403).json({ ok: false, message: 'You need Manage Messages to unpin in this channel.' });
    }
    await pin.deleteOne();
    const io = req.app.get('io');
    if (io) {
      io.to(pin.roomId).emit('space:pins-updated', {
        roomId: pin.roomId,
        spaceId: pin.spaceId,
        channelId: pin.channelId,
        threadId: pin.threadId,
        messageId: pin.messageId,
        action: 'unpinned'
      });
    }
    return res.json({ ok: true });
  } catch (error) {
    console.error('Failed to unpin message', error);
    return res.status(500).json({ ok: false, message: 'Could not unpin this message.' });
  }
});

// Private pins and stars — always available to the current user.
router.get('/private', requireAuth, async (req: any, res: any) => {
  try {
    await scrubLegacyPreviews();
    const kind = req.query.kind ? String(req.query.kind) : '';
    const roomId = req.query.roomId ? String(req.query.roomId) : '';
    if (kind && kind !== 'pin' && kind !== 'star') return res.status(400).json({ ok: false, message: 'Unknown saved type.' });
    if (roomId && !(await canAccessRoom(req.user.userId, roomId))) {
      return res.status(403).json({ ok: false, message: 'You do not have access to this conversation.' });
    }
    const query: Record<string, unknown> = { userId: req.user.userId };
    if (kind) query.kind = kind;
    if (roomId) query.roomId = roomId;
    const items = await SavedMessage.find(query).sort({ createdAt: -1 }).limit(500);
    return res.json({ ok: true, items: items.map(serializeSaved) });
  } catch (error) {
    console.error('Failed to load saved messages', error);
    return res.status(500).json({ ok: false, message: 'Could not load saved messages.' });
  }
});

router.post('/private', requireAuth, async (req: any, res: any) => {
  try {
    const { messageId, kind, roomLabel, spaceId, channelId, threadId } = req.body || {};
    if (!mongoose.isValidObjectId(messageId)) return res.status(400).json({ ok: false, message: 'Invalid message.' });
    if (kind !== 'pin' && kind !== 'star') return res.status(400).json({ ok: false, message: 'Choose pin or star.' });
    const message = await Message.findById(messageId);
    if (!message) return res.status(404).json({ ok: false, message: 'Message not found.' });
    if (!(await canAccessRoom(req.user.userId, message.roomId))) {
      return res.status(403).json({ ok: false, message: 'You do not have access to this message.' });
    }
    const parsed = parseSpaceRoomId(message.roomId);
    const label = await getRoomLabel(message.roomId, String(roomLabel || ''));
    const item = await SavedMessage.findOneAndUpdate(
      { userId: req.user.userId, messageId: String(message._id), kind: kind as SavedMessageKind },
      {
        $set: {
          userId: req.user.userId,
          messageId: String(message._id),
          roomId: message.roomId,
          kind,
          preview: encryptedMessageLabel,
          senderId: message.senderId,
          senderName: message.senderName,
          roomLabel: label.slice(0, 160),
          spaceId: parsed?.spaceId || spaceId || undefined,
          channelId: parsed?.channelId || channelId || undefined,
          threadId: parsed?.threadId || threadId || undefined,
          messageCreatedAt: message.createdAt
        }
      },
      { upsert: true, new: true, setDefaultsOnInsert: true }
    );
    const io = req.app.get('io');
    if (io) io.to(req.user.userId).emit('saved:messages-updated', { kind });
    return res.status(201).json({ ok: true, item: serializeSaved(item) });
  } catch (error) {
    console.error('Failed to save message', error);
    return res.status(500).json({ ok: false, message: 'Could not save this message.' });
  }
});

router.delete('/private/:messageId', requireAuth, async (req: any, res: any) => {
  try {
    const kind = String(req.query.kind || '');
    if (kind !== 'pin' && kind !== 'star') return res.status(400).json({ ok: false, message: 'Choose pin or star.' });
    const result = await SavedMessage.deleteOne({
      userId: req.user.userId,
      messageId: req.params.messageId,
      kind
    });
    if (!result.deletedCount) return res.status(404).json({ ok: false, message: 'Saved message not found.' });
    const io = req.app.get('io');
    if (io) io.to(req.user.userId).emit('saved:messages-updated', { kind });
    return res.json({ ok: true });
  } catch (error) {
    console.error('Failed to remove saved message', error);
    return res.status(500).json({ ok: false, message: 'Could not remove this saved message.' });
  }
});

export default router;
