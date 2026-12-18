import { useCallback, useEffect, useState } from 'react'
import { ApiError } from './api.ts'

/**
 * Loads data and reloads it when `key` changes, on demand, and when the user comes back to the
 * tab (they may have logged something in chat). Old data stays visible while new data loads.
 */
export function useLoad<T>(key: string, load: (signal: AbortSignal) => Promise<T>, onSignedOut: () => void) {
  const [data, setData] = useState<T>()
  const [error, setError] = useState<string>()
  const [round, setRound] = useState(0)
  const current = `${key}|${round}`
  const [settled, setSettled] = useState<string>()
  const reload = useCallback(() => setRound((n) => n + 1), [])

  useEffect(() => {
    const controller = new AbortController()
    load(controller.signal)
      .then((result) => {
        setData(result)
        setError(undefined)
        setSettled(current)
      })
      .catch((err: unknown) => {
        if (controller.signal.aborted) return
        if (err instanceof ApiError && err.status === 401) onSignedOut()
        setError(err instanceof Error ? err.message : 'Something went wrong.')
        setSettled(current)
      })
    return () => controller.abort()
    // `current` covers `key`, which stands for everything `load` depends on.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [current])

  useEffect(() => {
    const onVisible = () => document.visibilityState === 'visible' && reload()
    document.addEventListener('visibilitychange', onVisible)
    return () => document.removeEventListener('visibilitychange', onVisible)
  }, [reload])

  return { data, error, loading: settled !== current, reload }
}
