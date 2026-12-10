export interface BackendProbeResult {
  ok: boolean;
  url: string;
  status: number;
  latencyMs: number;
  tlsOnly: boolean;
  message: string;
  error?: string | null;
}

const DEFAULT_WIFI_SERVER = 'http://192.168.1.8:3000';

const getTauriInvoke = (): ((cmd: string, args?: Record<string, unknown>) => Promise<any>) | null => {
  if (typeof window === 'undefined') return null;
  const internals = (window as any).__TAURI_INTERNALS__;
  if (internals && typeof internals.invoke === 'function') {
    return internals.invoke.bind(internals);
  }
  const tauri = (window as any).__TAURI__?.core;
  if (tauri && typeof tauri.invoke === 'function') {
    return tauri.invoke.bind(tauri);
  }
  return null;
};

export const isNativeAppShell = (): boolean => {
  if (typeof window === 'undefined') return false;
  return Boolean(
    (window as any).__TAURI_INTERNALS__ ||
      (window as any).__TAURI__ ||
      window.location.hostname === 'tauri.localhost' ||
      window.location.protocol === 'tauri:' ||
      window.location.protocol === 'capacitor:'
  );
};

export const getApiBaseUrl = (): string => {
  if (typeof window !== 'undefined') {
    const savedApi = window.localStorage.getItem('space_api_url');
    if (savedApi) {
      return savedApi.trim().replace(/\/$/, '');
    }
    if (import.meta.env.VITE_API_URL) {
      return String(import.meta.env.VITE_API_URL).trim().replace(/\/$/, '');
    }
    if (isNativeAppShell()) {
      return DEFAULT_WIFI_SERVER;
    }
  }
  return '';
};

export const setApiBaseUrl = (url: string, shouldReload = true): void => {
  if (typeof window === 'undefined') return;
  const trimmed = url.trim().replace(/\/$/, '');
  if (!trimmed) {
    window.localStorage.removeItem('space_api_url');
  } else {
    window.localStorage.setItem('space_api_url', trimmed);
  }
  if (shouldReload) {
    window.location.reload();
  }
};

export const probeSpaceServer = async (url: string): Promise<BackendProbeResult> => {
  const cleanUrl = url.trim().replace(/\/$/, '');
  const invoke = getTauriInvoke();
  if (invoke) {
    try {
      const res = (await invoke('probe_backend_health', { baseUrl: cleanUrl })) as BackendProbeResult;
      if (res.ok && !res.tlsOnly) {
        return res;
      }
      if (!res.tlsOnly && res.error && !cleanUrl.startsWith('https://')) {
        return res;
      }
    } catch {
      // Fall through to fetch probe below
    }
  }

  const started = performance.now();
  try {
    const controller = new AbortController();
    const timer = window.setTimeout(() => controller.abort(), 3000);
    const response = await fetch(`${cleanUrl}/api/health`, {
      method: 'GET',
      signal: controller.signal,
    });
    window.clearTimeout(timer);
    const latencyMs = Math.round(performance.now() - started);
    if (!response.ok) {
      return {
        ok: false,
        url: cleanUrl,
        status: response.status,
        latencyMs,
        tlsOnly: cleanUrl.startsWith('https://'),
        message: '',
        error: `HTTP ${response.status}`,
      };
    }
    const data = await response.json().catch(() => ({}));
    return {
      ok: Boolean(data?.ok ?? true),
      url: cleanUrl,
      status: response.status,
      latencyMs,
      tlsOnly: cleanUrl.startsWith('https://'),
      message: data?.message || 'Space backend is live.',
      error: null,
    };
  } catch (err) {
    const latencyMs = Math.round(performance.now() - started);
    return {
      ok: false,
      url: cleanUrl,
      status: 0,
      latencyMs,
      tlsOnly: cleanUrl.startsWith('https://'),
      message: '',
      error: err instanceof Error ? err.message : 'Network error',
    };
  }
};

export const discoverSpaceServersOnWifi = async (extraCandidates?: string[]): Promise<BackendProbeResult[]> => {
  const candidates = Array.from(
    new Set(
      [
        ...(extraCandidates || []),
        getApiBaseUrl(),
        DEFAULT_WIFI_SERVER,
        'http://192.168.1.7:3000',
        'http://127.0.0.1:3000',
        'http://10.0.2.2:3000',
      ].filter(Boolean)
    )
  );

  const invoke = getTauriInvoke();
  if (invoke) {
    try {
      const results = (await invoke('discover_lan_space_servers', { candidates })) as BackendProbeResult[];
      if (Array.isArray(results) && results.length > 0) {
        return results;
      }
    } catch {
      // Fallback to sequential web probes
    }
  }

  const found: BackendProbeResult[] = [];
  for (const url of candidates) {
    const res = await probeSpaceServer(url);
    if (res.ok) {
      found.push(res);
    }
  }
  return found;
};

export const isTauriMobileOrDesktop = isNativeAppShell;
export const API_BASE = getApiBaseUrl();
export const SOCKET_URL = getApiBaseUrl();
