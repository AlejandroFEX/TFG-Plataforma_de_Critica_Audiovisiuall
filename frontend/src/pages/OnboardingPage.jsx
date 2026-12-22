import { useState } from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { Navigate, useNavigate } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import { getOnboardingTitles, savePreferences } from '../api/onboarding'
import Poster from '../components/Poster'

const MIN_RECOMMENDED = 3

/** Pantalla de bienvenida: el usuario marca películas y series que le gustan (como Netflix). */
export default function OnboardingPage() {
  const { user } = useAuth()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [chosen, setChosen] = useState({}) // clave -> título
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState(null)

  const { data: titles, isFetching, refetch } = useQuery({
    queryKey: ['onboardingTitles'],
    queryFn: () => getOnboardingTitles().then(r => r.data),
    enabled: !!user,
    staleTime: Infinity, // no cambia de sitio los carteles mientras se elige
    refetchOnWindowFocus: false,
  })

  if (!user) return <Navigate to="/login" replace />

  const keyOf = t => `${t.mediaType}-${t.tmdbId}`
  const count = Object.keys(chosen).length

  function toggle(title) {
    setChosen(current => {
      const next = { ...current }
      const key = keyOf(title)
      if (next[key]) delete next[key]
      else next[key] = title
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

  const handleContinue = () =>
    finish(
      Object.values(chosen).map(t => ({
        tmdbId: t.tmdbId,
        mediaType: t.mediaType,
        genreIds: t.genreIds,
      })),
    )

  // Los títulos elegidos se conservan al pedir otros: se muestran primero
  const shown = [
    ...Object.values(chosen),
    ...(titles ?? []).filter(t => !chosen[keyOf(t)]),
  ]

  return (
    <div className="page">
      <p className="label-caps mb-2">Bienvenido, {user.username}</p>
      <h1 className="text-3xl font-semibold">¿Qué te suele gustar?</h1>
      <p className="mb-6 mt-2 max-w-xl text-sm text-ink-soft">
        Marca las películas y series que te interesan. Con eso sabremos qué géneros te gustan y
        te sugeriremos los críticos con más Critic Points en ellos.
      </p>

      {error && <div className="alert-error mb-4">{error}</div>}

      {isFetching && shown.length === 0 && (
        <p className="py-16 text-center text-sm text-ink-faint">Cargando…</p>
      )}
      {!isFetching && shown.length === 0 && (
        <p className="py-16 text-center text-sm text-ink-soft">
          No hemos podido cargar títulos ahora mismo. Puedes omitir este paso y elegir más tarde.
        </p>
      )}

      <ul className="grid grid-cols-3 gap-3 sm:grid-cols-4 md:grid-cols-6">
        {shown.map(title => {
          const active = !!chosen[keyOf(title)]
          return (
            <li key={keyOf(title)}>
              <button
                type="button"
                onClick={() => toggle(title)}
                aria-pressed={active}
                title={title.name}
                className={`relative block w-full rounded text-left transition ${
                  active ? 'ring-2 ring-gem' : 'opacity-90 hover:opacity-100'
                }`}
              >
                <img
                  src={title.posterUrl}
                  alt={title.name}
                  loading="lazy"
                  className="aspect-[2/3] w-full rounded object-cover ring-1 ring-black/10"
                />
                {active && (
                  <span className="absolute right-1.5 top-1.5 grid h-6 w-6 place-items-center rounded-full bg-gem text-xs text-white">
                    ✓
                  </span>
                )}
                <span className="mt-1 line-clamp-2 block text-xs text-ink-soft">{title.name}</span>
              </button>
            </li>
          )
        })}
      </ul>

      <div className="sticky bottom-0 -mx-4 mt-6 flex flex-wrap items-center justify-between gap-3 border-t border-line bg-surface/95 px-4 py-3 backdrop-blur">
        <div className="text-sm text-ink-soft">
          {count} {count === 1 ? 'elegido' : 'elegidos'}
          {count < MIN_RECOMMENDED && ` · te recomendamos al menos ${MIN_RECOMMENDED}`}
        </div>
        <div className="flex items-center gap-3">
          <button
            type="button"
            onClick={() => refetch()}
            disabled={isFetching || saving}
            className="text-sm text-ink-soft hover:text-ink disabled:opacity-50"
          >
            Ver otros títulos
          </button>
          <button
            type="button"
            onClick={() => finish([])}
            disabled={saving}
            className="btn btn-secondary"
          >
            Omitir
          </button>
          <button
            type="button"
            onClick={handleContinue}
            disabled={saving || count === 0}
            className="btn btn-primary"
          >
            {saving ? 'Guardando…' : 'Continuar'}
          </button>
        </div>
      </div>
    </div>
  )
}
