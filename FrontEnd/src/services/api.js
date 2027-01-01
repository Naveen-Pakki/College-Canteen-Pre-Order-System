/**
 * Centralized API Client & Service Layer
 * Connects React Frontend to the Pragati University Canteen Spring Boot Backend (Modules 1-8).
 */

export const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080/api').replace(/\/+$/, '');
export const BACKEND_ORIGIN = API_BASE_URL.replace(/\/api$/i, '');

const TOKEN_STORAGE_KEY = 'pu_canteen_jwt_token';
const REMEMBER_STORAGE_KEY = 'pu_canteen_remember_me';

let memoryToken = null;

/**
 * Retrieves the active JWT token from memory, localStorage, or sessionStorage.
 */
export function getAuthToken() {
  if (memoryToken) return memoryToken;
  try {
    const localTok = localStorage.getItem(TOKEN_STORAGE_KEY);
    if (localTok) {
      memoryToken = localTok;
      return localTok;
    }
    const sessionTok = sessionStorage.getItem(TOKEN_STORAGE_KEY);
    if (sessionTok) {
      memoryToken = sessionTok;
      return sessionTok;
    }
  } catch (e) {
    // Ignore storage restriction errors
  }
  return null;
}

/**
 * Stores the JWT token cleanly.
 * Uses localStorage when Remember Me is checked, or sessionStorage for tab-only sessions.
 */
export function setAuthToken(token, rememberMe = true) {
  memoryToken = token || null;
  try {
    localStorage.removeItem(TOKEN_STORAGE_KEY);
    sessionStorage.removeItem(TOKEN_STORAGE_KEY);
    localStorage.setItem(REMEMBER_STORAGE_KEY, rememberMe ? 'true' : 'false');

    if (!token) return;
    if (rememberMe) {
      localStorage.setItem(TOKEN_STORAGE_KEY, token);
    } else {
      sessionStorage.setItem(TOKEN_STORAGE_KEY, token);
    }
  } catch (e) {
    // Fallback to in-memory token if storage is blocked
  }
}

export function getRememberMePreference() {
  try {
    return localStorage.getItem(REMEMBER_STORAGE_KEY) !== 'false';
  } catch (e) {
    return true;
  }
}

export function clearAuthToken() {
  memoryToken = null;
  try {
    localStorage.removeItem(TOKEN_STORAGE_KEY);
    sessionStorage.removeItem(TOKEN_STORAGE_KEY);
  } catch (e) {
    // Ignore
  }
}

/**
 * Resolves relative backend media paths (e.g. /uploads/foods/...) against BACKEND_ORIGIN.
 */
export function resolveMediaUrl(url, fallback = 'https://images.unsplash.com/photo-1546069901-ba9599a7e63c?auto=format&fit=crop&w=600&q=80') {
  if (!url || typeof url !== 'string' || !url.trim()) return fallback;
  const trimmed = url.trim();
  if (/^(https?:|data:|blob:)/i.test(trimmed)) return trimmed;
  if (trimmed.startsWith('/')) return `${BACKEND_ORIGIN}${trimmed}`;
  return `${BACKEND_ORIGIN}/${trimmed}`;
}

/**
 * Custom structured API Error for consistent UI error reporting.
 */
export class ApiError extends Error {
  constructor(message, { status = 0, error = 'RequestFailed', validationErrors = null, raw = null } = {}) {
    super(message || 'An unexpected server error occurred.');
    this.name = 'ApiError';
    this.status = status;
    this.error = error;
    this.validationErrors = validationErrors;
    this.raw = raw;
  }
}

/**
 * Builds query string skipping null/undefined/empty string values.
 */
function buildQueryString(params = {}) {
  const sp = new URLSearchParams();
  Object.entries(params).forEach(([key, val]) => {
    if (val !== undefined && val !== null && val !== '') {
      sp.append(key, String(val));
    }
  });
  const qs = sp.toString();
  return qs ? `?${qs}` : '';
}

/**
 * Unwraps Spring Boot ApiResponse<T> ({ status: "SUCCESS", message, data })
 * or returns raw DTOs / Lists / Pages transparently.
 */
function unwrapResponse(payload) {
  if (
    payload &&
    typeof payload === 'object' &&
    !Array.isArray(payload) &&
    typeof payload.status === 'string' &&
    'data' in payload
  ) {
    return payload.data;
  }
  return payload;
}

/**
 * Core HTTP request executor with JWT header injection, JSON/multipart handling,
 * uniform error parsing (400, 401, 403, 404, 409, 500), and 401 expiry signaling.
 */
