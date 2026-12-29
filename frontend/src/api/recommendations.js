import client from './client'

export const publishRecommendation = (data) =>
  client.post('/recommendations', data)

/** El autor cambia el texto de su recomendación. */
export const editRecommendation = (id, text) =>
  client.patch(`/recommendations/${id}`, { text })

export const rateRecommendation = (id, score) =>
  client.post(`/recommendations/${id}/ratings`, { score })

export const unrateRecommendation = (id) =>
  client.delete(`/recommendations/${id}/ratings`)

/** genres: ids de género de TMDB; si se indican, solo las de títulos de alguno de ellos. */
export const getRecommendationsByUser = (userId, genres = []) =>
  client.get(`/recommendations/users/${userId}`, {
    params: genres.length ? { genre: genres.join(',') } : undefined,
  })

/** CP del crítico contando solo esos géneros (sin géneros: sus CP totales). */
export const getCuratorPoints = (userId, genres = []) =>
  client.get(`/recommendations/users/${userId}/points`, {
    params: genres.length ? { genre: genres.join(',') } : undefined,
  })

/** Géneros en los que ha recomendado un crítico, con el número de recomendaciones. */
export const getCuratorGenres = (userId) =>
  client.get(`/recommendations/users/${userId}/genres`)

export const getRecommendationById = (id) =>
  client.get(`/recommendations/${id}`)

export const getTitleRecommendations = (tmdbId, type) =>
  client.get(`/recommendations/title/${tmdbId}`, { params: { type } })

export const deleteRecommendation = (id) =>
  client.delete(`/recommendations/${id}`)
