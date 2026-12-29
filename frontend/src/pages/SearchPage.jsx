import { useState } from 'react'
import { useQuery, useInfiniteQuery, useQueryClient, keepPreviousData } from '@tanstack/react-query'
import { browseCatalog, getGenres } from '../api/catalog'
import { publishRecommendation } from '../api/recommendations'
import { useAuth } from '../context/AuthContext'
import { invalidateRecommendationData } from '../api/invalidate'
import { Link } from 'react-router-dom'
import useDebounce from '../hooks/useDebounce'
import useInfiniteScroll from '../hooks/useInfiniteScroll'
import UserSearch from '../components/UserSearch'
import Poster from '../components/Poster'

/** Páginas que se cargan solas al hacer scroll; después aparece el botón «Mostrar más». */
const AUTO_PAGES = 5

export default function SearchPage() {
  const { user } = useAuth()
  const queryClient = useQueryClient()
  const [tab, setTab] = useState('content') // 'content' | 'users'
  const [query, setQuery] = useState('')
  const [mediaType, setMediaType] = useState('MOVIE')
  const [genre, setGenre] = useState('')
  const [niche, setNiche] = useState(false)
  const [year, setYear] = useState('')
  const [publishing, setPublishing] = useState(null)
  const [text, setText] = useState('')
  const [success, setSuccess] = useState(null)
  const [error, setError] = useState(null)

  const q = useDebounce(query.trim(), 400)
  const hasCriteria = true // sin criterios se muestran los títulos de los críticos con más CP
  const yearValue = /^\d{4}$/.test(year) ? year : ''
  const isDefault = q.length === 0 && genre === '' && yearValue === ''

  const {
    data,
    isFetching,
    isFetchingNextPage,
    fetchNextPage,
    hasNextPage,
  } = useInfiniteQuery({
    queryKey: ['search', q, mediaType, genre, niche, yearValue],
    queryFn: ({ pageParam }) =>
      browseCatalog({ query: q, type: mediaType, genre, niche, year: yearValue, page: pageParam })
        .then(r => r.data),
    initialPageParam: 1,
    getNextPageParam: last => (last.hasMore ? last.page + 1 : undefined),
    enabled: tab === 'content' && hasCriteria,
    placeholderData: keepPreviousData,
  })

  const { data: genres } = useQuery({
    queryKey: ['genres', mediaType],
    queryFn: () => getGenres(mediaType).then(r => r.data),
    staleTime: 60 * 60 * 1000,
  })

  const results = hasCriteria
    ? data?.pages.flatMap(p => p.results)
    : undefined
  const loadedPages = data?.pages.length ?? 0
  const autoLoading = loadedPages < AUTO_PAGES

  const sentinelRef = useInfiniteScroll({
    enabled: !!hasNextPage && !isFetchingNextPage && autoLoading && results?.length > 0,
    onLoadMore: fetchNextPage,
  })

  function changeType(value) {
    setMediaType(value)
    setGenre('') // los géneros de películas y series no coinciden
  }

  async function handlePublish(title) {
    if (text.trim().length < 10) return
    setError(null)
    setSuccess(null)
    try {
      await publishRecommendation({
        tmdbId: title.tmdbId,
        mediaType: title.mediaType,
        text,
      })
      await invalidateRecommendationData(queryClient)
      setSuccess(title.name)
      setPublishing(null)
      setText('')
    } catch (err) {
      setError(err.response?.data?.message || 'Error al publicar')
    }
  }

  return (
    <div className="page">
      <h1 className="mb-6 text-4xl font-semibold">Buscar</h1>

      {/* Pestañas */}
      <div className="mb-6 flex gap-6 border-b border-line">
        {[['content', 'Contenido'], ['users', 'Usuarios']].map(([key, label]) => (
          <button
            key={key}
            onClick={() => setTab(key)}
            className={`-mb-px border-b-2 pb-2.5 text-sm font-medium transition-colors ${
              tab === key
                ? 'border-ink text-ink'
                : 'border-transparent text-ink-faint hover:text-ink'
            }`}
          >
            {label}
          </button>
        ))}
      </div>

      {tab === 'users' && <UserSearch />}

      {tab === 'content' && (
        <>
          <div className="mb-3 grid gap-2 sm:grid-cols-[auto_auto_6rem_1fr]">
            <select
              value={mediaType}
              onChange={e => changeType(e.target.value)}
              aria-label="Tipo de contenido"
              className="input"
            >
              <option value="MOVIE">Películas</option>
              <option value="TV">Series</option>
            </select>
            <select
              value={genre}
              onChange={e => setGenre(e.target.value)}
              aria-label="Género"
              className="input"
            >
              <option value="">Todos los géneros</option>
              {genres?.map(g => (
                <option key={g.id} value={g.id}>{g.name}</option>
              ))}
            </select>
            <input
              type="number"
              inputMode="numeric"
              min={1888}
              max={2100}
              value={year}
              onChange={e => setYear(e.target.value.slice(0, 4))}
              aria-label="Año de estreno"
              placeholder="Año"
              className="input"
            />
            <input
              type="text"
              value={query}
              onChange={e => setQuery(e.target.value)}
              placeholder="Título (opcional si eliges género)…"
              className="input"
            />
          </div>

          {q.length === 0 && (genre !== '' || yearValue !== '') && (
            <label className="mb-3 flex items-center gap-2 text-sm text-ink-soft">
              <input
                type="checkbox"
                checked={niche}
                onChange={e => setNiche(e.target.checked)}
                className="accent-[var(--color-gem)]"
              />
              Mostrar primero las menos populares
            </label>
          )}

          {success && (
            <div className="mb-4 rounded-md bg-gem-soft px-3 py-2 text-sm text-gem">
              Recomendación publicada para «{success}».
            </div>
          )}
          {error && <div className="alert-error mb-4">{error}</div>}

          {isDefault && (
            <p className="mb-3 text-sm text-ink-soft">
              Recomendados por los críticos con más Critic Points. Escribe un título, elige un
              género o indica un año para buscar en todo el catálogo.
            </p>
          )}
          {hasCriteria && isFetching && !results && (
            <p className="py-12 text-center text-sm text-ink-faint">Buscando…</p>
          )}
          {hasCriteria && !isFetching && results?.length === 0 && (
            <p className="py-12 text-center text-sm text-ink-soft">
              {isDefault
                ? 'Todavía no hay recomendaciones publicadas. ¡Busca un título y publica la primera!'
                : 'Sin resultados con estos criterios.'}
            </p>
          )}

          {results?.length > 0 && (
            <ul className="panel divide-y divide-line">
              {results.map(title => (
                <li key={`${title.mediaType}-${title.tmdbId}`} className="flex gap-5 p-5">
                  <Link to={`/title/${title.mediaType}/${title.tmdbId}`} className="shrink-0">
                    <Poster url={title.posterUrl} title={title.name} size="md" />
                  </Link>

                  <div className="min-w-0 flex-1">
                    <div className="flex items-start justify-between gap-3">
                      <div className="min-w-0">
                        <h3 className="font-serif text-xl font-semibold leading-snug [overflow-wrap:anywhere]"><Link to={`/title/${title.mediaType}/${title.tmdbId}`} className="hover:text-gem">
                          {title.name}
                          {title.releaseDate && (
                            <span className="font-normal text-ink-faint">
                              {' '}{title.releaseDate.slice(0, 4)}
                            </span>
                          )}
                        </Link></h3>
                        <p className="mt-0.5 flex flex-wrap items-center gap-x-2 text-xs text-ink-faint">
                          <span>Popularidad {title.popularity?.toFixed(1)}</span>
                          {title.hiddenGem && <span className="chip chip-gem">◆ Joya oculta</span>}
                        </p>
                        {title.genres?.length > 0 && (
                          <p className="mt-1 text-xs text-ink-soft">
                            {title.genres.join(' · ')}
                          </p>
                        )}
                      </div>
                      {user && (
                        <button
                          onClick={() =>
                            setPublishing(publishing === title.tmdbId ? null : title.tmdbId)
                          }
                          className="btn btn-secondary shrink-0 !px-3 !py-1 text-xs"
                        >
                          Recomendar
                        </button>
                      )}
                    </div>

                    {publishing === title.tmdbId && (
                      <div className="mt-3">
                        <textarea
                          value={text}
                          onChange={e => setText(e.target.value)}
                          maxLength={2000}
                          rows={4}
                          placeholder="¿Por qué merece la pena? (mínimo 10 caracteres)…"
                          className="input resize-none"
                        />
                        <div className="mt-2 flex items-center justify-between">
                          <span className="text-xs text-ink-faint">{text.length}/2000</span>
                          <button
                            onClick={() => handlePublish(title)}
                            disabled={text.trim().length < 10}
                            className="btn btn-primary !px-4 !py-1 text-xs"
                          >
                            Publicar
                          </button>
                        </div>
                      </div>
                    )}
                  </div>
                </li>
              ))}
            </ul>
          )}

          {results?.length > 0 && hasNextPage && (
            <div ref={sentinelRef} className="py-6 text-center">
              {isFetchingNextPage ? (
                <p className="text-sm text-ink-faint">Cargando más…</p>
              ) : (
                !autoLoading && (
                  <button onClick={() => fetchNextPage()} className="btn btn-secondary">
                    Mostrar más resultados
                  </button>
                )
              )}
            </div>
          )}
          {results?.length > 0 && !hasNextPage && !isFetching && (
            <p className="py-6 text-center text-xs text-ink-faint">No hay más resultados.</p>
          )}
        </>
      )}
    </div>
  )
}
