import { useCallback, useEffect, useRef, useState, type FormEvent, type KeyboardEvent } from 'react'
import {
  CameraIcon,
  MicrophoneIcon,
  PaperPlaneRightIcon,
  TelegramLogoIcon,
  TrashIcon,
  XIcon,
} from '@phosphor-icons/react'
import { api, ApiError, type ChatHistory, type ChatLine } from '../lib/api.ts'
import { botLink } from '../lib/bot.ts'
import { useSession } from '../lib/session.tsx'
import { MAX_SECONDS, shrinkPhoto, useRecorder } from './media.ts'

const IDEAS = ['lunch 250', 'auto 80, tea 20', 'how much on food this month?', 'food budget 5000']

/** How often to ask for news: quickly while MoneyGuard is answering, slowly otherwise. */
const BUSY_POLL_MS = 900
const IDLE_POLL_MS = 6000

interface Props {
  onClose: () => void
  /** MoneyGuard wrote or changed something, so the totals may have changed too. */
  onActivity: () => void
}

/** The chat with MoneyGuard on the website: the same bot as on Telegram. */
export default function ChatPanel({ onClose, onActivity }: Props) {
  const { signedOut } = useSession()
  const [chat, setChat] = useState<ChatHistory>()
  const [text, setText] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string>()
  const [note, setNote] = useState<string>()
  const [poll, setPoll] = useState(0)
  const list = useRef<HTMLOListElement>(null)
  const input = useRef<HTMLTextAreaElement>(null)
  const photoInput = useRef<HTMLInputElement>(null)
  const seen = useRef<string>(undefined)
  const activity = useRef(onActivity)
  useEffect(() => {
    activity.current = onActivity
  }, [onActivity])

  const show = useCallback((next: ChatHistory) => {
    setChat(next)
    if (next.note) setNote(next.note)
    // Only MoneyGuard's lines matter: a new answer or a used button may have changed an expense.
    const bot = next.lines.filter((l) => l.fromBot).map((l) => `${l.id}:${l.text}:${l.buttons.length}`).join('|')
    if (seen.current !== undefined && seen.current !== bot) activity.current()
    seen.current = bot
  }, [])

  const fail = useCallback(
    (err: unknown) => {
      if (err instanceof ApiError && err.status === 401) signedOut()
      setError(err instanceof Error ? err.message : 'That did not work.')
    },
    [signedOut],
  )

  // Asks for news again and again while the chat is open.
  useEffect(() => {
    const controller = new AbortController()
    api
      .chat(controller.signal)
      .then(show)
      .catch((err: unknown) => !controller.signal.aborted && fail(err))
    return () => controller.abort()
  }, [poll, show, fail])

  const waiting = busy || chat?.waiting === true
  useEffect(() => {
    if (!chat) return
    const timer = setTimeout(() => setPoll((n) => n + 1), waiting ? BUSY_POLL_MS : IDLE_POLL_MS)
    return () => clearTimeout(timer)
  }, [chat, waiting])

  useEffect(() => {
    if (!note) return
    const timer = setTimeout(() => setNote(undefined), 2600)
    return () => clearTimeout(timer)
  }, [note])

  // Keeps the newest line in view.
  const lineCount = chat?.lines.length ?? 0
  useEffect(() => {
    list.current?.lastElementChild?.scrollIntoView({ block: 'end', behavior: 'smooth' })
  }, [lineCount, waiting])

  useEffect(() => {
    input.current?.focus()
    const onKey = (e: globalThis.KeyboardEvent) => e.key === 'Escape' && onClose()
    document.addEventListener('keydown', onKey)
    return () => document.removeEventListener('keydown', onKey)
  }, [onClose])

  async function run(action: () => Promise<ChatHistory>) {
    setBusy(true)
    setError(undefined)
    try {
      show(await action())
    } catch (err) {
      fail(err)
    } finally {
      setBusy(false)
    }
  }

  function say(words: string) {
    const said = words.trim()
    if (!said || busy) return
    setText('')
    void run(() => api.say(said))
  }

  function submit(e: FormEvent) {
    e.preventDefault()
    say(text)
  }

  function onKeyDown(e: KeyboardEvent<HTMLTextAreaElement>) {
    if (e.key === 'Enter' && !e.shiftKey && !e.nativeEvent.isComposing) {
      e.preventDefault()
      say(text)
    }
  }

  async function sendPhoto(file: File | undefined) {
    if (!file) return
    const caption = text.trim()
    setText('')
    await run(async () => api.sendPhoto(await shrinkPhoto(file), caption || undefined))
  }

  const recorder = useRecorder((recording, seconds) => void run(() => api.sendVoice(recording, seconds)))
  const recording = recorder.status.state === 'recording'

  return (
    <section className="chat-panel" role="dialog" aria-label="Chat with MoneyGuard">
      <header className="chat-head">
        <img src="/favicon.svg" alt="" className="chat-avatar" />
        <div>
          <h2>MoneyGuard</h2>
          <p className={waiting ? 'chat-state busy' : 'chat-state'}>{waiting ? 'Working on it…' : 'Same bot as on Telegram'}</p>
        </div>
        <button type="button" className="chat-icon-button" onClick={onClose} aria-label="Close the chat">
          <XIcon aria-hidden="true" />
        </button>
      </header>

      {note && (
        <p className="chat-note" role="status">
          {note}
        </p>
      )}

      <ol className="chat-lines" ref={list} role="log" aria-live="polite" aria-busy={waiting}>
        {chat?.lines.length === 0 && (
          <li className="chat-empty">
            <img src="/favicon.svg" alt="" />
            <p>
              <strong>Tell me what you spent.</strong>
              <br />
              Type it, say it, or send a photo of the bill.
            </p>
            <div className="chat-ideas">
              {IDEAS.map((idea) => (
                <button key={idea} type="button" onClick={() => say(idea)} disabled={busy}>
                  {idea}
                </button>
              ))}
            </div>
          </li>
        )}
        {chat?.lines.map((line) => (
          <Line key={line.id} line={line} disabled={busy} onTap={(id) => void run(() => api.tap(line.id, id))} />
        ))}
        {waiting && (
          <li className="chat-line bot">
            <span className="chat-typing" aria-label="MoneyGuard is answering">
              <i />
              <i />
              <i />
            </span>
          </li>
        )}
      </ol>

      {(error || recorder.status.state === 'failed') && (
        <p className="chat-error" role="alert">
          {error ?? (recorder.status.state === 'failed' ? recorder.status.message : '')}
        </p>
      )}

      {recording ? (
        <div className="chat-composer recording">
          <button type="button" className="chat-icon-button" onClick={recorder.cancel} aria-label="Throw the recording away">
            <TrashIcon aria-hidden="true" />
          </button>
          <span className="chat-rec-dot" aria-hidden="true" />
          <span className="chat-rec-time" aria-live="off">
            0:{String(recorder.status.state === 'recording' ? recorder.status.seconds : 0).padStart(2, '0')}
            <span className="muted"> / 0:{MAX_SECONDS}</span>
          </span>
          <span className="chat-levels" aria-hidden="true">
            {recorder.levels.map((level, i) => (
              <i key={i} style={{ transform: `scaleY(${0.15 + level * 0.85})` }} />
            ))}
          </span>
          <button type="button" className="chat-send" onClick={recorder.send} aria-label="Send the voice note">
            <PaperPlaneRightIcon weight="fill" aria-hidden="true" />
          </button>
        </div>
      ) : (
        <form className="chat-composer" onSubmit={submit}>
          <label htmlFor="chat-text" className="visually-hidden">
            Message to MoneyGuard
          </label>
          <textarea
            id="chat-text"
            ref={input}
            rows={1}
            maxLength={1000}
            value={text}
            placeholder="spent 250 on lunch"
            onChange={(e) => setText(e.target.value)}
            onKeyDown={onKeyDown}
          />
          <input
            ref={photoInput}
            type="file"
            accept="image/*"
            hidden
            onChange={(e) => {
              void sendPhoto(e.target.files?.[0])
              e.target.value = ''
            }}
          />
          <button
            type="button"
            className="chat-icon-button"
            onClick={() => photoInput.current?.click()}
            disabled={busy}
            aria-label="Send a photo of a bill or payment"
          >
            <CameraIcon aria-hidden="true" />
          </button>
          {text.trim() ? (
            <button type="submit" className="chat-send" disabled={busy} aria-label="Send">
              <PaperPlaneRightIcon weight="fill" aria-hidden="true" />
            </button>
          ) : (
            <button
              type="button"
              className="chat-send"
              onClick={() => {
                recorder.clearError()
                void recorder.start()
              }}
              disabled={busy}
              aria-label="Record a voice note"
            >
              <MicrophoneIcon weight="fill" aria-hidden="true" />
            </button>
          )}
        </form>
      )}
      <p className="chat-foot">
        <span className="chat-keys">Enter sends · Shift+Enter for a new line · </span>
        <a href={botLink()} target="_blank" rel="noreferrer">
          <TelegramLogoIcon weight="fill" aria-hidden="true" /> Telegram
        </a>
      </p>
    </section>
  )
}

function Line({ line, disabled, onTap }: { line: ChatLine; disabled: boolean; onTap: (buttonId: string) => void }) {
  return (
    <li className={line.fromBot ? 'chat-line bot' : 'chat-line me'}>
      <p className="chat-bubble">{line.text}</p>
      {line.buttons.length > 0 && (
        <div className="chat-buttons">
          {line.buttons.map((row, i) => (
            <div key={i}>
              {row.map((b) => (
                <button key={b.id} type="button" onClick={() => onTap(b.id)} disabled={disabled}>
                  {b.title}
                </button>
              ))}
            </div>
          ))}
        </div>
      )}
    </li>
  )
}
