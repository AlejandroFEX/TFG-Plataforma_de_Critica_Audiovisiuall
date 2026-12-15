import { useEffect, useRef } from 'react'

/**
 * Devuelve un ref para un elemento "centinela" al final de la lista: cuando se acerca
 * a la pantalla se llama a onLoadMore. Solo observa mientras `enabled` sea true.
 */
export default function useInfiniteScroll({ enabled, onLoadMore }) {
  const sentinelRef = useRef(null)
  const callbackRef = useRef(onLoadMore)
  callbackRef.current = onLoadMore

  useEffect(() => {
    const element = sentinelRef.current
    if (!enabled || !element) return undefined
    const observer = new IntersectionObserver(
      entries => {
        if (entries[0].isIntersecting) callbackRef.current()
      },
      { rootMargin: '400px' },
    )
    observer.observe(element)
    return () => observer.disconnect()
  }, [enabled])

  return sentinelRef
}