async function apiRequest(endpoint, { method = 'GET', body, headers = {}, skipAuthRedirect = false, rawEnvelope = false } = {}) {
  const token = getAuthToken();
  const isFormData = typeof FormData !== 'undefined' && body instanceof FormData;

  const requestHeaders = { ...headers };
  if (!isFormData && body !== undefined && !requestHeaders['Content-Type']) {
    requestHeaders['Content-Type'] = 'application/json';
  }
  if (token && !requestHeaders['Authorization']) {
    requestHeaders['Authorization'] = `Bearer ${token}`;
  }

  let response;
  try {
    response = await fetch(`${API_BASE_URL}${endpoint}`, {
      method,
      headers: requestHeaders,
      body: body === undefined ? undefined : (isFormData ? body : JSON.stringify(body))
    });
  } catch (networkErr) {
    throw new ApiError('Unable to reach the canteen server. Please ensure the backend service is running.', {
      status: 0,
      error: 'NetworkError',
      raw: networkErr
    });
  }

  const contentType = response.headers.get('content-type') || '';
  let payload = null;
  if (response.status !== 204) {
    if (contentType.includes('application/json')) {
      try {
        payload = await response.json();
      } catch (e) {
        payload = null;
      }
    } else {
      const text = await response.text().catch(() => '');
      payload = text ? { message: text } : null;
    }
  }

  if (!response.ok) {
    const serverMsg = payload?.message || payload?.error;
    const validationErrors = payload?.validationErrors || null;
    let firstValidationMsg = null;
    if (validationErrors && typeof validationErrors === 'object') {
      const firstKey = Object.keys(validationErrors)[0];
      if (firstKey) firstValidationMsg = `${firstKey}: ${validationErrors[firstKey]}`;
    }

    let fallbackMessage = 'Request failed. Please try again.';
    if (response.status === 400) fallbackMessage = 'Invalid request details submitted.';
    else if (response.status === 401) fallbackMessage = 'Your session has expired or credentials are invalid.';
    else if (response.status === 403) fallbackMessage = 'You do not have permission to perform this action.';
    else if (response.status === 404) fallbackMessage = 'Requested resource was not found.';
    else if (response.status === 409) fallbackMessage = 'Operation conflict detected. Please refresh and try again.';
    else if (response.status >= 500) fallbackMessage = 'Server error occurred while processing your request.';

    if (response.status === 401 && !skipAuthRedirect && typeof window !== 'undefined') {
      window.dispatchEvent(new CustomEvent('auth:unauthorized', {
        detail: { message: serverMsg || fallbackMessage }
      }));
    }

    throw new ApiError(firstValidationMsg || serverMsg || fallbackMessage, {
      status: response.status,
      error: payload?.error || response.statusText,
      validationErrors,
      raw: payload
    });
  }

  return rawEnvelope ? payload : unwrapResponse(payload);
}

/**
 * Triggers authenticated binary/CSV file download from a backend endpoint.
 */
async function apiDownload(endpoint, defaultFilename = 'report.csv') {
  const token = getAuthToken();
  const headers = {};
  if (token) headers['Authorization'] = `Bearer ${token}`;

  let response;
  try {
    response = await fetch(`${API_BASE_URL}${endpoint}`, {
      method: 'GET',
      headers
    });
  } catch (networkErr) {
    throw new ApiError('Unable to reach server to export report.', { status: 0, error: 'NetworkError' });
  }

  if (!response.ok) {
    if (response.status === 401 && typeof window !== 'undefined') {
      window.dispatchEvent(new CustomEvent('auth:unauthorized'));
    }
    const text = await response.text().catch(() => '');
    let parsedMsg = 'Failed to download report.';
    try {
      const json = JSON.parse(text);
      parsedMsg = json?.message || parsedMsg;
    } catch (e) {
      if (text) parsedMsg = text;
    }
    throw new ApiError(parsedMsg, { status: response.status });
  }

  const blob = await response.blob();
  const disposition = response.headers.get('content-disposition') || '';
  const match = disposition.match(/filename="?([^"]+)"?/i);
  const filename = match ? match[1] : defaultFilename;

  const url = window.URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  a.remove();
  window.URL.revokeObjectURL(url);
  return filename;
}

// =========================================================================
// Domain API Modules (Mapped 1:1 to Backend Modules 1–8)
// =========================================================================

export const healthAPI = {
  check: () => apiRequest('/health', { skipAuthRedirect: true })
};

export const authAPI = {
  login: (registrationId, password) =>
    apiRequest('/auth/login', {
      method: 'POST',
      body: { registrationId, password },
      skipAuthRedirect: true
    }),

  adminLogin: (registrationId, password) =>
    apiRequest('/auth/admin/login', {
      method: 'POST',
      body: { registrationId, password },
      skipAuthRedirect: true
    }),

  getMe: () => apiRequest('/auth/me'),

  logout: () =>
    apiRequest('/auth/logout', {
      method: 'POST',
      skipAuthRedirect: true
    })
};

