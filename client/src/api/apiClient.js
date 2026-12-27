import axios from 'axios';
import { getCookie } from '../utils/cookieUtils';

const READ_TIMEOUT_MS = 60000;
const SAVE_TIMEOUT_MS = 110000; // bulk approvals work on many requests at once

const sendOnNetwork = axios.getAdapter(axios.defaults.adapter);
const savesInFlight = new Map(); // same save -> its promise

const isRead = (config) => (config.method || 'get').toLowerCase() === 'get';

/** A save that is pressed twice goes out once; both callers get the same answer. */
function adapter(config) {
  if (isRead(config)) return sendOnNetwork(config);
  const key = `${config.method} ${config.url} ${JSON.stringify(config.params || null)} ${config.data || ''}`;
  if (!savesInFlight.has(key)) {
    savesInFlight.set(key, sendOnNetwork(config).finally(() => savesInFlight.delete(key)));
  }
  return savesInFlight.get(key);
}

const apiClient = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || '',
  timeout: READ_TIMEOUT_MS,
  adapter,
  headers: {
    'Content-Type': 'application/json'
  }
});

// Request interceptor to add the JWT token to headers
apiClient.interceptors.request.use((config) => {
  if (!isRead(config) && config.timeout === READ_TIMEOUT_MS) config.timeout = SAVE_TIMEOUT_MS;
  // Check for both student and staff tokens (sessionStorage, localStorage, cookies)
  const token = localStorage.getItem('auth_token') ||
    sessionStorage.getItem('token') ||
    localStorage.getItem('token') ||
    localStorage.getItem('staffToken') ||
    sessionStorage.getItem('staffToken') ||
    getCookie('staffToken') ||
    getCookie('token');

  if (token) {
    const requestPath = config.url || '';
    // Do not attach Authorization header for public registration endpoint
    if (!requestPath.includes('/api/student/reg')) {
      config.headers.Authorization = `Bearer ${token}`;
    }
  } else {
  }
  return config;
}, (error) => {
  return Promise.reject(error);
});

// Response interceptor to handle errors
// NOTE: We do NOT auto-logout on 401 here. ProtectedRoute is the ONLY
// place that should decide auth state and handle logout.
// This prevents fake redirect loops from temporary API failures.
apiClient.interceptors.response.use(
  (response) => {
    return response;
  },
  async (error) => {
    // No answer came back. Reading again is always safe; a save may already have been done,
    // so it is never sent again by itself.
    if (!error.response && error.config && !axios.isCancel(error)) {
      const read = isRead(error.config);
      if (read && navigator.onLine && !error.config.triedAgain) {
        await new Promise((resolve) => setTimeout(resolve, 800));
        return apiClient.request({ ...error.config, triedAgain: true });
      }
      error.noReply = true;
      error.message = !navigator.onLine
        ? 'You are offline. Connect to the internet and try again.'
        : read
          ? 'Cannot reach the server. Check your internet and try again.'
          : 'The connection was lost before the answer came. Check whether it was saved before you try again.';
    }

    // Log 401 but DO NOT auto-logout - let ProtectedRoute handle auth state
    if (error.response?.status === 401) {
    }

    // Handle 403 Forbidden
    if (error.response?.status === 403) {
    }

    // Handle 404 Not Found
    if (error.response?.status === 404) {
    }

    return Promise.reject(error);
  }
);

export default apiClient;
