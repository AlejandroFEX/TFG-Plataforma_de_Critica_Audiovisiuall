import axios from 'axios'
import { getToken, clearSession } from './authStorage'

const client = axios.create({
  baseURL: '/api',
  headers: {
    'Content-Type': 'application/json',
  },
})

// Añade el token de la sesión de ESTA pestaña a todas las peticiones
client.interceptors.request.use((config) => {
  const token = getToken()
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

// Sesión caducada o inválida: se limpia y se vuelve al login.
// Las llamadas a /auth se excluyen para que un login fallido muestre su mensaje de error.
client.interceptors.response.use(
  (response) => response,
  (error) => {
    const isAuthCall = error.config?.url?.startsWith('/auth/')
    if (error.response?.status === 401 && !isAuthCall) {
      clearSession()
      window.location.href = '/login'
    }
    return Promise.reject(error)
  }
)

export default client
