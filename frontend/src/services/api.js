import api from '../api/axiosInstance'

export async function apiFetch(url, options = {}) {
  const method = (options.method || 'GET').toUpperCase()
  const headers = options.headers || {}
  let data = undefined
  if (options.body) {
    try {
      data = typeof options.body === 'string' ? JSON.parse(options.body) : options.body
    } catch {
      data = options.body
    }
  }

  try {
    const response = await api.request({
      url,
      method,
      headers,
      data,
    })
    return {
      ok: true,
      status: response.status,
      statusText: response.statusText,
      json: async () => response.data,
      data: response.data,
    }
  } catch (error) {
    const status = error.response?.status || 500
    const errData = error.response?.data || { message: error.message || 'Request failed' }
    return {
      ok: false,
      status,
      statusText: error.response?.statusText || 'Error',
      json: async () => errData,
      data: errData,
    }
  }
}

export default api

