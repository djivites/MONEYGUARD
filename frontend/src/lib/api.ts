const API_BASE = import.meta.env.VITE_API_BASE_URL ?? ''

export type HealthStatus = 'UP' | 'DOWN' | 'UNKNOWN'

export async function fetchHealth(signal?: AbortSignal): Promise<HealthStatus> {
  try {
    const res = await fetch(`${API_BASE}/actuator/health`, { signal })
    if (!res.ok) return 'DOWN'
    const body = (await res.json()) as { status?: string }
    return body.status === 'UP' ? 'UP' : 'DOWN'
  } catch (err) {
    if (err instanceof DOMException && err.name === 'AbortError') throw err
    return 'DOWN'
  }
}