export const foodsAPI = {
  getAllFoods: (params = {}) =>
    apiRequest(`/foods${buildQueryString(params)}`),

  getFoodById: (id) =>
    apiRequest(`/foods/${id}`),

  getCategories: () =>
    apiRequest('/foods/categories'),

  getDailyMenu: (date) =>
    apiRequest(`/foods/daily-menu${buildQueryString({ date })}`)
};

export const cartAPI = {
  getCart: () => apiRequest('/cart'),

  addToCart: (foodItemId, quantity = 1) =>
    apiRequest('/cart/items', {
      method: 'POST',
      body: { foodItemId, quantity }
    }),

  updateItemQuantity: (itemId, quantity) =>
    apiRequest(`/cart/items/${itemId}`, {
      method: 'PUT',
      body: { quantity }
    }),

  removeItem: (itemId) =>
    apiRequest(`/cart/items/${itemId}`, {
      method: 'DELETE'
    }),

  clearCart: () =>
    apiRequest('/cart', {
      method: 'DELETE'
    })
};

export const ordersAPI = {
  placeOrder: ({ idempotencyKey, paymentMethod = 'RAZORPAY_ONLINE', specialInstructions = '' } = {}) =>
    apiRequest('/orders', {
      method: 'POST',
      headers: idempotencyKey ? { 'X-Idempotency-Key': idempotencyKey } : {},
      body: { idempotencyKey, paymentMethod, specialInstructions }
    }),

  getMyOrders: (params = { page: 0, size: 50, sortBy: 'orderDate', direction: 'desc' }) =>
    apiRequest(`/orders${buildQueryString(params)}`),

  getOrderById: (orderId) =>
    apiRequest(`/orders/${orderId}`),

  getOrderTicket: (orderId) =>
    apiRequest(`/orders/${orderId}/ticket`),

  getOrderTimeline: (orderId) =>
    apiRequest(`/orders/${orderId}/timeline`),

  getOrderTracking: (orderId) =>
    apiRequest(`/orders/${orderId}/tracking`),

  getOrderPaymentStatus: (orderId) =>
    apiRequest(`/orders/${orderId}/payment-status`),

  cancelOrder: (orderId, reason = 'Cancelled by customer') =>
    apiRequest(`/orders/${orderId}/cancel`, {
      method: 'POST',
      body: { reason }
    })
};

export const paymentAPI = {
  getPaymentConfig: () => apiRequest('/payments/config'),

  processDemoPayment: ({ orderId, outcome = 'SUCCESS', idempotencyKey, failureReason } = {}) =>
    apiRequest('/payments/demo', {
      method: 'POST',
      body: { orderId, outcome, idempotencyKey, failureReason }
    }),

  createRazorpayOrder: (orderId) =>
    apiRequest('/payments/create-order', {
      method: 'POST',
      body: { orderId }
    }),

  verifyPayment: ({ internalOrderId, razorpayOrderId, razorpayPaymentId, razorpaySignature }) =>
    apiRequest('/payments/verify', {
      method: 'POST',
      body: {
        internalOrderId,
        razorpayOrderId,
        razorpayPaymentId,
        razorpaySignature
      }
    }),

  getOrderPayments: (orderId) =>
    apiRequest(`/payments/order/${orderId}`),

  getOrderPaymentStatus: (orderId) =>
    apiRequest(`/payments/orders/${orderId}/status`)
};

export const notificationsAPI = {
  getNotifications: () => apiRequest('/notifications'),
  getUnread: () => apiRequest('/notifications/unread'),
  getUnreadCount: () => apiRequest('/notifications/unread-count'),
  markAsRead: (id) => apiRequest(`/notifications/${id}/read`, { method: 'PATCH' }),
  markAllAsRead: () => apiRequest('/notifications/read-all', { method: 'PATCH' })
};

