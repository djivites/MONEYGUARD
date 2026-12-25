import type { ReactNode } from 'react'
import { Link } from 'react-router-dom'

/** What MoneyGuard keeps, who else sees it, and how to delete it. Linked from the bot's welcome. */
export default function Privacy() {
  return (
    <section className="page">
      <article className="mx-auto max-w-3xl space-y-8 leading-relaxed">
        <header className="space-y-3">
          <h1 className="text-3xl font-semibold sm:text-4xl">Privacy</h1>
          <p className="text-soft">
            MoneyGuard is a small pilot, run for a few friends. This page says plainly what it keeps
            and who else sees your messages.
          </p>
        </header>

        <Part title="What is kept">
          <ul className="list-disc space-y-2 pl-5">
            <li>Your expenses: amount, what it was for, category, date, how you paid and any note.</li>
            <li>Friends you split with: the names you type and who owes whom.</li>
            <li>
              Your Telegram chat id, encrypted, so the bot knows it is you. Your name from Telegram, if
              it has one.
            </li>
            <li>Chats on this website, encrypted, so you can scroll back.</li>
            <li>A note of what the AI decided for each message, to find and fix mistakes.</li>
          </ul>
          <p>
            The text of a Telegram message is dropped once it has been handled. A half-finished entry
            waits at most 24 hours. Voice recordings and photos are not stored.
          </p>
        </Part>

        <Part title="Who else sees your messages">
          <ul className="list-disc space-y-2 pl-5">
            <li>
              <strong>Groq</strong> (an AI service) reads your text messages to understand them. Phone,
              card and account numbers are hidden before it sees them.
            </li>
            <li>
              <strong>Sarvam</strong> turns voice notes into text.
            </li>
            <li>
              <strong>Google Gemini</strong> reads receipt photos exactly as you send them. MoneyGuard
              uses Google&apos;s free plan, and on that plan{' '}
              <strong>Google may use what is sent to improve its products</strong>. Cover anything private
              before you take the photo, or type the amount instead.
            </li>
            <li>
              <strong>Telegram</strong> carries the chat, as with any Telegram bot.
            </li>
            <li>
              <strong>Render</strong> hosts the server and the database, in Singapore.
            </li>
          </ul>
          <p>Nothing is sold, and there are no ads or trackers. The only cookie keeps you logged in.</p>
        </Part>

        <Part title="Deleting your data">
          <p>
            Send <strong>delete my data</strong> to the bot. After you confirm, your expenses, friends,
            chats and account are erased, and your login stops working.
          </p>
        </Part>

        <Part title="Limits of the free pilot">
          <p>
            The free AI plan is shared, so each person can send about 25 messages a day that the AI
            reads. The server sleeps when nobody has used it for a while, so the first reply after a
            quiet spell can take up to a minute.
          </p>
        </Part>

        <Link to="/">Back to MoneyGuard</Link>
      </article>
    </section>
  )
}

function Part({ title, children }: { title: string; children: ReactNode }) {
  return (
    <section className="space-y-3">
      <h2 className="text-xl font-semibold">{title}</h2>
      {children}
    </section>
  )
}
