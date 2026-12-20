import { TelegramLogoIcon } from '@phosphor-icons/react'
import { useRef, useState, type FormEvent } from 'react'
import { Navigate } from 'react-router-dom'
import { api } from '../lib/api.ts'
import { BOT_NAME, botLink } from '../lib/bot.ts'
import { leanToPointer } from '../lib/motion.ts'
import { useSession } from '../lib/session.tsx'
import { useCoinScene } from '../scene/useCoinScene.ts'

export default function Login() {
  const { state, refresh } = useSession()
  const [code, setCode] = useState('')
  const [error, setError] = useState<string>()
  const [busy, setBusy] = useState(false)
  const canvas = useRef<HTMLCanvasElement>(null)
  const stage = useRef<HTMLDivElement>(null)
  const { scene } = useCoinScene(() => ({
    canvas: canvas.current!,
    stages: [{ slot: stage.current!, layout: 'helix' }],
  }))

  if (state.status === 'in') return <Navigate to="/dashboard" replace />

  async function submit(event: FormEvent) {
    event.preventDefault()
    setBusy(true)
    scene?.flip()
    setError(undefined)
    try {
      await api.login(code)
      await refresh()
    } catch (err) {
      setError((err as Error).message)
    } finally {
      setBusy(false)
    }
  }

  const problem = error ?? (state.status === 'out' ? state.problem : undefined)
  return (
    <section className="login">
      <canvas ref={canvas} className="scene" aria-hidden="true" />
      <div ref={stage} className="login-stage" />
      <div className="card lit" {...leanToPointer}>
        <h1>Log in</h1>
        <ol className="steps">
          <li>
            Send <strong>login</strong> to <strong>@{BOT_NAME}</strong> on Telegram.
            <a className="button quiet" href={botLink('login')} target="_blank" rel="noreferrer">
              <TelegramLogoIcon weight="fill" aria-hidden="true" />
              Open Telegram
            </a>
          </li>
          <li>Type the code it sends you. It works for 5 minutes.</li>
        </ol>
        <form onSubmit={submit}>
          <label htmlFor="code">Login code</label>
          <input
            id="code"
            className="code-input"
            value={code}
            onChange={(e) => setCode(e.target.value.toUpperCase())}
            placeholder="K7QM-2XPA"
            autoComplete="one-time-code"
            autoCapitalize="characters"
            spellCheck={false}
            maxLength={20}
            required
            aria-describedby={problem ? 'login-error' : undefined}
          />
          {problem && (
            <p id="login-error" className="error" role="alert">
              {problem}
            </p>
          )}
          <button className="button" disabled={busy}>
            {busy ? 'Logging in…' : 'Log in'}
          </button>
        </form>
      </div>
    </section>
  )
}
