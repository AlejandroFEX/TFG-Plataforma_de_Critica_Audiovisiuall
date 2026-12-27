// Tras publicar, valorar o quitar una valoración cambian varias pantallas a la vez: el perfil
// del curador, el feed, la ficha del título, el ranking... Se marcan todas como obsoletas; las
// que estén abiertas se recargan al momento y las demás en cuanto se visiten, en lugar de
// enseñar datos en caché de hasta 5 minutos.
const AFFECTED = ['recommendations', 'titleRecs', 'feed', 'profile', 'ranking', 'suggestedCritics']

export function invalidateRecommendationData(queryClient) {
  return Promise.all(
    AFFECTED.map((key) => queryClient.invalidateQueries({ queryKey: [key] }))
  )
}