export const adminAPI = {
  // Dashboard & Inventory Alerts
  getDashboardSummary: (lowStockThreshold = 10) =>
    apiRequest(`/admin/dashboard/summary${buildQueryString({ lowStockThreshold })}`),

  getStockAlerts: (threshold = 10) =>
    apiRequest(`/admin/dashboard/stock-alerts${buildQueryString({ threshold })}`),

  // Categories
  getCategories: () => apiRequest('/admin/categories'),
  createCategory: (data) => apiRequest('/admin/categories', { method: 'POST', body: data }),
  updateCategory: (id, data) => apiRequest(`/admin/categories/${id}`, { method: 'PUT', body: data }),
  updateCategoryStatus: (id, active) => apiRequest(`/admin/categories/${id}/status`, { method: 'PATCH', body: { active } }),
  deleteCategory: (id) => apiRequest(`/admin/categories/${id}`, { method: 'DELETE' }),

  // Food Items
  getFoods: (params = { page: 0, size: 100 }) =>
    apiRequest(`/admin/foods${buildQueryString(params)}`),

  getFoodById: (id) => apiRequest(`/admin/foods/${id}`),

  createFood: (data) =>
    apiRequest('/admin/foods', {
      method: 'POST',
      body: data
    }),

  updateFood: (id, data) =>
    apiRequest(`/admin/foods/${id}`, {
      method: 'PUT',
      body: data
    }),

  updateFoodStock: (id, availableStock, reason = 'Admin stock adjustment') =>
    apiRequest(`/admin/foods/${id}/stock`, {
      method: 'PATCH',
      body: { availableStock, reason }
    }),

  updateFoodStatus: (id, statusPayload) =>
    apiRequest(`/admin/foods/${id}/status`, {
      method: 'PATCH',
      body: statusPayload
    }),

  deleteFood: (id) =>
    apiRequest(`/admin/foods/${id}`, {
      method: 'DELETE'
    }),

  uploadFoodImage: (file) => {
    const fd = new FormData();
    fd.append('file', file);
    return apiRequest('/admin/foods/upload-image', {
      method: 'POST',
      body: fd
    });
  },

  // Daily Menu
  getDailyMenu: (date) =>
    apiRequest(`/admin/daily-menu${buildQueryString({ date })}`),

  addToDailyMenu: (data) =>
    apiRequest('/admin/daily-menu', {
      method: 'POST',
      body: data
    }),

  updateDailyMenuStatus: (id, availableToday) =>
    apiRequest(`/admin/daily-menu/${id}/status`, {
      method: 'PATCH',
      body: { availableToday }
    }),

  removeFromDailyMenu: (id) =>
    apiRequest(`/admin/daily-menu/${id}`, {
      method: 'DELETE'
    }),

  // Orders
  getOrders: (params = { page: 0, size: 50, sortBy: 'orderDate', direction: 'desc' }) =>
    apiRequest(`/admin/orders${buildQueryString(params)}`),

  getOrderById: (orderId) =>
    apiRequest(`/admin/orders/${orderId}`),

  updateOrderStatus: (orderId, { orderStatus, adminNote, cancellationReason }) =>
    apiRequest(`/admin/orders/${orderId}/status`, {
      method: 'PATCH',
      body: { orderStatus, adminNote, cancellationReason }
    }),

  expireUnpaidOrders: () =>
    apiRequest('/admin/orders/expire-unpaid', {
      method: 'POST'
    }),

  // Users Directory
  getUsers: (params = { page: 0, size: 20, sortBy: 'createdAt', direction: 'desc' }) =>
    apiRequest(`/admin/users${buildQueryString(params)}`),

  getUserById: (userId) =>
    apiRequest(`/admin/users/${userId}`),

  createUser: (payload) =>
    apiRequest('/admin/users', {
      method: 'POST',
      body: payload
    }),

  updateUser: (userId, payload) =>
    apiRequest(`/admin/users/${userId}`, {
      method: 'PUT',
      body: payload
    }),

  updateUserStatus: (userId, active) =>
    apiRequest(`/admin/users/${userId}/status`, {
      method: 'PATCH',
      body: { active }
    }),

  // Reports & Analytics
  getSalesReport: (params = {}) =>
    apiRequest(`/admin/reports/sales${buildQueryString(params)}`),

  getOrderReport: (params = {}) =>
    apiRequest(`/admin/reports/orders${buildQueryString(params)}`),

  getPopularFoodsReport: (params = {}) =>
    apiRequest(`/admin/reports/popular-foods${buildQueryString(params)}`),

  getCategoryPerformanceReport: (params = {}) =>
    apiRequest(`/admin/reports/category-performance${buildQueryString(params)}`),

  getInventoryReport: (params = { threshold: 10 }) =>
    apiRequest(`/admin/reports/inventory${buildQueryString(params)}`),

  // CSV Exports
  exportSalesCsv: (params = {}) =>
    apiDownload(`/admin/reports/sales/export${buildQueryString(params)}`, 'sales-report.csv'),

  exportOrdersCsv: (params = {}) =>
    apiDownload(`/admin/reports/orders/export${buildQueryString(params)}`, 'orders-report.csv'),

  exportPopularFoodsCsv: (params = {}) =>
    apiDownload(`/admin/reports/popular-foods/export${buildQueryString(params)}`, 'popular-foods-report.csv'),

  exportInventoryCsv: (params = { threshold: 10 }) =>
    apiDownload(`/admin/reports/inventory/export${buildQueryString(params)}`, 'inventory-report.csv')
};

export default apiRequest;
