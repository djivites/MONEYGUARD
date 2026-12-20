import { lazy, Suspense } from 'react'
import { Link, Navigate, Route, Routes } from 'react-router-dom'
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
            <button type="button" className="link-button" onClick={() => logout().catch(() => {})}>
              Log out
            </button>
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
