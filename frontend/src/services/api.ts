import axios from 'axios';

const API_URL = process.env.REACT_APP_API_URL || 'http://localhost:8080';

const api = axios.create({ baseURL: API_URL });

// Attach JWT to every request automatically
api.interceptors.request.use(config => {
  const token = localStorage.getItem('token');
  if (token) config.headers.Authorization = `Bearer ${token}`;
  return config;
});

// Redirect to login on 401
api.interceptors.response.use(
  res => res,
  err => {
    if (err.response?.status === 401) {
      localStorage.removeItem('token');
      window.location.href = '/login';
    }
    return Promise.reject(err);
  }
);

// ── Auth ────────────────────────────────────────────────────────────────────

export const authApi = {
  register: (data: { name: string; email: string; password: string; phone?: string }) =>
    api.post('/api/users/register', data),
  login: (data: { email: string; password: string }) =>
    api.post('/api/users/login', data),
  getProfile: (userId: number) =>
    api.get(`/api/users/profile/${userId}`),
};

// ── Restaurants ─────────────────────────────────────────────────────────────

export const restaurantApi = {
  getAll: (params?: { city?: string; cuisine?: string }) =>
    api.get('/api/restaurants', { params }),
  getById: (id: number) =>
    api.get(`/api/restaurants/${id}`),
  getMenu: (id: number) =>
    api.get(`/api/restaurants/${id}/menu`),
};

// ── Orders ──────────────────────────────────────────────────────────────────

export const orderApi = {
  create: (data: {
    restaurantId: number;
    deliveryAddressId: number;
    items: { menuItemId: number; quantity: number }[];
    couponCode?: string;
    specialNotes?: string;
  }) => api.post('/api/orders', data),
  getById: (id: number)         => api.get(`/api/orders/${id}`),
  getMyOrders: (userId: number) => api.get(`/api/orders/user/${userId}`),
  cancel: (id: number)          => api.delete(`/api/orders/${id}`),
};

// ── Delivery ────────────────────────────────────────────────────────────────

export const deliveryApi = {
  getByOrder: (orderId: number) => api.get(`/api/deliveries/order/${orderId}`),
};

// ── Analytics ───────────────────────────────────────────────────────────────

export const analyticsApi = {
  getSummary: ()                             => api.get('/api/analytics/summary'),
  getRevenue: (from: string, to: string)     => api.get('/api/analytics/revenue', { params: { from, to } }),
  getTopRestaurants: ()                      => api.get('/api/analytics/top-restaurants'),
  getToday: ()                               => api.get('/api/analytics/today'),
};

export default api;
