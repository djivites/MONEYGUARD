import { useEffect, useRef, useState, type PointerEvent } from 'react'

/** False when the person asked their device for less motion. */
export const motionAllowed = () => window.matchMedia?.('(prefers-reduced-motion: no-preference)').matches ?? false

/** Counts to a new value instead of jumping; the first time it starts from zero. */
export function useCountUp(value: number, seconds = 1.1): number {
  const [shown, setShown] = useState(() => (motionAllowed() ? 0 : value))
  const latest = useRef(shown)

  useEffect(() => {
    const start = latest.current
    let frame = 0
    let began: number | undefined
    const tick = (now: number) => {
      began ??= now
      const done = motionAllowed() ? Math.min(1, (now - began) / (seconds * 1000)) : 1
      // Whole rupees on the way, the exact amount at the end.
      latest.current = done === 1 ? value : Math.round(start + (value - start) * (1 - (1 - done) ** 4))
      setShown(latest.current)
      if (done < 1) frame = requestAnimationFrame(tick)
    }
    if (start !== value) frame = requestAnimationFrame(tick)
    return () => cancelAnimationFrame(frame)
  }, [value, seconds])

  return shown
}

/** Turns true once the element has scrolled into view, and stays true. */
export function useSeen<T extends Element>() {
  const element = useRef<T>(null)
  const [seen, setSeen] = useState(() => !('IntersectionObserver' in window) || !motionAllowed())

  useEffect(() => {
    if (seen || !element.current) return
    const watcher = new IntersectionObserver(([entry]) => entry.isIntersecting && setSeen(true), {
      rootMargin: '0px 0px -12% 0px',
    })
    watcher.observe(element.current)
    return () => watcher.disconnect()
  }, [seen])

  return [element, seen] as const
}

/** Lets a `.lit` card lean towards the mouse and catch the light; the looks are in index.css. */
export const leanToPointer = {
  onPointerMove(e: PointerEvent<HTMLElement>) {
    if (e.pointerType !== 'mouse' || !motionAllowed()) return
    const card = e.currentTarget
    const box = card.getBoundingClientRect()
    const x = (e.clientX - box.left) / box.width
    const y = (e.clientY - box.top) / box.height
    card.style.setProperty('--x', `${x * 100}%`)
    card.style.setProperty('--y', `${y * 100}%`)
    card.style.setProperty('--lean-x', String(0.5 - y))
    card.style.setProperty('--lean-y', String(x - 0.5))
  },
  onPointerLeave(e: PointerEvent<HTMLElement>) {
    e.currentTarget.style.setProperty('--lean-x', '0')
    e.currentTarget.style.setProperty('--lean-y', '0')
  },
}
