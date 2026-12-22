import { useQuery, useQueryClient } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { getPreferences, getSuggestedCritics } from '../api/onboarding'
import { getGenres } from '../api/catalog'
import { follow } from '../api/social'
import Avatar from './Avatar'

/** Columna derecha del feed: críticos con más CP en los géneros que eligió el usuario. */
export default function SuggestedCritics() {
  const queryClient = useQueryClient()

  const { data: preferences } = useQuery({
    queryKey: ['preferences'],
    queryFn: () => getPreferences().then(r => r.data),
  })
  const { data: critics, isLoading } = useQuery({
    queryKey: ['suggestedCritics'],
    queryFn: () => getSuggestedCritics().then(r => r.data),
    staleTime: 0,
  })
  const { data: genres } = useQuery({
    queryKey: ['genres'],
    queryFn: () => getGenres().then(r => r.data),
    staleTime: 60_000,
  })

  const names = new Map((genres ?? []).map(g => [g.id, g.name]))
  const topGenres = (preferences?.genres ?? [])
    .slice(0, 3)
    .map(g => names.get(g.genreId))
    .filter(Boolean)
  const genreParam = (preferences?.genres ?? []).slice(0, 3).map(g => g.genreId).join(',')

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
    <section className="panel p-4" aria-label="Críticos recomendados">
      <h2 className="label-caps mb-1">Críticos para ti</h2>
      {topGenres.length > 0 ? (
        <p className="mb-3 text-xs text-ink-faint">Según tus géneros: {topGenres.join(' · ')}</p>
      ) : (
        <p className="mb-3 text-xs text-ink-faint">
          {preferences?.completed
            ? 'Los mejores críticos de la plataforma.'
            : 'Elige tus gustos para afinar las sugerencias.'}
        </p>
      )}

      {isLoading && <p className="py-4 text-center text-xs text-ink-faint">Cargando…</p>}
      {!isLoading && critics?.length === 0 && (
        <p className="py-2 text-xs text-ink-soft">
          Aún no hay críticos para estos géneros. ¡Sé el primero en recomendar!
        </p>
      )}

      <ul className="space-y-3">
        {critics?.map(critic => (
          <li key={critic.id} className="flex items-center gap-3">
            <Link
              to={`/profile/${critic.id}${genreParam ? `?genre=${genreParam}` : ''}`}
              className="flex min-w-0 flex-1 items-center gap-2.5 hover:text-gem"
            >
              <Avatar src={critic.avatarUrl} name={critic.username} size="sm" />
              <span className="min-w-0">
                <span className="block truncate text-sm font-medium">{critic.username}</span>
                <span className="block text-xs tabular-nums text-gem">
                  {critic.criticPoints.toFixed(2)} CP
                </span>
              </span>
            </Link>
            <button
              onClick={() => handleFollow(critic.id)}
              className="btn btn-secondary shrink-0 !px-2.5 !py-1 text-xs"
            >
              Seguir
            </button>
          </li>
        ))}
      </ul>

      {preferences && !preferences.completed && (
        <Link to="/onboarding" className="mt-4 block text-xs font-medium text-gem hover:underline">
          Elegir mis gustos →
        </Link>
      )}
    </section>
  )
}
