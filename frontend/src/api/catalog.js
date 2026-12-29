import client from './client'

export const searchCatalog = ({ query, type, genre, niche, from, to }) =>
  client.get('/catalog/search', {
    params: {
      query: query || '',
      type,
      genre: genre || undefined,
      niche: niche || undefined,
      from: from || undefined,
      to: to || undefined,
    },
  })

/** Una página de resultados (scroll infinito). */
export const browseCatalog = ({ query, type, genre, niche, page, from, to }) =>
  client.get('/catalog/browse', {
    params: {
      query: query || '',
      type,
      genre: genre || undefined,
      niche: niche || undefined,
      from: from || undefined,
      to: to || undefined,
      page,
    },
  })

export const getTitle = (tmdbId, type) =>
  client.get(`/catalog/${tmdbId}`, { params: { type } })

export const getProviders = (tmdbId, type) =>
  client.get(`/catalog/${tmdbId}/providers`, { params: { type } })

export const getGenres = (type) =>
  client.get('/catalog/genres', { params: { type } })
