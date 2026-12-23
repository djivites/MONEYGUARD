import { lazy, Suspense, useCallback, useState } from 'react'
import { ChatCircleDotsIcon } from '@phosphor-icons/react'
import { createPortal } from 'react-dom'
import { useSearchParams } from 'react-router-dom'
import FlipCoin from '../components/FlipCoin.tsx'
import { api, type Me } from '../lib/api.ts'
import { botLink } from '../lib/bot.ts'
import { addMonths, dayLabel, money, monthEnd, monthLabel } from '../lib/format.ts'
import { leanToPointer, useCountUp } from '../lib/motion.ts'
import { useSession } from '../lib/session.tsx'
import { useLoad } from '../lib/useLoad.ts'
import Budgets from './Budgets.tsx'
import CategoryBars from './CategoryBars.tsx'
import ExpenseList from './ExpenseList.tsx'
import Friends from './Friends.tsx'
import TrendChart from './TrendChart.tsx'

const ChatPanel = lazy(() => import('../chat/ChatPanel.tsx'))

export default function Dashboard({ me }: { me: Me }) {
  const { signedOut } = useSession()
  const [params, setParams] = useSearchParams()
  const thisMonth = me.today.slice(0, 7)
  const asked = params.get('month') ?? ''
  const month = /^\d{4}-(0[1-9]|1[0-2])$/.test(asked) && asked <= thisMonth ? asked : thisMonth
  const category = params.get('category') ?? ''

  const summary = useLoad(month, (signal) => api.summary(month, signal), signedOut)
  const data = summary.data
  const total = useCountUp(data?.total ?? 0)
  const budgets = useLoad('budgets', api.budgets, signedOut)
  const friends = useLoad('friends', api.friends, signedOut)
  const [version, setVersion] = useState(0)
  const chatOpen = params.get('chat') === '1'
  const { reload: reloadSummary } = summary
  const { reload: reloadBudgets } = budgets
  const { reload: reloadFriends } = friends
  const refresh = useCallback(() => {
    reloadSummary()
    reloadBudgets()
    reloadFriends()
    setVersion((v) => v + 1)
  }, [reloadSummary, reloadBudgets, reloadFriends])

  function update(changes: Record<string, string>) {
    setParams((old) => {
      const next = new URLSearchParams(old)
      for (const [key, value] of Object.entries(changes)) {
        if (value) next.set(key, value)
        else next.delete(key)
      }
      return next
    })
  }
  const showMonth = (to: string) => update({ month: to === thisMonth ? '' : to })
  const closeChat = useCallback(() => {
    setParams((old) => {
      const next = new URLSearchParams(old)
      next.delete('chat')
      return next
    })
    // Back to where the user was, so keyboard users don't lose their place.
    requestAnimationFrame(() => document.getElementById('chat-launcher')?.focus())
  }, [setParams])

  return (
    <div className="dashboard">
      <div className="inner">
        <section className="overview" aria-label="The month at a glance">
          <div className="card lit" {...leanToPointer}>
            <nav className="month-nav" aria-label="Month">
              <button type="button" onClick={() => showMonth(addMonths(month, -1))} aria-label="Previous month">
                ‹
              </button>
              <h1>{monthLabel(month)}</h1>
              <button
                type="button"
                onClick={() => showMonth(addMonths(month, 1))}
                disabled={month === thisMonth}
                aria-label="Next month"
              >
                ›
              </button>
            </nav>
            {!data && !summary.error && <div className="skeleton total-space" />}
            {data && (
              <div aria-busy={summary.loading}>
                <div className="total-row">
                  <p className="total">{money(total)}</p>
                  <FlipCoin value={data.total} />
                </div>
                <p className="muted">{comparison(data.total, data.previousTotal, data.previousThrough, data.month === thisMonth)}</p>
                {data.otherCurrencies.length > 0 && (
                  <p>Not included: {data.otherCurrencies.map((c) => money(c.total, c.currency)).join(', ')}</p>
                )}
                {data.count > 0 && (
                  <dl className="figures">
                    <div>
                      <dt>Expenses</dt>
                      <dd>{data.count}</dd>
                    </div>
                    <div>
                      <dt>A day, on average</dt>
                      <dd>{money(Math.round(data.total / days(data.month, me.today)))}</dd>
                    </div>
                    <div>
                      <dt>Most spent on</dt>
                      <dd>{data.categories[0]?.name ?? 'No category'}</dd>
                    </div>
                  </dl>
                )}
              </div>
            )}
            {summary.error && (
              <p role="alert">
                {summary.error}{' '}
                <button type="button" className="link-button" onClick={summary.reload}>
                  Try again
                </button>
              </p>
            )}
          </div>
          {!data && !summary.error && (
            <div className="card" role="status">
              <span className="visually-hidden">Loading your month…</span>
              <div className="skeleton chart" />
            </div>
          )}
          {data && <TrendChart trend={data.trend} selected={month} onSelect={showMonth} />}
        </section>

        <div className="side">
          {month === thisMonth && budgets.data && (
            <section className="card lit" aria-labelledby="budgets" {...leanToPointer}>
              <h2 id="budgets">Budgets this month</h2>
              {budgets.data.length > 0 ? (
                <Budgets budgets={budgets.data} />
              ) : (
                <p className="muted">
                  None yet. Send{' '}
                  <a href={botLink('food budget 5000')} target="_blank" rel="noreferrer">
                    “food budget 5000” to the bot
                  </a>{' '}
                  and it will warn you before you overspend.
                </p>
              )}
            </section>
          )}
          {friends.data && (
            <section className="card lit" aria-labelledby="friends" {...leanToPointer}>
              <h2 id="friends">Friends</h2>
              <Friends friends={friends.data} onChanged={friends.reload} />
            </section>
          )}
          <section className="card lit" aria-labelledby="by-category" {...leanToPointer}>
            <h2 id="by-category">By category</h2>
            {data && data.categories.length > 0 && (
              <CategoryBars
                categories={data.categories}
                total={data.total}
                selected={category}
                onSelect={(id) => update({ category: id === category ? '' : id })}
              />
            )}
            {data && data.categories.length === 0 && (
              <p className="muted">
                Nothing logged in {monthLabel(month)}.{' '}
                {month === thisMonth && (
                  <>
                    Send{' '}
                    <a href={botLink('lunch 250')} target="_blank" rel="noreferrer">
                      “lunch 250” to the bot
                    </a>{' '}
                    and it will show up here.
                  </>
                )}
              </p>
            )}
          </section>
        </div>
        <ExpenseList
          month={month}
          today={me.today}
          category={category}
          search={params.get('q') ?? ''}
          version={version}
          onFilter={update}
          onChanged={() => {
            summary.reload()
            budgets.reload()
            // Deleting a shared expense also removes what friends owed for it.
            friends.reload()
          }}
        />
      </div>
      {/* Outside the dashboard's own layer, so the chat can cover the site header on phones. */}
      {createPortal(
        chatOpen ? (
          <Suspense fallback={null}>
            <ChatPanel onClose={closeChat} onActivity={refresh} />
          </Suspense>
        ) : (
          <button id="chat-launcher" type="button" className="chat-launcher" onClick={() => update({ chat: '1' })}>
            <ChatCircleDotsIcon weight="fill" aria-hidden="true" />
            <span>Chat</span>
          </button>
        ),
        document.body,
      )}
    </div>
  )
}

/** Days to average over: the whole month, or up to today while it is still running. */
function days(month: string, today: string): number {
  return Number((today.startsWith(month) ? today : monthEnd(month)).slice(8))
}

function comparison(total: number, previous: number, through: string, running: boolean): string {
  const before = running ? `by ${dayLabel(through)}` : `in ${monthLabel(through.slice(0, 7))}`
  if (previous === 0) return `You had spent nothing ${before}.`
  const difference = Math.round((total - previous) * 100) / 100
  if (difference === 0) return `The same as you had spent ${before}.`
  return `${money(Math.abs(difference))} ${difference > 0 ? 'more' : 'less'} than you had spent ${before}.`
}
