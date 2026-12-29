import { useQuery, useQueryClient } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { getTaste, getSuggestedCritics } from '../api/onboarding'
import { getGenres } from '../api/catalog'
import { follow } from '../api/social'
import Avatar from './Avatar'

/**
 * Columna derecha del feed: los críticos que más suman al gusto del usuario (lo que eligió y lo que
 * valora bien). Se recalcula con cada valoración.
 */
export default function SuggestedCritics() {
  const queryClient = useQueryClient()

  // Se invalida junto a los críticos (misma clave base) cada vez que el usuario valora
  const { data: taste } = useQuery({
    queryKey: ['suggestedCritics', 'taste'],
    queryFn: () => getTaste().then(r => r.data),
    staleTime: 0,
  })
  const { data: critics, isLoading } = useQuery({
    queryKey: ['suggestedCritics', 'list'],
    queryFn: () => getSuggestedCritics().then(r => r.data),
    staleTime: 0,
  })
  const { data: genres } = useQuery({
    queryKey: ['genres'],
    queryFn: () => getGenres().then(r => r.data),
    staleTime: 60_000,
  })

  const names = new Map((genres ?? []).map(g => [g.id, g.name]))
  const chosen = taste?.genres ?? []
  const chosenNames = chosen.map(g => names.get(g.genreId)).filter(Boolean)
  // El perfil del crítico se abre filtrado por los géneros elegidos (el servidor admite hasta 10)
  const genreParam = chosen.slice(0, 10).map(g => g.genreId).join(',')

  async function handleFollow(id) {
    try {
      await follow(id)
      queryClient.invalidateQueries({ queryKey: ['suggestedCritics'] })
      queryClient.invalidateQueries({ queryKey: ['feed'] })
      queryClient.invalidateQueries({ queryKey: ['followingList'] })
    } catch (err) {
      console.error(err)
    }
  }

  return (
    <section className="panel overflow-hidden" aria-label="Críticos recomendados">
      <div className="border-b border-line px-5 py-4">
        <h2 className="font-serif text-xl font-semibold">Críticos para ti</h2>
        {chosenNames.length > 0 ? (
          <div className="mt-2 flex flex-wrap gap-1.5">
            {chosenNames.slice(0, 6).map(n => (
              <span key={n} className="chip chip-gem">{n}</span>
            ))}
            {chosenNames.length > 6 && (
              <span className="chip">+{chosenNames.length - 6}</span>
            )}
          </div>
        ) : (
          <p className="mt-1 text-sm text-ink-faint">
            Los mejores críticos de la plataforma. Valora recomendaciones para afinar las sugerencias.
          </p>
        )}
      </div>

      {isLoading && <p className="px-5 py-6 text-center text-sm text-ink-faint">Cargando…</p>}
      {!isLoading && critics?.length === 0 && (
        <p className="px-5 py-5 text-sm text-ink-soft">
          Aún no hay críticos para estos géneros. ¡Sé el primero en recomendar!
        </p>
      )}

      <ul className="divide-y divide-line">
        {critics?.map(critic => (
          <li key={critic.id} className="flex items-center gap-4 px-5 py-4">
            <Link
              to={`/profile/${critic.id}${genreParam ? `?genre=${genreParam}` : ''}`}
              className="flex min-w-0 flex-1 items-center gap-4 hover:text-gem"
            >
              <Avatar src={critic.avatarUrl} name={critic.username} size="xl" />
              <span className="min-w-0">
                <span className="block truncate text-base font-medium">{critic.username}</span>
                <span className="block text-base font-semibold tabular-nums text-gem">
                  <span title="Critic Points de sus recomendaciones, ponderados por cuánto encajan con tus géneros">
                    {critic.criticPoints.toFixed(2)} <span className="text-sm font-normal">CP afines</span>
                  </span>
                </span>
              </span>
            </Link>
            <button
              onClick={() => handleFollow(critic.id)}
              className="btn btn-primary shrink-0 !px-4 !py-1.5"
            >
              Seguir
            </button>
          </li>
        ))}
      </ul>

      {taste && taste.genres.length === 0 && (
        <Link
          to="/onboarding"
          className="block border-t border-line px-5 py-3 text-sm font-medium text-gem hover:bg-paper"
        >
          Elegir mis gustos →
        </Link>
      )}
    </section>
  )
}
