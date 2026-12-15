import { createContext, useContext, useEffect, useState } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import {
  getToken,
  getUser,
  saveSession,
  clearSession,
  onSessionChangedElsewhere,
} from '../api/authStorage'

const AuthContext = createContext(null)

export function AuthProvider({ children }) {
  const queryClient = useQueryClient()

  // Solo hay usuario si también hay un token válido (evita estados a medias)
  const [token, setToken] = useState(getToken)
  const [user, setUser] = useState(() => (getToken() ? getUser() : null))

  // Otra pestaña inició o cerró sesión, quizá con otra cuenta: lo que esta pestaña muestra
  // ya no es fiable, así que se recarga desde la sesión compartida. Es un caso raro y
  // recargar es la forma más segura de no mezclar datos de dos cuentas.
  useEffect(() => onSessionChangedElsewhere(() => window.location.reload()), [])

  function loginUser(userData, tokenValue) {
    // Los datos en caché pertenecen a la cuenta anterior: no deben verse con la nueva
    queryClient.clear()
    saveSession(userData, tokenValue)
    setUser(userData)
    setToken(tokenValue)
  }

  function logoutUser() {
    queryClient.clear()
    clearSession()
    setUser(null)
    setToken(null)
  }

  return (
    <AuthContext.Provider value={{ user, token, loginUser, logoutUser }}>
      {children}
    </AuthContext.Provider>
  )
}

export function useAuth() {
  return useContext(AuthContext)
}
