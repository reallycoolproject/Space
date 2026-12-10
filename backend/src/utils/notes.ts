export type NoteDuration = '1hour' | '4hours' | '1day' | 'manual' | 'custom';

export interface NoteCustomEmoji {
  name: string;
  url: string;
  animated?: boolean;
  spaceId?: string;
  spaceName?: string;
}

export interface NoteReaction {
  userId: string;
  username: string;
  displayName?: string;
  avatar?: string;
  emoji?: string;
  customEmoji?: {
    name: string;
    url: string;
    animated?: boolean;
  };
  createdAt?: Date | string;
}

export interface NoteRecord {
  text?: string;
  emoji?: string;
  customEmoji?: NoteCustomEmoji;
  gif?: string;
  // Legacy field kept for notes created before the emoji/GIF note editor.
  song?: unknown;
  duration?: NoteDuration;
  customDurationMinutes?: number;
  createdAt?: Date | string;
  expiresAt?: Date | string;
  reactions?: NoteReaction[];
  myReaction?: NoteReaction | null;
}

export const NOTE_DURATION_MS: Record<Exclude<NoteDuration, 'manual' | 'custom'>, number> = {
  '1hour': 60 * 60 * 1000,
  '4hours': 4 * 60 * 60 * 1000,
  '1day': 24 * 60 * 60 * 1000
};

export const MAX_NOTE_CUSTOM_MINUTES = 366 * 24 * 60;

export const isNoteDuration = (value: unknown): value is NoteDuration =>
  typeof value === 'string' && ['1hour', '4hours', '1day', 'manual', 'custom'].includes(value);

export const buildNoteExpiry = (
  duration: NoteDuration,
  customDurationMinutes?: number
): { expiresAt?: Date; error?: string } => {
  if (duration === 'manual') return {};
  if (duration === 'custom') {
    const minutes = Number(customDurationMinutes);
    if (!Number.isFinite(minutes) || minutes < 1 || minutes > MAX_NOTE_CUSTOM_MINUTES) {
      return { error: 'Custom note duration must be between 1 minute and 366 days.' };
    }
    return { expiresAt: new Date(Date.now() + Math.round(minutes) * 60 * 1000) };
  }
  const durationMs = NOTE_DURATION_MS[duration];
  if (!durationMs) return { error: 'Choose a valid note duration.' };
  return { expiresAt: new Date(Date.now() + durationMs) };
};

export const isNoteExpired = (note?: NoteRecord | null): boolean => {
  if (!note?.expiresAt) return false;
  const expiry = new Date(note.expiresAt).getTime();
  return Number.isFinite(expiry) && expiry <= Date.now();
};

export const noteToPlainObject = <T extends NoteRecord>(note: T): T => {
  const value = note as T & { toObject?: () => T };
  return typeof value.toObject === 'function' ? value.toObject() : value;
};

/**
 * A note is private to its owner unless the owner currently has an active
 * socket connection (online, idle, or DND). Offline notes are never exposed.
 */
export const getVisibleNote = <T extends NoteRecord>(
  note: T | null | undefined,
  viewerUserId: string,
  ownerUserId: string,
  ownerOnline: boolean
): any | null => {
  if (!note || isNoteExpired(note)) return null;
  if (viewerUserId !== ownerUserId && !ownerOnline) return null;
  const plain = noteToPlainObject(note) as any;
  if (viewerUserId === ownerUserId) {
    // Owner sees all reactions
    return plain;
  } else {
    // Other users only see their own reaction
    const myReaction = plain.reactions?.find((r: any) => r.userId === viewerUserId);
    return {
      ...plain,
      reactions: myReaction ? [myReaction] : [],
      myReaction: myReaction || null
    };
  }
};

export const isUserOnline = (io: any, userId: string, userStatus?: string): boolean => {
  if (userStatus === 'offline') return false;
  if (!io || !userId) return false;
  const room = io.sockets?.adapter?.rooms?.get(userId);
  return Boolean(room && room.size > 0);
};
