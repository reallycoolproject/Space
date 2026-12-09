const isNativeAppShell = () => {
  if (typeof window === 'undefined') return false;
  return Boolean(
    (window as any).__TAURI_INTERNALS__ ||
    (window as any).__TAURI__ ||
    window.location.hostname === 'tauri.localhost' ||
    window.location.protocol === 'tauri:' ||
    window.location.protocol === 'capacitor:'
  );
};

export const getApiBaseUrl = () => {
  if (typeof window !== 'undefined') {
    const savedApi = window.localStorage.getItem('space_api_url');
    if (savedApi) {
      if (isNativeAppShell() || !['localhost', '127.0.0.1'].includes(window.location.hostname)) {
        return savedApi.replace(/\/$/, '');
      }
    }
    if (import.meta.env.VITE_API_URL) {
      return String(import.meta.env.VITE_API_URL).replace(/\/$/, '');
    }
    if (isNativeAppShell()) {
      // Over USB debugging (`adb reverse tcp:3000 tcp:3000`) 127.0.0.1:3000 connects directly to dev PC
      return 'http://127.0.0.1:3000';
    }
  }

  // Local web development uses Vite relative proxy to backend :3000
  return '';
};

export const setApiBaseUrl = (url: string) => {
  if (typeof window === 'undefined') return;
  const trimmed = url.trim().replace(/\/$/, '');
  if (!trimmed) {
    window.localStorage.removeItem('space_api_url');
  } else {
    window.localStorage.setItem('space_api_url', trimmed);
  }
  window.location.reload();
};

export const isTauriMobileOrDesktop = isNativeAppShell;
export const API_BASE = getApiBaseUrl();
export const SOCKET_URL = getApiBaseUrl();
