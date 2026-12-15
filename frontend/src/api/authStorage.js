// Sesión del usuario: compartida entre pestañas y persistente (localStorage).
//
// Las pestañas se mantienen sincronizadas con el evento "storage": cuando OTRA pestaña inicia
// o cierra sesión, el navegador avisa a las demás (ver onSessionChangedElsewhere).
// Sin esa sincronización, una pestaña seguiría mostrando una cuenta mientras sus peticiones
// salen con el token de otra.
const KEY_TOKEN = 'token'
const KEY_USER = 'user'

function pickStorage() {
  try {
    const probe = '__fictionary_probe__'
    window.localStorage.setItem(probe, '1')
    window.localStorage.removeItem(probe)
    return window.localStorage
  } catch {
    // Almacenamiento bloqueado (navegación privada estricta): la sesión vive solo en memoria
    const memory = new Map()
    return {
      getItem: (key) => (memory.has(key) ? memory.get(key) : null),
      setItem: (key, value) => { memory.set(key, String(value)) },
      removeItem: (key) => { memory.delete(key) },
    }
  }
}

const store = pickStorage()

// Limpieza única de la sesión por pestaña que usó la versión anterior
try {
  window.sessionStorage.removeItem(KEY_TOKEN)
  window.sessionStorage.removeItem(KEY_USER)
} catch {
  // sin acceso a sessionStorage: no importa
}

/** ¿Ha caducado el JWT? Lee el campo "exp" del payload; un token ilegible cuenta como caducado. */
function isExpired(token) {
  try {
    const payload = token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')
    const { exp } = JSON.parse(atob(payload))
    return typeof exp === 'number' && exp * 1000 <= Date.now()
  } catch {
    return true
  }
}

export function getToken() {
  const token = store.getItem(KEY_TOKEN)
  if (!token) return null
  if (isExpired(token)) {
    clearSession()
    return null
  }
  return token
}

export function getUser() {
  try {
    const raw = store.getItem(KEY_USER)
    return raw ? JSON.parse(raw) : null
  } catch {
    return null
  }
}

export function saveSession(user, token) {
  store.setItem(KEY_USER, JSON.stringify(user))
  store.setItem(KEY_TOKEN, token)
}

export function clearSession() {
  store.removeItem(KEY_USER)
  store.removeItem(KEY_TOKEN)
}

/**
 * Avisa cuando OTRA pestaña cambia la sesión (inicio, cierre o cambio de cuenta).
 * El evento "storage" no se dispara en la pestaña que hace el cambio, solo en las demás.
 * Devuelve la función para dejar de escuchar.
 */
export function onSessionChangedElsewhere(callback) {
  function handler(event) {
    if (event.storageArea !== window.localStorage) return
    // key === null significa que se vació todo el almacenamiento
    if (event.key !== null && event.key !== KEY_TOKEN && event.key !== KEY_USER) return
    callback()
  }
  window.addEventListener('storage', handler)
  return () => window.removeEventListener('storage', handler)
}
