import client from './client'

/** Títulos al azar (medianamente populares) para que el usuario marque los que le gustan. */
export const getOnboardingTitles = () => client.get('/onboarding/titles')

export const getPreferences = () => client.get('/users/me/preferences')

/** selections: [{ tmdbId, mediaType, genreIds }]. Vacío = omitir el onboarding. */
export const savePreferences = (selections) =>
  client.put('/users/me/preferences', { selections })

/** Críticos con más Critic Points en los géneros elegidos por el usuario. */
/** Géneros que le gustan ahora (elegidos + valorados bien), con su peso. */
export const getTaste = () => client.get('/users/me/taste')
export const getSuggestedCritics = () => client.get('/users/me/suggested-critics')
