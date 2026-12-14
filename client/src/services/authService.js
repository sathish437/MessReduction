// Auth Service - Centralized authentication logic
// Separates auth concerns from UI components

import apiClient from '../api/apiClient';
import { getCookie, setCookie, deleteCookie } from '../utils/cookieUtils';
import { registerPush, unregisterPush } from '../utils/pushNotificationHelper';
import { requestFcmToken, unregisterFcmToken } from '../firebase/messaging';

// Helper to parse JWT and check if it's expired
export const parseJwt = (token) => {
  if (!token) return null;
  try {
    const base64Url = token.split('.')[1];
    const base64 = base64Url.replace(/-/g, '+').replace(/_/g, '/');
    const jsonPayload = decodeURIComponent(window.atob(base64).split('').map(function(c) {
        return '%' + ('00' + c.charCodeAt(0).toString(16)).slice(-2);
    }).join(''));
    return JSON.parse(jsonPayload);
  } catch (e) {
    return null;
  }
};

export const isTokenExpired = (token) => {
  if (!token) return true;
  const payload = parseJwt(token);
  if (!payload) return true;
  if (payload.exp) {
    return payload.exp < Math.floor(Date.now() / 1000);
  }
  return false;
};

// Staff auth functions
export const getStaffAuth = () => {
  const token = localStorage.getItem('auth_token') || getCookie('staffToken');
  const role = localStorage.getItem('staff_role') || getCookie('staffRole');
  let username = getCookie('staffUsername');
  if (!username) {
    try {
      const staffData = JSON.parse(localStorage.getItem('staff_data') || '{}');
      username = staffData.username;
    } catch (e) {}
  }
  return { token, username, role };
};

/**
 * username = the Mess Reduction position the session works in. It is a stored key only:
 * never read meaning from it. Its scope is in person.gender / person.year.
 * person = { staffId, name, positionLabel, positions, gender, year } of the signed-in staff member.
 */
/** The person and position details a staff login or SSO response carries. */
export const staffPersonFrom = (data) => ({
  staffId: data.staffId,
  name: data.name,
  positionLabel: data.positionLabel,
  positions: data.positions,
  gender: data.gender ?? null,
  year: data.year ?? null,
});

/** Scope of the current position ({ gender, year }), as the server stored it. */
export const getStaffScope = () => {
  try {
    const d = JSON.parse(localStorage.getItem('staff_data') || '{}') || {};
    return { gender: d.gender ?? null, year: d.year ?? null, positionLabel: d.positionLabel ?? null };
  } catch {
    return { gender: null, year: null, positionLabel: null };
  }
};

export const setStaffAuth = (token, username, role, person = {}) => {
  // Set cookies for legacy/backend API compatibility
  setCookie('staffToken', token, 7);
  setCookie('staffUsername', username, 7);
  setCookie('staffRole', role, 7);

  // Set localStorage as required
  localStorage.setItem('auth_token', token);
  localStorage.setItem('user_type', 'STAFF');
  localStorage.setItem('staff_role', role);
  localStorage.setItem('staff_data', JSON.stringify({ username, role, ...person }));

  // Register push notifications (VAPID + FCM)
  registerPush().catch(() => {});
  requestFcmToken().catch(() => {});
};

export const clearStaffAuth = () => {
  deleteCookie('staffToken');
  deleteCookie('staffUsername');
  deleteCookie('staffRole');

  localStorage.removeItem('auth_token');
  localStorage.removeItem('user_type');
  localStorage.removeItem('staff_role');
  localStorage.removeItem('staff_data');
};

export const validateStaff = async () => {
  const { token, username, role } = getStaffAuth();

  if (!token || isTokenExpired(token)) {
    clearStaffAuth();
    return { valid: false, reason: 'no_token_or_expired' };
  }

  try {
    // Call dedicated auth validation endpoint only
    const response = await apiClient.get('/api/staff/validate');
    // Keep the stored position scope in step with the server (it is never derived from names).
    try {
      const stored = JSON.parse(localStorage.getItem('staff_data') || '{}') || {};
      if (stored.username === response.data.username) {
        localStorage.setItem('staff_data', JSON.stringify({
          ...stored,
          positionLabel: response.data.positionLabel ?? stored.positionLabel,
          gender: response.data.gender ?? null,
          year: response.data.year ?? null,
        }));
      }
    } catch {
      // Stored data is unreadable: the next sign-in rewrites it.
    }
    return {
      valid: true,
      username: response.data.username,
      role: response.data.role,
      staffId: response.data.staffId,
      name: response.data.name,
    };
  } catch (error) {
    if (error.response?.status === 401) {
      clearStaffAuth();
      return { valid: false, reason: 'token_invalid' };
    }
    // Network or other error - don't clear auth, just report invalid
    return { valid: false, reason: 'validation_error' };
  }
};

