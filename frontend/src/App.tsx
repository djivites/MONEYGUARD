import { Route, Routes } from 'react-router-dom'
import Home from './pages/Home.tsx'
import NotFound from './pages/NotFound.tsx'

export default function App() {
  return (
    <div className="app">
      <header className="app-header">
        <span className="brand">MoneyGuard</span>
      </header>
      <main className="app-main">
        <Routes>
          <Route path="/" element={<Home />} />
          {/* Phase 2 adds /login and /dashboard */}
          <Route path="*" element={<NotFound />} />
        </Routes>
      </main>
    </div>
  )
}
