import { lazy, Suspense } from 'react'
import { TelegramLogoIcon } from '@phosphor-icons/react'
import { Link, Navigate, Route, Routes } from 'react-router-dom'
import { botLink } from './lib/bot.ts'
import { useSession } from './lib/session.tsx'
import Home from './pages/Home.tsx'
import Login from './pages/Login.tsx'
import NotFound from './pages/NotFound.tsx'

// Loaded only after login, since it brings the chart library with it.
const Dashboard = lazy(() => import('./dashboard/Dashboard.tsx'))

export default function App() {
  const { state, logout } = useSession()
  const loggedIn = state.status === 'in'

  return (
    <>
      <header className="app-header">
        <div className="inner">
          <Link className="brand" to={loggedIn ? '/dashboard' : '/'}>
            <img src="/favicon.svg" alt="" />
            MoneyGuard
          </Link>
          {loggedIn && (
            <nav className="header-actions" aria-label="Account">
              <a className="button" href={botLink()} target="_blank" rel="noreferrer" aria-label="Log an expense">
                <TelegramLogoIcon weight="fill" aria-hidden="true" />
                <span>
                  Log<span className="wide-only"> an expense</span>
                </span>
              </a>
              <button type="button" className="link-button" onClick={() => logout().catch(() => {})}>
                Log out
              </button>
            </nav>
          )}
          {state.status === 'out' && <Link to="/login">Log in</Link>}
        </div>
      </header>
      <main>
        <Suspense fallback={<p className="page">Loading…</p>}>
          <Routes>
            <Route path="/" element={<Home />} />
            <Route path="/login" element={<Login />} />
            <Route
              path="/dashboard"
              element={
                state.status === 'in' ? (
                  <Dashboard me={state.me} />
                ) : state.status === 'out' ? (
                  <Navigate to="/login" replace />
                ) : (
                  <p className="page">Loading…</p>
                )
              }
            />
            <Route path="*" element={<NotFound />} />
          </Routes>
        </Suspense>
      </main>
    </>
  )
}
