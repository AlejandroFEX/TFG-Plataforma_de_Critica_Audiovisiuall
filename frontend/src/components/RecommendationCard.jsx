import { useState } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import { invalidateRecommendationData } from '../api/invalidate'
import {
  editRecommendation,
  rateRecommendation,
  unrateRecommendation,
} from '../api/recommendations'
import Avatar from './Avatar'
import Poster from './Poster'

function formatDate(iso) {
  return new Date(iso).toLocaleDateString('es-ES', {
    day: 'numeric',
    month: 'short',
    year: 'numeric',
  })
}

/** Una recomendación como fila de lista: se coloca dentro de un contenedor con `divide-y`. */
export default function RecommendationCard({ rec, onRated }) {
  const { user } = useAuth()
  const queryClient = useQueryClient()
  const [open, setOpen] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState(null)
  const [editing, setEditing] = useState(false)
  const [draft, setDraft] = useState(rec.text)

  const isOwn = user?.id === rec.curatorId
  const titleUrl = `/title/${rec.mediaType}/${rec.tmdbId}`

  async function run(action) {
    setBusy(true)
    setError(null)
    try {
      await action()
      setOpen(false)
      await invalidateRecommendationData(queryClient)
    } catch (err) {
      setError(err.response?.data?.message || 'No se pudo completar la acción')
    } finally {
      setBusy(false)
    }
  }

  async function saveText() {
    if (draft.trim().length < 10) return
    await run(() => editRecommendation(rec.id, draft))
    setEditing(false)
  }

  const submit = (score) => run(() => rateRecommendation(rec.id, score))
  const undo = () => run(() => unrateRecommendation(rec.id))

  return (
    <article className="p-6">
      <div className="flex gap-5">
        <Link to={titleUrl} className="shrink-0" title="Ver la ficha de la película">
          <Poster url={rec.posterUrl} title={rec.titleName} />
        </Link>

        <div className="min-w-0 flex-1">
          <div className="flex flex-wrap items-center gap-x-2.5 gap-y-1">
            <h3 className="font-serif text-xl font-semibold leading-snug [overflow-wrap:anywhere]">
              <Link to={titleUrl} className="hover:text-gem">{rec.titleName}</Link>
            </h3>
            {rec.hiddenGem && <span className="chip chip-gem">◆ Joya oculta</span>}
          </div>
          <p className="mt-1 text-sm text-ink-faint">
            {rec.mediaType === 'MOVIE' ? 'Película' : 'Serie'} · Popularidad{' '}
            {rec.popularitySnapshot.toFixed(1)}
          </p>

          {editing ? (
            <div className="mt-3">
              <textarea
                value={draft}
                onChange={e => setDraft(e.target.value)}
                maxLength={2000}
                rows={5}
                aria-label="Texto de la recomendación"
                className="input resize-none"
              />
              <div className="mt-2 flex items-center justify-between">
                <span className="text-xs text-ink-faint">{draft.length}/2000</span>
                <span className="flex gap-2">
                  <button
                    type="button"
                    disabled={busy}
                    onClick={() => { setEditing(false); setDraft(rec.text) }}
                    className="btn btn-secondary !px-4 !py-1 text-xs"
                  >
                    Cancelar
                  </button>
                  <button
                    type="button"
                    disabled={busy || draft.trim().length < 10}
                    onClick={saveText}
                    className="btn btn-primary !px-4 !py-1 text-xs"
                  >
                    Guardar
                  </button>
                </span>
              </div>
            </div>
          ) : (
            <p className="mt-3 whitespace-pre-line text-base leading-relaxed [overflow-wrap:anywhere]">
              {rec.text}
            </p>
          )}

          <div className="mt-4 flex flex-wrap items-center justify-between gap-x-4 gap-y-2">
            <Link
              to={`/profile/${rec.curatorId}`}
              className="group flex min-w-0 items-center gap-2"
            >
              <Avatar src={rec.curatorAvatarUrl} name={rec.curatorUsername} size="md" />
              <span className="min-w-0 text-sm">
                <span className="block truncate font-medium group-hover:text-gem">
                  {rec.curatorUsername}
                </span>
                <span className="text-ink-faint">
                  {rec.curatorCriticPoints.toFixed(2)} CP · {formatDate(rec.createdAt)}
                </span>
              </span>
            </Link>

            <div className="flex items-center gap-3 text-sm">
              {rec.ratingCount > 0 ? (
                <span className="text-ink-soft">
                  <span className="text-star">★</span>{' '}
                  <span className="font-medium text-ink">{rec.averageRating.toFixed(1)}</span>{' '}
                  · {rec.ratingCount} {rec.ratingCount === 1 ? 'valoración' : 'valoraciones'}
                </span>
              ) : (
                <span className="text-ink-faint">Sin valoraciones</span>
              )}

              {isOwn && <span className="chip">Tu recomendación</span>}
              {isOwn && !editing && (
                <button
                  type="button"
                  onClick={() => { setDraft(rec.text); setEditing(true) }}
                  className="text-ink-soft hover:text-ink hover:underline"
                >
                  Editar
                </button>
              )}

              {!isOwn && user && (
                <button
                  onClick={() => setOpen(o => !o)}
                  className="btn btn-secondary !px-4 !py-1.5"
                >
                  {rec.myScore ? `Tu nota: ${rec.myScore}` : 'Valorar'}
                </button>
              )}

              {!user && (
                <Link to="/login" className="text-gem hover:underline">
                  Inicia sesión para valorar
                </Link>
              )}
            </div>
          </div>

          {open && (
            <div className="mt-3 flex flex-wrap items-center gap-1.5">
              <span className="label-caps mr-1">¿Cuánto te ha servido?</span>
              {[1, 2, 3, 4, 5, 6, 7, 8, 9, 10].map(n => (
                <button
                  key={n}
                  type="button"
                  disabled={busy}
                  onClick={() => submit(n)}
                  className={`h-9 w-9 rounded-lg border text-sm font-medium transition-colors disabled:opacity-50 ${
                    rec.myScore === n
                      ? 'border-ink bg-ink text-white'
                      : 'border-line text-ink-soft hover:border-ink hover:text-ink'
                  }`}
                >
                  {n}
                </button>
              ))}
              {rec.myScore && (
                <button
                  type="button"
                  disabled={busy}
                  onClick={undo}
                  className="ml-2 text-sm text-danger hover:underline disabled:opacity-50"
                >
                  Quitar mi valoración
                </button>
              )}
            </div>
          )}

          {error && <p className="mt-2 text-sm text-danger">{error}</p>}
        </div>
      </div>
    </article>
  )
}
