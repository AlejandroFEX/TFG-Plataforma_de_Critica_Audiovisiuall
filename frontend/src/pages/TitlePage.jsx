import { useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { getTitle, getProviders } from '../api/catalog'
import { getTitleRecommendations, publishRecommendation } from '../api/recommendations'
import { useAuth } from '../context/AuthContext'
import { invalidateRecommendationData } from '../api/invalidate'
import Poster from '../components/Poster'
import RecommendationCard from '../components/RecommendationCard'
import SeasonList from '../components/SeasonList'

const GROUPS = [
  ['flatrate', 'Streaming (suscripción)'],
  ['rent', 'Alquiler'],
  ['buy', 'Compra'],
]

function regionName(code) {
  try {
    return new Intl.DisplayNames(['es'], { type: 'region' }).of(code) ?? code
  } catch {
    return code
  }
}

function Providers({ data, loading }) {
  return (
    <section className="panel mb-8 p-5">
      <h2 className="mb-3 text-xl font-semibold">Dónde verla</h2>

      {loading && <p className="text-sm text-ink-faint">Buscando plataformas…</p>}

      {!loading && !data?.available && (
        <p className="text-sm text-ink-soft">
          No hay información de plataformas para {data ? regionName(data.region) : 'tu región'}.
        </p>
      )}

      {data?.available && (
        <div className="space-y-4">
          <p className="text-xs text-ink-faint">Disponibilidad en {regionName(data.region)}</p>
          {GROUPS.filter(([key]) => data[key]?.length > 0).map(([key, label]) => (
            <div key={key}>
              <p className="label-caps mb-2">{label}</p>
              <ul className="flex flex-wrap gap-2">
                {data[key].map(p => (
                  <li key={p.id}>
                    {p.logoUrl ? (
                      <img
                        src={p.logoUrl}
                        alt={p.name}
                        title={p.name}
                        className="h-10 w-10 rounded-lg object-cover ring-1 ring-black/10"
                      />
                    ) : (
                      <span className="chip">{p.name}</span>
                    )}
                  </li>
                ))}
              </ul>
            </div>
          ))}
          {data.link && (
            <a
              href={data.link}
              target="_blank"
              rel="noreferrer"
              className="inline-block text-sm text-gem hover:underline"
            >
              Ver todas las opciones →
            </a>
          )}
        </div>
      )}

      <p className="mt-4 text-[11px] text-ink-faint">
        Datos de disponibilidad proporcionados por{' '}
        <a href="https://www.justwatch.com" target="_blank" rel="noreferrer" className="underline">
          JustWatch
        </a>
        .
      </p>
    </section>
  )
}

export default function TitlePage() {
  const { type, tmdbId } = useParams()
  const mediaType = type?.toUpperCase()
  const valid = mediaType === 'MOVIE' || mediaType === 'TV'
  const { user } = useAuth()
  const queryClient = useQueryClient()

  const [writing, setWriting] = useState(false)
  const [text, setText] = useState('')
  const [error, setError] = useState(null)
  const [publishing, setPublishing] = useState(false)

  const titleQuery = useQuery({
    queryKey: ['title', mediaType, tmdbId],
    queryFn: () => getTitle(tmdbId, mediaType).then(r => r.data),
    enabled: valid,
    retry: false,
  })

  const providersQuery = useQuery({
    queryKey: ['providers', mediaType, tmdbId],
    queryFn: () => getProviders(tmdbId, mediaType).then(r => r.data),
    enabled: valid,
    staleTime: 60 * 60 * 1000,
  })

  const recsQuery = useQuery({
    queryKey: ['titleRecs', mediaType, tmdbId],
    queryFn: () => getTitleRecommendations(tmdbId, mediaType).then(r => r.data),
    enabled: valid,
  })

  async function handlePublish() {
    if (text.trim().length < 10) return
    setPublishing(true)
    setError(null)
    try {
      await publishRecommendation({ tmdbId: Number(tmdbId), mediaType, text })
      setText('')
      setWriting(false)
      await invalidateRecommendationData(queryClient)
    } catch (err) {
      setError(err.response?.data?.message || 'No se pudo publicar la recomendación')
    } finally {
      setPublishing(false)
    }
  }

  if (!valid || titleQuery.isError) {
    return (
      <div className="page py-16 text-center">
        <h1 className="mb-1 text-2xl font-semibold">Título no encontrado</h1>
        <p className="mb-3 text-sm text-ink-soft">No hemos podido cargar esta película o serie.</p>
        <Link to="/search" className="text-sm text-gem hover:underline">Volver a buscar</Link>
      </div>
    )
  }

  if (titleQuery.isLoading) {
    return <p className="page py-16 text-center text-sm text-ink-faint">Cargando…</p>
  }

  const title = titleQuery.data
  const stats = recsQuery.data

  return (
    <div className="page">
      {/* Cabecera */}
      <section className="mb-8 flex gap-5 sm:gap-7">
        <Poster url={title.posterUrl} title={title.name} size="lg" />
        <div className="min-w-0 flex-1">
          <p className="label-caps mb-1">{mediaType === 'MOVIE' ? 'Película' : 'Serie'}</p>
          <h1 className="text-3xl font-semibold leading-tight [overflow-wrap:anywhere] sm:text-4xl">
            {title.name}
            {title.releaseDate && (
              <span className="font-normal text-ink-faint"> {title.releaseDate.slice(0, 4)}</span>
            )}
          </h1>

          <div className="mt-3 flex flex-wrap items-center gap-2 text-xs text-ink-faint">
            <span>Popularidad {title.popularity.toFixed(1)}</span>
            {title.hiddenGem && <span className="chip chip-gem">◆ Joya oculta</span>}
            {title.genres?.map(g => <span key={g} className="chip">{g}</span>)}
          </div>

          <p className="mt-4 whitespace-pre-line text-[15px] [overflow-wrap:anywhere]">
            {title.overview || 'Sin sinopsis disponible.'}
          </p>

          {mediaType === 'TV' && <SeasonList seasons={title.seasons} />}
        </div>
      </section>

      {/* Valoración media de las recomendaciones del título */}
      <section className="panel mb-8 p-5">
        <p className="label-caps mb-1">Valoración media de las recomendaciones</p>
        {stats?.averageRating != null ? (
          <>
            <p>
              <span className="font-serif text-4xl font-semibold tabular-nums text-gem">
                {stats.averageRating.toFixed(1)}
              </span>
              <span className="text-ink-faint"> / 10</span>
            </p>
            <p className="mt-1 text-sm text-ink-soft">
              {stats.ratingCount} {stats.ratingCount === 1 ? 'valoración' : 'valoraciones'} en{' '}
              {stats.recommendationCount}{' '}
              {stats.recommendationCount === 1 ? 'recomendación' : 'recomendaciones'}
            </p>
          </>
        ) : (
          <p className="text-sm text-ink-soft">Todavía nadie ha valorado recomendaciones de este título.</p>
        )}
        <p className="mt-2 text-xs text-ink-faint">
          Es la media de todas las notas que han recibido las recomendaciones de este título. Mide
          cuánto han servido las recomendaciones, no la calidad de la película.
        </p>
      </section>

      <Providers data={providersQuery.data} loading={providersQuery.isLoading} />

      {/* Recomendaciones */}
      <div className="mb-3 flex items-center justify-between">
        <h2 className="label-caps">Recomendaciones · {stats?.recommendationCount ?? 0}</h2>
        {user ? (
          <button onClick={() => setWriting(w => !w)} className="btn btn-secondary !px-3 !py-1 text-xs">
            Recomendar este título
          </button>
        ) : (
          <Link to="/login" className="text-xs text-gem hover:underline">
            Inicia sesión para recomendar
          </Link>
        )}
      </div>

      {writing && (
        <div className="panel mb-4 p-4">
          <textarea
            value={text}
            onChange={e => setText(e.target.value)}
            maxLength={2000}
            rows={4}
            placeholder="¿Por qué merece la pena? (mínimo 10 caracteres)…"
            className="input resize-none"
          />
          {error && <p className="mt-2 text-xs text-danger">{error}</p>}
          <div className="mt-2 flex items-center justify-between">
            <span className="text-xs text-ink-faint">{text.length}/2000</span>
            <button
              onClick={handlePublish}
              disabled={text.trim().length < 10 || publishing}
              className="btn btn-primary !px-4 !py-1 text-xs"
            >
              {publishing ? 'Publicando…' : 'Publicar'}
            </button>
          </div>
        </div>
      )}

      {recsQuery.isLoading && (
        <p className="py-10 text-center text-sm text-ink-faint">Cargando…</p>
      )}

      {stats?.recommendations.length > 0 && (
        <div className="panel divide-y divide-line">
          {stats.recommendations.map(rec => (
            <RecommendationCard key={rec.id} rec={rec} onRated={recsQuery.refetch} />
          ))}
        </div>
      )}

      {stats?.recommendations.length === 0 && (
        <p className="py-10 text-center text-sm text-ink-soft">
          Nadie ha recomendado este título todavía. ¡Sé el primero!
        </p>
      )}
    </div>
  )
}
