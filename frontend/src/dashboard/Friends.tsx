import { useEffect, useRef, useState, type FormEvent } from 'react'
import { CaretDownIcon, HandshakeIcon } from '@phosphor-icons/react'
import { api, type Friend } from '../lib/api.ts'
import { botLink } from '../lib/bot.ts'
import { capitalize, dayLabel, money } from '../lib/format.ts'

/** Who owes whom. The words say which way it goes, so the color is never the only sign. */
export default function Friends({ friends, onChanged }: { friends: Friend[]; onChanged: () => void }) {
  const [settling, setSettling] = useState<Friend>()
  const owed = friends.reduce((sum, f) => sum + f.balance, 0)

  if (friends.length === 0) {
    return (
      <p className="muted">
        No one yet. Send{' '}
        <a href={botLink('lunch 1200 split with Rahul and Priya')} target="_blank" rel="noreferrer">
          “lunch 1200 split with Rahul and Priya”
        </a>{' '}
        and only your share counts as spending.
      </p>
    )
  }
  return (
    <>
      <ul className="friends">
        {friends.map((f) => {
          const way = f.balance > 0 ? 'owes-you' : f.balance < 0 ? 'you-owe' : 'even'
          return (
            <li key={f.id} className={`friend-${way}`}>
              <details>
                <summary>
                  <span className="tile friend-initial" aria-hidden="true">
                    {f.name.slice(0, 1).toUpperCase()}
                  </span>
                  <span className="friend-name">{f.name}</span>
                  <span className="friend-balance">
                    {way === 'owes-you' && `owes you ${money(f.balance)}`}
                    {way === 'you-owe' && `you owe ${money(-f.balance)}`}
                    {way === 'even' && 'all even'}
                  </span>
                  <CaretDownIcon className="friend-caret" aria-hidden="true" />
                </summary>
                <ul className="friend-lines">
                  {f.recent.map((line, i) => (
                    <li key={i}>
                      <span className="muted">{dayLabel(line.date)}</span>
                      <span>{lineText(f.name, line.what, line.kind, line.amount)}</span>
                    </li>
                  ))}
                </ul>
              </details>
              {way !== 'even' && (
                <button type="button" className="button quiet friend-settle" onClick={() => setSettling(f)}>
                  Settle{' '}
                  <span className="visually-hidden">with {f.name}</span>
                </button>
              )}
            </li>
          )
        })}
      </ul>
      {Math.abs(owed) >= 0.01 && (
        <p className="muted friends-total">
          Altogether {owed > 0 ? `you are owed ${money(owed)}` : `you owe ${money(-owed)}`}.
        </p>
      )}
      {settling && (
        <SettleDialog
          friend={settling}
          onClose={() => setSettling(undefined)}
          onDone={() => {
            setSettling(undefined)
            onChanged()
          }}
        />
      )}
    </>
  )
}

function lineText(name: string, what: string, kind: Friend['recent'][number]['kind'], amount: number): string {
  const sum = money(Math.abs(amount))
  if (kind === 'SETTLEMENT') return amount > 0 ? `You paid ${name} ${sum}` : `${name} paid you ${sum}`
  return `${capitalize(what)}: ${amount > 0 ? `${name} owes you ${sum}` : `you owe ${name} ${sum}`}`
}

function SettleDialog({ friend, onClose, onDone }: { friend: Friend; onClose: () => void; onDone: () => void }) {
  const dialog = useRef<HTMLDialogElement>(null)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string>()
  const owed = Math.abs(friend.balance)
  const theyPay = friend.balance > 0

  useEffect(() => {
    const element = dialog.current
    element?.showModal()
    return () => element?.close()
  }, [])

  async function pay(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setBusy(true)
    setError(undefined)
    try {
      await api.payFriend(friend.id, Number(new FormData(event.currentTarget).get('amount')))
      onDone()
    } catch (err) {
      setError((err as Error).message)
      setBusy(false)
    }
  }

  return (
    <dialog
      ref={dialog}
      aria-labelledby="settle-title"
      onCancel={(e) => {
        e.preventDefault()
        if (!busy) onClose()
      }}
    >
      <h2 id="settle-title" className="settle-title">
        <HandshakeIcon weight="duotone" aria-hidden="true" />
        Settle with {friend.name}
      </h2>
      <form onSubmit={(e) => void pay(e)}>
        <p className="muted">
          {theyPay ? `${friend.name} owes you ${money(owed)}.` : `You owe ${friend.name} ${money(owed)}.`} Paying back
          is not spending, so your totals stay the same.
        </p>
        <label>
          {theyPay ? `${friend.name} paid you (₹)` : `You paid ${friend.name} (₹)`}
          <input
            name="amount"
            type="number"
            inputMode="decimal"
            min="0.01"
            max={owed}
            step="0.01"
            required
            defaultValue={owed}
          />
        </label>
        {error && (
          <p className="error" role="alert">
            {error}
          </p>
        )}
        <div className="dialog-actions">
          <button className="button" disabled={busy}>
            {busy ? 'Saving…' : 'Save'}
          </button>
          <button type="button" className="button quiet" disabled={busy} onClick={onClose}>
            Cancel
          </button>
        </div>
      </form>
    </dialog>
  )
}
