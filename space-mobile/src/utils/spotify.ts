export interface SpotifyTrack {
  id: string;
  name: string;
  artists: { name: string }[];
  album: {
    name: string;
    images: { url: string; height: number; width: number }[];
  };
  duration_ms: number;
  preview_url: string | null;
  external_urls: { spotify: string };
}

/**
 * Zero-paywall music search powered by the public Apple Music / iTunes Search API.
 * No client secrets or paid developer tiers required.
 */
export async function searchTracks(query: string, limit: number = 10): Promise<SpotifyTrack[]> {
  if (!query.trim()) return [];
  try {
    const res = await fetch(`https://itunes.apple.com/search?term=${encodeURIComponent(query)}&entity=song&limit=${limit}`);
    const data = await res.json();
    return (data.results || []).map((item: any) => ({
      id: String(item.trackId),
      name: item.trackName,
      artists: [{ name: item.artistName }],
      album: {
        name: item.collectionName || item.trackName,
        images: [
          { url: item.artworkUrl100?.replace('100x100bb', '600x600bb') || item.artworkUrl100, height: 600, width: 600 }
        ]
      },
      duration_ms: item.trackTimeMillis || 180000,
      preview_url: item.previewUrl || null,
      external_urls: { spotify: item.trackViewUrl || '' }
    }));
  } catch (err) {
    console.error('Music search failed:', err);
    return [];
  }
}

export async function getTrackById(trackId: string): Promise<SpotifyTrack | null> {
  if (!/^\d+$/.test(trackId)) return null;
  try {
    const res = await fetch(`https://itunes.apple.com/lookup?id=${trackId}`);
    const data = await res.json();
    const item = data.results?.[0];
    if (item) {
      return {
        id: String(item.trackId),
        name: item.trackName,
        artists: [{ name: item.artistName }],
        album: {
          name: item.collectionName || item.trackName,
          images: [
            { url: item.artworkUrl100?.replace('100x100bb', '600x600bb') || item.artworkUrl100, height: 600, width: 600 }
          ]
        },
        duration_ms: item.trackTimeMillis || 180000,
        preview_url: item.previewUrl || null,
        external_urls: { spotify: item.trackViewUrl || '' }
      };
    }
  } catch {}
  return null;
}
