import { useEffect, useState } from 'react'
import { fetchHealth, type HealthStatus } from '../lib/api.ts'

const LABELS: Record<HealthStatus, string> = {
  UP: 'Backend is up',
  DOWN: 'Backend is unreachable',
  UNKNOWN: 'Checking backend…',
}

export default function BackendStatus() {
  const [status, setStatus] = useState<HealthStatus>('UNKNOWN')

  useEffect(() => {
    const controller = new AbortController()
    fetchHealth(controller.signal)
      .then(setStatus)
      .catch(() => {})
    return () => controller.abort()
  }, [])

  return (
    <p className={`status status-${status.toLowerCase()}`} role="status">
      <span className="dot" aria-hidden="true" />
      {LABELS[status]}
    </p>
  )
}
