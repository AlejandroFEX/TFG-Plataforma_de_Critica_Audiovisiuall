const SIZES = {
  sm: 'w-16',
  md: 'w-20 sm:w-28',
  lg: 'w-32 sm:w-48',
}

/** Póster con proporción 2:3; si no hay imagen, un hueco neutro. */
export default function Poster({ url, title, size = 'md' }) {
  const sizeClass = SIZES[size] ?? SIZES.md

  if (url) {
    return (
      <img
        src={url}
        alt={title}
        loading="lazy"
        className={`${sizeClass} aspect-[2/3] shrink-0 rounded-md object-cover shadow-sm ring-1 ring-black/10`}
      />
    )
  }

  return (
    <div
      className={`${sizeClass} flex aspect-[2/3] shrink-0 items-center justify-center rounded bg-line p-1 text-center text-[10px] text-ink-faint ring-1 ring-black/5`}
    >
      Sin póster
    </div>
  )
}
