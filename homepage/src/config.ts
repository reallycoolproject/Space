export const getApiBaseUrl = () => {
  if (typeof window !== 'undefined') {
    // If an explicit API URL is set in environment or override
    if (import.meta.env.VITE_API_URL) {
      return String(import.meta.env.VITE_API_URL).replace(/\/$/, '');
    }
    const savedApi = window.localStorage.getItem('space_api_url');
    if (savedApi && !['localhost', '127.0.0.1'].includes(window.location.hostname)) {
      return savedApi.replace(/\/$/, '');
    }
  }

  // Local development uses relative proxy to localhost:3000
  return '';
};

export const API_BASE = getApiBaseUrl();
export const SOCKET_URL = getApiBaseUrl();
