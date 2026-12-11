import axios from 'axios';
import { getToken, removeToken } from './authService';

const baseURL =
  import.meta.env.VITE_API_BASE_URL?.replace(/\/+$/, '') || 'http://localhost:8080';

const apiClient = axios.create({
  baseURL,
  timeout: 30000,
  headers: {
    'Content-Type': 'application/json',
    Accept: 'application/json',
  },
});

apiClient.interceptors.request.use(
  (config) => {
    const token = getToken();
    if (token) {
      config.headers.Authorization = `Bearer ${token}`;
    }
    return config;
  },
  (error) => Promise.reject(error)
);

apiClient.interceptors.response.use(
  (response) => response,
  (error) => {
    const status = error.response?.status;
    const serverData = error.response?.data;

    if (status === 401) {
      removeToken();
      if (window.location.pathname !== '/login') {
        window.location.href = '/login';
      }
    }

    const detailMessage =
      Array.isArray(serverData?.details) && serverData.details.length > 0
        ? serverData.details[0]
        : null;

    const friendlyMessage =
      detailMessage ||
      serverData?.message ||
      (error.code === 'ECONNABORTED'
        ? 'The server took too long to respond. Please try again.'
        : null) ||
      (status ? `Request failed with HTTP ${status}` : 'Unable to reach KrishiVaani server.');

    return Promise.reject(new Error(friendlyMessage));
  }
);

export default apiClient;
