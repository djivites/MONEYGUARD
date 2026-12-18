import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react'
import { api, ApiError, type Me } from './api.ts'

type State = { status: 'checking' } | { status: 'out'; problem?: string } | { status: 'in'; me: Me }

interface Session {
  state: State
  /** Asks the server who is logged in; the login cookie itself is hidden from scripts. */
  refresh: () => Promise<void>
  logout: () => Promise<void>
  signedOut: () => void
}

const SessionContext = createContext<Session | null>(null)

export function SessionProvider({ children }: { children: ReactNode }) {
  const [state, setState] = useState<State>({ status: 'checking' })

  const refresh = useCallback(async () => {
    try {
      setState({ status: 'in', me: await api.me() })
    } catch (err) {
      const signedOut = err instanceof ApiError && err.status === 401
      setState({ status: 'out', problem: signedOut ? undefined : (err as Error).message })
    }
  }, [])

  const signedOut = useCallback(() => setState({ status: 'out' }), [])
  const logout = useCallback(async () => {
    await api.logout()
    setState({ status: 'out' })
  }, [])

  useEffect(() => void refresh(), [refresh])

  const value = useMemo(() => ({ state, refresh, logout, signedOut }), [state, refresh, logout, signedOut])
  return <SessionContext value={value}>{children}</SessionContext>
}

export function useSession(): Session {
  const session = useContext(SessionContext)
  if (!session) throw new Error('useSession needs a SessionProvider')
  return session
}
