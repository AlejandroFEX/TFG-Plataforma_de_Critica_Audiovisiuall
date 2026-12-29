/** Temporadas de una serie (ficha del título). No muestra nada si no hay datos. */
export default function SeasonList({ seasons }) {
  if (!seasons?.length) return null
  return (
    <section className="mt-6">
      <h2 className="mb-2 text-lg font-semibold">Temporadas</h2>
      <ul className="panel divide-y divide-line text-sm">
        {seasons.map(s => (
          <li key={s.number} className="flex items-baseline justify-between gap-4 px-4 py-2.5">
            <span className="font-medium">{s.name || `Temporada ${s.number}`}</span>
            <span className="text-ink-faint">
              {s.episodeCount} {s.episodeCount === 1 ? 'episodio' : 'episodios'}
              {s.airDate && ` · ${s.airDate.slice(0, 4)}`}
            </span>
          </li>
        ))}
      </ul>
    </section>
  )
}
