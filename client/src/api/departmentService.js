import apiClient from './apiClient';

// Departments are kept centrally and managed in GCES Office. Mess Reduction lists the
// same departments (GET /api/departments/active, open to everyone); it has no list of its own.

let activeDepartmentsCache = null;
let cacheTimestamp = 0;
const CACHE_TTL_MS = 60000; // 1 minute in-memory cache

export const getActiveDepartments = async (forceRefresh = false) => {
  const now = Date.now();
  if (!forceRefresh && activeDepartmentsCache && (now - cacheTimestamp < CACHE_TTL_MS)) {
    return activeDepartmentsCache;
  }
  try {
    const response = await apiClient.get('/api/departments/active');
    activeDepartmentsCache = Array.isArray(response.data) ? response.data : [];
    cacheTimestamp = now;
    return activeDepartmentsCache;
  } catch (error) {
    console.warn('Could not load departments:', error.message);
    return activeDepartmentsCache || [];
  }
};

export const clearDepartmentsCache = () => {
  activeDepartmentsCache = null;
  cacheTimestamp = 0;
};

export const getAllDepartments = async (params = {}) => {
  const response = await apiClient.get('/api/departments', { params });
  return response.data;
};
