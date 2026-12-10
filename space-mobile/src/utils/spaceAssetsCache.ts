export interface CachedSpaceEmoji {
  id: string;
  name: string;
  url: string;
  animated?: boolean;
  spaceId: string;
  spaceName: string;
}

export interface CachedSpaceSticker {
  id: string;
  name: string;
  url: string;
  animated?: boolean;
  associatedEmoji?: string;
  spaceId: string;
  spaceName: string;
}

interface SpaceAssetsSnapshot {
  emojis: CachedSpaceEmoji[];
  stickers: CachedSpaceSticker[];
  fetchedAt: number;
}

let cachedAssets: SpaceAssetsSnapshot | null = null;
const ASSETS_TTL_MS = 60 * 1000;

export function setCachedSpaceAssets(emojis: CachedSpaceEmoji[], stickers: CachedSpaceSticker[]) {
  cachedAssets = {
    emojis: emojis || [],
    stickers: stickers || [],
    fetchedAt: Date.now()
  };
}

export function getCachedSpaceAssets(ignoreTtl = false): SpaceAssetsSnapshot | null {
  if (!cachedAssets) return null;
  if (!ignoreTtl && Date.now() - cachedAssets.fetchedAt > ASSETS_TTL_MS) return null;
  return cachedAssets;
}

export function clearCachedSpaceAssets() {
  cachedAssets = null;
}
