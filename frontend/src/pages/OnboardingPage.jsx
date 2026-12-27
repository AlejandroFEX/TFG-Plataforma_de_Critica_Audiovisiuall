import { useState } from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { Navigate, useNavigate } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import { getOnboardingTitles, savePreferences } from '../api/onboarding'

const PAGE_SIZE = 10 // títulos por pantalla
const PAGES = 3 // pantallas
const MAX_PER_PAGE = 3 // máximo que se puede elegir en cada pantalla

/**
 * Bienvenida: 3 pantallas de 10 películas/series; en cada una se eligen hasta 3.
 * Al terminar se guardan los géneros de lo elegido.
 */
export default function OnboardingPage() {
  const { user } = useAuth()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [step, setStep] = useState(0)
  const [chosen, setChosen] = useState({}) // clave -> título
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState(null)

  const { data: titles, isFetching } = useQuery({
    queryKey: ['onboardingTitles'],
    queryFn: () => getOnboardingTitles().then(r => r.data),
    enabled: !!user,
    staleTime: Infinity, // las tres pantallas salen de la misma tanda
    refetchOnWindowFocus: false,
  })

  if (!user) return <Navigate to="/login" replace />

  const keyOf = t => `${t.mediaType}-${t.tmdbId}`
  const all = titles ?? []
  const pages = Math.min(PAGES, Math.max(1, Math.ceil(all.length / PAGE_SIZE)))
  const current = all.slice(step * PAGE_SIZE, (step + 1) * PAGE_SIZE)
  const chosenHere = current.filter(t => chosen[keyOf(t)]).length
  const total = Object.keys(chosen).length
  const isLast = step >= pages - 1

  function toggle(title) {
    const key = keyOf(title)
    setChosen(prev => {
      const next = { ...prev }
      if (next[key]) {
        delete next[key]
      } else if (chosenHere < MAX_PER_PAGE) {
        next[key] = title
      }
      return next
    })
  }

  async function finish(selections) {
    setSaving(true)
    setError(null)
    try {
      await savePreferences(selections)
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: ['preferences'] }),
        queryClient.invalidateQueries({ queryKey: ['suggestedCritics'] }),
      ])
      navigate('/feed')
    } catch (err) {
      setError(err.response?.data?.message || 'No se han podido guardar tus gustos')
      setSaving(false)
    }
  }

  const finishWithChoices = () =>
    finish(
      Object.values(chosen).map(t => ({
        tmdbId: t.tmdbId,
        mediaType: t.mediaType,
        genreIds: t.genreIds,
      })),
    )

  return (
    <div className="page-wide">
      <p className="label-caps mb-2">Bienvenido, {user.username}</p>
      <h1 className="text-4xl font-semibold">¿Qué te suele gustar?</h1>
      <p className="mt-3 max-w-2xl text-lg text-ink-soft">
        Elige hasta {MAX_PER_PAGE} títulos de cada pantalla. Con sus géneros te sugeriremos los
        críticos con más Critic Points en ellos.
      </p>

      {/* Progreso */}
      <div className="mb-6 mt-6 flex items-center gap-3">
        {Array.from({ length: pages }).map((_, i) => (
          <div
            key={i}
            className={`h-1.5 flex-1 rounded-full ${i <= step ? 'bg-gem' : 'bg-line'}`}
          />
        ))}
        <span className="shrink-0 text-sm text-ink-faint">
          Pantalla {step + 1} de {pages}
        </span>
      </div>

      {error && <div className="alert-error mb-4">{error}</div>}

      {isFetching && all.length === 0 && (
        <p className="py-20 text-center text-ink-faint">Cargando…</p>
      )}
      {!isFetching && all.length === 0 && (
        <p className="py-20 text-center text-ink-soft">
          No hemos podido cargar títulos ahora mismo. Puedes omitir este paso y elegir más tarde.
        </p>
      )}

      <ul className="grid grid-cols-2 gap-5 sm:grid-cols-3 md:grid-cols-5">
        {current.map(title => {
          const active = !!chosen[keyOf(title)]
          const blocked = !active && chosenHere >= MAX_PER_PAGE
          return (
            <li key={keyOf(title)}>
              <button
                type="button"
                onClick={() => toggle(title)}
                aria-pressed={active}
                title={title.name}
                className={`group relative block w-full text-left transition ${
                  blocked ? 'opacity-40' : ''
                }`}
              >
                <span
                  className={`block overflow-hidden rounded-xl transition ${
                    active
                      ? 'ring-4 ring-gem'
                      : 'ring-1 ring-black/10 group-hover:-translate-y-0.5 group-hover:shadow-lg'
                  }`}
                >
                  <img
                    src={title.posterUrl}
                    alt={title.name}
                    loading="lazy"
                    className="aspect-[2/3] w-full object-cover"
                  />
                </span>
                {active && (
                  <span className="absolute right-2 top-2 grid h-8 w-8 place-items-center rounded-full bg-gem text-base text-white shadow">
                    ✓
                  </span>
                )}
                <span className="mt-2 line-clamp-2 block text-[15px] font-medium">{title.name}</span>
                <span className="block text-sm text-ink-faint">
                  {title.mediaType === 'TV' ? 'Serie' : 'Película'}
                  {title.releaseDate && ` · ${title.releaseDate.slice(0, 4)}`}
                </span>
              </button>
            </li>
          )
        })}
      </ul>

      <div className="sticky bottom-0 -mx-5 mt-8 flex flex-wrap items-center justify-between gap-3 border-t border-line bg-paper/95 px-5 py-4 backdrop-blur">
        <p className="text-base text-ink-soft">
          <span className="font-semibold text-ink">{chosenHere}</span> de {MAX_PER_PAGE} en esta
          pantalla · {total} en total
        </p>
        <div className="flex items-center gap-3">
          <button
            type="button"
            onClick={() => finish([])}
            disabled={saving}
            className="text-[15px] text-ink-soft hover:text-ink disabled:opacity-50"
          >
            Omitir
          </button>
          {step > 0 && (
            <button
              type="button"
              onClick={() => setStep(step - 1)}
              disabled={saving}
              className="btn btn-secondary"
            >
              Atrás
            </button>
          )}
          {isLast ? (
            <button
              type="button"
              onClick={finishWithChoices}
              disabled={saving || total === 0}
              className="btn btn-primary"
            >
              {saving ? 'Guardando…' : 'Terminar'}
            </button>
          ) : (
            <button type="button" onClick={() => setStep(step + 1)} className="btn btn-primary">
              Siguiente
            </button>
          )}
        </div>
      </div>
    </div>
  )
}