// Student auth functions
export const getStudentAuth = () => {
  const token = localStorage.getItem('auth_token');
  const userType = localStorage.getItem('user_type');
  const userData = localStorage.getItem('student_data');
  if (userType === 'STUDENT' && token && !isTokenExpired(token)) {
    return {
      token,
      user: JSON.parse(userData || 'null'),
    };
  }
  return { token: null, user: null };
};

export const setStudentAuth = (token, userData) => {
  localStorage.setItem('auth_token', token);
  localStorage.setItem('user_type', 'STUDENT');
  localStorage.setItem('student_data', JSON.stringify(userData));
  // also set sessionStorage for legacy compatibility
  sessionStorage.setItem('token', token);
  sessionStorage.setItem('currentUser', JSON.stringify(userData));
  
  // Register push notifications (VAPID + FCM)
  registerPush().catch(() => {});
  requestFcmToken().catch(() => {});
};

export const exchangeStudentSsoCode = async (code) => {
  const response = await apiClient.post('/api/auth/sso-exchange', { code });
  const data = response.data;
  if (!data?.token) {
    throw new Error('Invalid SSO response from server.');
  }
  const userData = {
    name: data.name,
    studentId: data.studentId,
    registerNo: data.registerNo,
    rollNo: data.rollNo,
    token: data.token,
  };
  setStudentAuth(data.token, userData);
  return data;
};

/**
 * Exchanges a one-time staff SSO code (from GCES Hostel / GCES Office). Throws the API error;
 * a 409 with code CHOOSE_POSITION carries `positions` and may be retried with `position`.
 */
export const exchangeStaffSsoCode = async (code, position) => {
  const response = await apiClient.post('/api/auth/staff-sso-exchange', { code, ...(position ? { position } : {}) });
  const data = response.data;
  if (!data?.token) {
    throw new Error('Invalid SSO response from server.');
  }
  setStaffAuth(data.token, data.username, data.role, staffPersonFrom(data));
  return data;
};

export const clearStudentAuth = () => {
  localStorage.removeItem('auth_token');
  localStorage.removeItem('user_type');
  localStorage.removeItem('student_data');
  localStorage.removeItem('fcm_current_token');
  sessionStorage.removeItem('token');
  sessionStorage.removeItem('currentUser');
  sessionStorage.removeItem('fcm_token_registered');
  deleteCookie('token');
  deleteCookie('auth_token');
};

export const logoutStudent = () => {
  // 1. Immediately wipe all student authentication tokens & storage
  clearStudentAuth();

  // 2. Fire push / FCM unregistration in background without blocking redirection
  try {
    Promise.allSettled([
      unregisterPush(),
      unregisterFcmToken()
    ]).catch(() => {});
  } catch (e) {}

  // 3. Immediately redirect to student login
  window.location.replace('/student-login');
};

export const logout = () => {
  // Clear push subscriptions in background without blocking
  try {
    Promise.allSettled([
      unregisterPush(),
      unregisterFcmToken()
    ]).catch(() => {});
  } catch (e) {}

  // Clear localStorage
  localStorage.removeItem('auth_token');
  localStorage.removeItem('user_type');
  localStorage.removeItem('student_data');
  localStorage.removeItem('staff_data');
  localStorage.removeItem('staff_role');
  localStorage.removeItem('fcm_current_token');

  // Clear sessionStorage
  sessionStorage.clear();

  // Clear cookies
  deleteCookie('staffToken');
  deleteCookie('staffUsername');
  deleteCookie('staffRole');
  deleteCookie('token');
  deleteCookie('auth_token');

  // Redirect
  window.location.replace('/staff-login');
};

// Route resolution for staff
export const getStaffDashboardRoute = (role, username) => {
  if (role === 'Warden') {
    return '/warden';
  }

  if (role === 'DeputyWarden') {
    return '/deputy';
  }

  if (role === 'Office') {
    return '/office';
  }

  if (role === 'ADMIN') {
    return '/admin/dashboard';
  }

  return null;
};

export const getHostelVerificationEnabled = async () => {
  try {
    const envVal = import.meta.env.VITE_ENABLE_HOSTEL_VERIFICATION;
    if (envVal !== undefined && envVal !== null && envVal !== '') {
      return String(envVal).toLowerCase() === 'true';
    }
    const response = await apiClient.get('/api/auth/hostel-verification-status');
    return response.data?.enabled ?? true;
  } catch (e) {
    return true;
  }
};
