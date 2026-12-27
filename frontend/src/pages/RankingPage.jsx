import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { getRanking } from '../api/auth'
import { getGenres } from '../api/catalog'
import Avatar from '../components/Avatar'

const MAX_GENRES = 3

export default function RankingPage() {
  const [selected, setSelected] = useState([]) // ids de género (máx. 3)
  const [match, setMatch] = useState('any') // 'any' | 'all'

  const { data: genres } = useQuery({
    queryKey: ['genres', 'all'],
    queryFn: () => getGenres().then(r => r.data),
    staleTime: 60 * 60 * 1000,
  })

  const { data, isLoading } = useQuery({
    queryKey: ['ranking', selected, match],
    queryFn: () => getRanking(selected, match).then(r => r.data),
    staleTime: 0, // el ranking cambia con cada voto
  })

  function toggleGenre(id) {
    setSelected(current => {
      if (current.includes(id)) return current.filter(g => g !== id)
      if (current.length >= MAX_GENRES) return current
      return [...current, id]
    })
  }

  const limitReached = selected.length >= MAX_GENRES

  return (
    <div className="page">
      <h1 className="text-4xl font-semibold">Ranking de críticos</h1>
      <p className="mb-6 mt-2 max-w-xl text-sm text-ink-soft">
        Los Critic Points premian a quien recomienda contenido poco conocido y bien
        valorado por los demás. Recomendar un éxito de taquilla suma mucho menos.
      </p>

      <div className="mb-6">
        <div className="mb-2 flex flex-wrap items-center justify-between gap-2">
          <p className="label-caps">
            Filtrar por género ({selected.length}/{MAX_GENRES})
          </p>
          {selected.length > 0 && (
            <button
              onClick={() => setSelected([])}
              className="text-xs text-ink-faint hover:text-ink"
            >
              Quitar filtros
            </button>
          )}
        </div>
        <div className="flex flex-wrap gap-1.5">
          {genres?.map(g => {
            const active = selected.includes(g.id)
            return (
              <button
                key={g.id}
                onClick={() => toggleGenre(g.id)}
                disabled={!active && limitReached}
                aria-pressed={active}
                className={`chip transition-colors disabled:cursor-not-allowed disabled:opacity-40 ${
                  active ? '!border-gem !bg-gem-soft !text-gem' : 'hover:border-ink'
                }`}
              >
                {g.name}
              </button>
            )
          })}
        </div>
        {selected.length > 1 && (
          <div className="mt-3 flex items-center gap-4 text-sm text-ink-soft">
            <label className="flex items-center gap-1.5">
              <input
                type="radio"
                name="match"
                checked={match === 'any'}
                onChange={() => setMatch('any')}
                className="accent-[var(--color-gem)]"
              />
              Alguno de los géneros
            </label>
            <label className="flex items-center gap-1.5">
              <input
                type="radio"
                name="match"
                checked={match === 'all'}
                onChange={() => setMatch('all')}
                className="accent-[var(--color-gem)]"
              />
              Todos a la vez
            </label>
          </div>
        )}
        {selected.length > 0 && (
          <p className="mt-2 text-xs text-ink-faint">
            Solo cuentan las recomendaciones de ese género. Se muestran los 100 mejores críticos.
          </p>
        )}
      </div>

      {isLoading && (
        <p className="py-16 text-center text-sm text-ink-faint">Cargando…</p>
      )}

      {data?.length === 0 && (
        <p className="py-16 text-center text-sm text-ink-soft">
          {selected.length > 0
            ? 'Nadie ha recomendado todavía contenido de estos géneros.'
            : 'Aún no hay críticos.'}
        </p>
      )}

      {data?.length > 0 && (
        <ol className="panel divide-y divide-line">
          {data.map((critic, index) => (
            <li key={critic.id}>
              <Link
                to={`/profile/${critic.id}${selected.length ? `?genre=${selected.join(',')}` : ''}`}
                className="flex items-center gap-5 p-5 transition-colors hover:bg-paper"
              >
                <span
                  className={`w-8 shrink-0 text-center font-serif text-3xl font-semibold tabular-nums ${
                    index < 3 ? 'text-ink' : 'text-ink-faint/60'
                  }`}
                >
                  {index + 1}
                </span>
                <Avatar src={critic.avatarUrl} name={critic.username} size="xl" />
                <div className="min-w-0 flex-1">
                  <p className="text-lg font-medium [overflow-wrap:anywhere]">
                    {critic.username}
                  </p>
                  {critic.bio && (
                    <p className="mt-0.5 line-clamp-2 whitespace-pre-line text-xs text-ink-faint [overflow-wrap:anywhere]">
                      {critic.bio}
                    </p>
                  )}
                </div>
                <div className="shrink-0 text-right">
                  <p className="font-serif text-xl font-semibold tabular-nums text-gem">
                    {critic.criticPoints.toFixed(2)}
                  </p>
                  <p className="label-caps">
                    {selected.length > 0 ? 'CP del género' : 'Critic Points'}
                  </p>
                </div>
              </Link>
            </li>
          ))}
        </ol>
      )}
    </div>
  )
}
