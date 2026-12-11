import { API_BASE } from '../config';

export interface ChannelPinItem {
  id: string;
  messageId: string;
  roomId: string;
  spaceId: string;
  channelId: string;
  threadId?: string;
  pinnedBy: string;
  pinnedByName: string;
  preview: string;
  senderId: string;
  senderName: string;
  messageCreatedAt?: string;
  pinnedAt: string;
}

export interface SavedMessageItem {
  id: string;
  messageId: string;
  roomId: string;
  kind: 'pin' | 'star';
  preview: string;
  senderId: string;
  senderName: string;
  roomLabel: string;
  spaceId?: string;
  channelId?: string;
  threadId?: string;
  messageCreatedAt?: string;
  createdAt: string;
}

export interface SaveMessageTarget {
  messageId: string;
  preview: string;
  roomLabel?: string;
  spaceId?: string;
  channelId?: string;
  threadId?: string;
}

const ENCRYPTED_MESSAGE_LABEL = 'Encrypted message';

const authHeaders = () => ({
  'Content-Type': 'application/json',
  Authorization: `Bearer ${localStorage.getItem('token') || ''}`
});

const readJson = async (response: Response) => {
  const data = await response.json().catch(() => ({}));
  if (!response.ok || data.ok === false) throw new Error(data.message || 'Request failed.');
  return data;
};

export async function getChannelPins(roomId: string): Promise<ChannelPinItem[]> {
  const response = await fetch(`${API_BASE}/api/pins/channel?roomId=${encodeURIComponent(roomId)}`, {
    headers: authHeaders()
  });
  const data = await readJson(response);
  return data.pins || [];
}

export async function pinToChannel(target: SaveMessageTarget): Promise<ChannelPinItem> {
  const response = await fetch(`${API_BASE}/api/pins/channel`, {
    method: 'POST',
    headers: authHeaders(),
    body: JSON.stringify({ ...target, preview: ENCRYPTED_MESSAGE_LABEL })
  });
  const data = await readJson(response);
  return data.pin;
}

export async function unpinFromChannel(messageId: string): Promise<void> {
  const response = await fetch(`${API_BASE}/api/pins/channel/${encodeURIComponent(messageId)}`, {
    method: 'DELETE',
    headers: authHeaders()
  });
  await readJson(response);
}

export async function getSavedMessages(kind?: 'pin' | 'star', roomId?: string): Promise<SavedMessageItem[]> {
  const params = new URLSearchParams();
  if (kind) params.set('kind', kind);
  if (roomId) params.set('roomId', roomId);
  const response = await fetch(`${API_BASE}/api/pins/private${params.toString() ? `?${params}` : ''}`, {
    headers: authHeaders()
  });
  const data = await readJson(response);
  return data.items || [];
}

export async function saveMessage(kind: 'pin' | 'star', target: SaveMessageTarget): Promise<SavedMessageItem> {
  const response = await fetch(`${API_BASE}/api/pins/private`, {
    method: 'POST',
    headers: authHeaders(),
    body: JSON.stringify({ ...target, kind, preview: ENCRYPTED_MESSAGE_LABEL })
  });
  const data = await readJson(response);
  return data.item;
}

export async function removeSavedMessage(messageId: string, kind: 'pin' | 'star'): Promise<void> {
  const response = await fetch(`${API_BASE}/api/pins/private/${encodeURIComponent(messageId)}?kind=${kind}`, {
    method: 'DELETE',
    headers: authHeaders()
  });
  await readJson(response);
}
