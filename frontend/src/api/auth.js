import client from './client'

export const register = (data) => client.post('/auth/register', data)
export const login = (data) => client.post('/auth/login', data)
export const getMe = () => client.get('/users/me')
export const getProfile = (id) => client.get(`/users/${id}/profile`)
/** genres: ids de género de TMDB (máx. 3). match: 'any' | 'all'. */
export const getRanking = (genres = [], match = 'any') =>
  client.get('/ranking', {
    params: genres.length ? { genre: genres.join(','), match } : undefined,
  })
export const searchUsers = (q) => client.get('/users/search', { params: { q } })
export const updateProfile = (data) => client.patch('/users/me', data)
export const uploadAvatar = (file) => {
  const form = new FormData()
  form.append('file', file)
  return client.post('/users/me/avatar', form, {
    headers: { 'Content-Type': 'multipart/form-data' },
  })
}

/** Cambia la contraseña (exige la actual). */
export const changePassword = (currentPassword, newPassword) =>
  client.put('/users/me/password', { currentPassword, newPassword })

/** Elimina la cuenta propia (exige la contraseña). */
export const deleteAccount = (password) =>
  client.delete('/users/me', { data: { password } })
