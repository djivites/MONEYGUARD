import { Link } from 'react-router-dom'
import BackendStatus from '../components/BackendStatus.tsx'
import { botLink } from '../lib/bot.ts'
import { useSession } from '../lib/session.tsx'

export default function Home() {
  const { state } = useSession()
  return (
    <section className="page home">
      <div>
        <h1>See where your money goes.</h1>
        <p className="lead">
          Tell the Telegram bot what you spent, in any words. MoneyGuard sorts it into a category and shows the
          full picture here.
        </p>
        <p className="actions">
          <Link className="button" to={state.status === 'in' ? '/dashboard' : '/login'}>
            {state.status === 'in' ? 'Open your dashboard' : 'Log in'}
          </Link>
          <a className="button quiet" href={botLink()} target="_blank" rel="noreferrer">
            Open the bot
          </a>
        </p>
        <BackendStatus />
      </div>
      <figure className="chat" aria-label="Example chat with the bot">
        <p className="bubble me">auto 80, tea 20</p>
        <p className="bubble">✅ Saved ₹80 · Auto · Cab and auto</p>
        <p className="bubble">✅ Saved ₹20 · Tea · Tea and snacks</p>
        <p className="bubble me">kal 250 ka lunch swiggy se upi</p>
        <p className="bubble">✅ Saved ₹250 · Swiggy · Food delivery · UPI · yesterday</p>
      </figure>
    </section>
  )
}
