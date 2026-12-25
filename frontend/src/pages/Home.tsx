import { CameraIcon, ChatTextIcon, MicrophoneIcon, TelegramLogoIcon } from '@phosphor-icons/react'
import { useEffect, useRef, useState, type ReactNode } from 'react'
import { Link } from 'react-router-dom'
import BackendStatus from '../components/BackendStatus.tsx'
import CategoryIcon from '../components/CategoryIcon.tsx'
import Budgets from '../dashboard/Budgets.tsx'
import CategoryBars from '../dashboard/CategoryBars.tsx'
import { BOT_NAME, botLink } from '../lib/bot.ts'
import { money } from '../lib/format.ts'
import { leanToPointer, motionAllowed, useCountUp, useSeen } from '../lib/motion.ts'
import { useSession } from '../lib/session.tsx'
import { useCoinScene } from '../scene/useCoinScene.ts'

/** A made-up month, shown around the coin. Positions are in scene units; the coin has radius 1.15. */
const SAMPLE: { name: string; amount: number; example: string; at: [number, number, number] }[] = [
  { name: 'Housing', amount: 12000, example: 'Rent', at: [-1.55, 1.95, -0.5] },
  { name: 'Food', amount: 6420, example: 'Groceries, Swiggy, chai', at: [0.45, 2.35, 0.3] },
  { name: 'Travel', amount: 4300, example: 'Flights and trains', at: [2.15, 1.35, -0.6] },
  { name: 'Shopping', amount: 3900, example: 'Clothing, electronics', at: [2.45, -0.45, 0.5] },
  { name: 'Bills', amount: 2650, example: 'Mobile, electricity', at: [1.35, -2.0, -0.3] },
  { name: 'Transport', amount: 2180, example: 'Auto, metro, petrol', at: [-0.55, -2.3, 0.5] },
  { name: 'Entertainment', amount: 900, example: 'Movies and events', at: [-2.1, -1.4, -0.4] },
  { name: 'Health', amount: 640, example: 'Medicines, doctor', at: [-2.5, 0.4, 0.4] },
]
const SAMPLE_TOTAL = SAMPLE.reduce((sum, s) => sum + s.amount, 0)

const FACTS = [
  ['3 ways', 'to log: type, speak or send a photo'],
  ['100 of 101', 'test messages read correctly'],
  ['12 categories', 'sorted for you, fixed in one tap'],
  ['No password', 'log in with a code from the bot'],
]

/** The budgets that go with the example month. */
const SAMPLE_BUDGETS = [
  { name: 'Total', limit: 40000, spent: SAMPLE_TOTAL },
  { name: 'Food', limit: 9000, spent: 6420 },
  { name: 'Shopping', limit: 3500, spent: 3900 },
]

/** Three ways to log, played in the hero. `node` is the category that lights up around the coin. */
const WAYS = [
  {
    label: 'Type',
    Icon: ChatTextIcon,
    text: 'English, Hindi or Hinglish, several expenses at once.',
    sent: 'kal 250 ka lunch swiggy se upi',
    reply: '✅ Saved ₹250 · Swiggy · Food delivery · UPI · yesterday',
    asks: false,
    node: 'Food',
    amount: 250,
  },
  {
    label: 'Speak',
    Icon: MicrophoneIcon,
    text: 'Send a voice note. Nothing is saved until you tap Save.',
    sent: 'Voice note, 0:04',
    reply: '🎤 “auto ke 80 rupaye”\nSave ₹80 · Auto · Cab and auto?',
    asks: true,
    node: 'Transport',
    amount: 80,
  },
  {
    label: 'Photo',
    Icon: CameraIcon,
    text: 'A bill or a UPI screenshot. It finds the total, shop and date.',
    sent: 'Photo of a bill',
    reply: '🧾 From your photo:\nSave ₹1,899 · Myntra · Clothing · CARD?',
    asks: true,
    node: 'Shopping',
    amount: 1899,
  },
]

const primary =
  'shine inline-flex min-h-12 items-center justify-center rounded-full bg-accent px-7 font-semibold text-ink no-underline shadow-[0_0_36px_-4px_var(--color-accent)] transition hover:bg-white hover:shadow-[0_0_48px_0_var(--color-accent)]'
const ghost =
  'inline-flex min-h-12 items-center justify-center rounded-full border border-white/20 bg-white/5 px-7 font-semibold text-white no-underline backdrop-blur-md transition hover:border-white/40 hover:bg-white/10'
const glass = 'rounded-3xl border border-white/10 bg-[#0f1514]/60 backdrop-blur-md'

export default function Home() {
  const { state } = useSession()
  const [active, setActive] = useState<number>()
  const canvas = useRef<HTMLCanvasElement>(null)
  const layer = useRef<HTMLDivElement>(null)
  const orbit = useRef<HTMLDivElement>(null)
  const stacks = useRef<HTMLDivElement>(null)
  const helix = useRef<HTMLDivElement>(null)
  const shield = useRef<HTMLDivElement>(null)
  const labels = useRef<(HTMLButtonElement | null)[]>([])
  const story = useStory()
  const way = WAYS[story.at]
  const lit = story.replied ? SAMPLE.findIndex((s) => s.name === way.node) : undefined
  const { picture, scene } = useCoinScene(() => ({
    canvas: canvas.current!,
    stages: [
      { slot: orbit.current!, layout: 'orbit' },
      { slot: stacks.current!, layout: 'stacks' },
      { slot: helix.current!, layout: 'helix' },
      { slot: shield.current!, layout: 'shield' },
    ],
    nodes: SAMPLE,
    labels: labels.current,
    layer: layer.current,
  }))
  useEffect(() => scene?.highlight(active ?? lit), [scene, active, lit])
  useEffect(() => {
    if (lit !== undefined) scene?.flip() // the bot has answered: the coin spins
  }, [scene, lit])
  const [category, setCategory] = useState('')
  const loggedIn = state.status === 'in'

  const actions = (
    <div className="flex flex-wrap gap-3">
      <a className={primary} href={botLink()} target="_blank" rel="noreferrer">
        <TelegramLogoIcon className="mr-2 text-xl" weight="fill" aria-hidden="true" />
        Open the bot
      </a>
      <Link className={ghost} to={loggedIn ? '/dashboard' : '/login'}>
        {loggedIn ? 'Open your dashboard' : 'Log in'}
      </Link>
    </div>
  )

  return (
    <>
      {/* One 3D scene behind the whole page. It changes shape as the sections scroll by. */}
      <canvas ref={canvas} className="scene" aria-hidden="true" />

      <section className="relative -mt-16 flex min-h-svh flex-col pt-16">
        <div className="relative mx-auto grid w-full max-w-[1320px] flex-1 items-center gap-x-8 px-5 sm:px-8 lg:grid-cols-[45fr_55fr]">
          <div className="pt-10 lg:py-10">
            <h1 className="text-5xl font-bold tracking-tight text-white sm:text-6xl xl:text-7xl">
              {['See ', 'where ', 'your ', 'money ', 'goes.'].map((word, i) => (
                <span key={word} className="rise" style={{ animationDelay: `${i * 90}ms` }}>
                  {word}
                </span>
              ))}
            </h1>
            <p className="mt-6 mb-8 max-w-[34rem] text-lg text-soft">
              Tell the Telegram bot what you spent, the way you would tell a friend. It sorts every rupee and warns you
              before a budget runs out.
            </p>
            {actions}
          </div>
          <div className="pb-8 lg:pt-4">
            <div ref={orbit} onClick={() => scene?.flip()} className="relative h-[min(96vw,25rem)] lg:h-[clamp(22rem,54svh,38rem)]">
              {picture === 'failed' && (
                <img src="/favicon.svg" alt="" className="absolute inset-0 m-auto size-2/5 drop-shadow-2xl" />
              )}
            </div>

            <div className={`${glass} relative mx-auto mt-4 max-w-[34rem] p-4`}>
              <div className="flex flex-wrap gap-2" role="group" aria-label="Ways to log an expense">
                {WAYS.map(({ label, Icon }, i) => (
                  <button
                    key={label}
                    type="button"
                    aria-pressed={i === story.at}
                    onClick={() => story.choose(i)}
                    className={`inline-flex min-h-11 items-center gap-2 rounded-full px-4 font-medium transition-colors ${i === story.at ? 'bg-white text-ink' : 'bg-white/5 text-white hover:bg-white/15'}`}
                  >
                    <Icon className="text-lg" weight="fill" aria-hidden="true" />
                    {label}
                  </button>
                ))}
              </div>
              <p className="mt-3 text-sm text-soft">{way.text}</p>
              <div className="mt-3 flex min-h-[11.5rem] flex-col gap-2 sm:min-h-[10rem]">
                <Bubble key={way.label} mine>
                  {way.label !== 'Type' && <way.Icon className="mr-1.5 inline text-lg" weight="fill" aria-hidden="true" />}
                  {way.sent}
                </Bubble>
                <div className={`flex flex-col gap-1.5 transition duration-300 ${story.replied ? '' : 'invisible translate-y-1 opacity-0'}`}>
                  <Bubble>{way.reply}</Bubble>
                  {way.asks && (
                    <span className="flex gap-1.5 text-center text-sm text-white" aria-hidden="true">
                      {['✅ Save', '✏️ Amount', '❌ Cancel'].map((key) => (
                        <span key={key} className="rounded-lg bg-white/10 px-3 py-1.5">
                          {key}
                        </span>
                      ))}
                    </span>
                  )}
                </div>
              </div>
            </div>
          </div>
        </div>

        {/* One button per 3D node. The scene moves them, so they also work with a keyboard. */}
        <div
          ref={layer}
          className="group pointer-events-none invisible fixed inset-0 z-10 h-lvh opacity-0"
          role="group"
          aria-label="Example month by category"
          onKeyDown={(e) => e.key === 'Escape' && setActive(undefined)}
        >
          {SAMPLE.map((s, i) => (
            <button
              key={s.name}
              ref={(element) => {
                labels.current[i] = element
              }}
              type="button"
              className={`pointer-events-auto absolute top-0 left-0 size-16 rounded-full border-0 bg-transparent ${i === active ? 'z-20' : 'z-10'}`}
              aria-expanded={i === active}
              onMouseEnter={() => setActive(i)}
              onMouseLeave={() => setActive(undefined)}
              onFocus={() => setActive(i)}
              onBlur={() => setActive(undefined)}
              onClick={() => setActive(i)}
            >
              <CategoryIcon
                name={s.name}
                className={`absolute inset-0 m-auto size-4 lg:size-5 ${i === (active ?? lit) ? 'text-ink' : 'text-white'}`}
              />
              <span
                className={`absolute top-full left-1/2 -translate-x-1/2 -translate-y-1.5 text-sm font-medium whitespace-nowrap group-data-[layout=stacks]:hidden [text-shadow:0_1px_6px_#09090b] lg:translate-y-0 ${i === lit ? 'text-[#f2bd4a]' : 'text-white'}`}
              >
                {s.name}
                {i === lit && ` +${money(way.amount)}`}
              </span>
              {i === active && (
                <span className="absolute bottom-full left-1/2 w-48 translate-x-[calc(-50%+var(--shift,0px))] rounded-2xl border border-white/15 bg-[#101716]/90 p-3 text-left text-sm text-soft shadow-2xl backdrop-blur-md">
                  <strong className="block text-xl text-white">{money(s.amount)}</strong>
                  {Math.round((s.amount / SAMPLE_TOTAL) * 100)}% of an example month
                  <span className="block">{s.example}</span>
                </span>
              )}
            </button>
          ))}
        </div>

        <div className="relative mx-auto w-full max-w-[1320px] px-5 pb-6 sm:px-8">
          <dl className={`${glass} m-0 grid grid-cols-2 gap-x-6 gap-y-4 p-5 sm:px-8 lg:grid-cols-4`}>
            {FACTS.map(([value, label]) => (
              <div key={value} className="flex flex-col-reverse justify-end">
                <dt className="text-sm text-soft">{label}</dt>
                <dd className="m-0 text-xl font-semibold text-white sm:text-2xl">{value}</dd>
              </div>
            ))}
          </dl>
        </div>
      </section>

      <section className="mx-auto max-w-[1320px] px-5 py-20 sm:px-8 lg:py-28">
        <div className="grid items-center gap-x-8 lg:grid-cols-[45fr_55fr]">
          <Reveal>
            <h2 className="text-3xl font-bold tracking-tight text-white sm:text-5xl">
              Every message lands on your dashboard.
            </h2>
            <p className="mt-4 max-w-[34rem] text-lg text-soft">
              Every rupee joins its pile, so you can see at a glance which one is growing. This is an example month; hover
              over or tap a stack to see its amount.
            </p>
          </Reveal>
          <div ref={stacks} className="h-[min(100vw,26rem)] lg:h-[min(80svh,40rem)]" />
        </div>
        <Reveal className="unfold mt-10 grid items-start gap-5 lg:grid-cols-[8fr_7fr]">
          <article className={`${glass} lit p-6 sm:p-8`} {...leanToPointer}>
            <h3 className="mb-5 flex flex-wrap items-baseline justify-between gap-x-4 text-xl font-semibold text-white">
              Where it went <Total />
            </h3>
            <CategoryBars
              categories={SAMPLE.slice(0, 6).map((s, i) => ({ id: i + 1, name: s.name, total: s.amount, count: 1 }))}
              total={SAMPLE_TOTAL}
              selected={category}
              onSelect={(id) => setCategory(id === category ? '' : id)}
            />
          </article>
          <article className={`${glass} lit p-6 sm:p-8`} {...leanToPointer}>
            <h3 className="mb-6 text-xl font-semibold text-white">Budgets this month</h3>
            <Budgets budgets={SAMPLE_BUDGETS} />
            <p className="mt-6 border-t border-white/10 pt-5 text-soft">
              Set them in the chat, like “food budget 9000”. The bot warns you at 80%, and on every expense once you are
              over.
            </p>
          </article>
        </Reveal>
      </section>

      <section className="overflow-x-clip border-y border-white/10 bg-[linear-gradient(90deg,#0b2f2dcc,#0a151400_70%)]">
        <div className="mx-auto grid max-w-[1320px] items-center gap-10 px-5 py-20 sm:px-8 lg:grid-cols-2 lg:gap-20 lg:py-28">
          <Reveal>
            <h2 className="text-3xl font-bold tracking-tight text-white sm:text-5xl">Then ask it anything.</h2>
            <ul className="mt-8 grid list-none gap-6 p-0 text-lg text-soft">
              <li>
                <strong className="block text-white">Straight answers</strong>
                Totals are added up from your own records. The AI only works out what you are asking.
              </li>
              <li>
                <strong className="block text-white">Fix it in one tap</strong>
                Change a category once and the bot remembers it for that shop.
              </li>
              <li>
                <strong className="block text-white">Your week, every Monday</strong>
                What you spent, where it went and how it compares. Turn it off any time.
              </li>
            </ul>
          </Reveal>
          <div className="relative mx-auto my-16 w-full max-w-[26rem] lg:my-8">
            <div ref={helix} className="pointer-events-none absolute -inset-32" />
            <div className="unfold overflow-hidden rounded-[2.5rem] border-[6px] border-[#1d2726] bg-[#0b1212] shadow-2xl">
              <p className="flex items-center gap-3 bg-white/5 px-5 py-4 text-white">
                <img src="/favicon.svg" alt="" className="size-9" />
                <span>
                  <strong className="block leading-tight">MoneyGuard</strong>
                  <span className="text-sm text-soft">@{BOT_NAME}</span>
                </span>
              </p>
              <div className="flex flex-col gap-2.5 px-4 pt-6 pb-8">
                <Bubble mine>food budget 9000</Bubble>
                <Bubble>🎯 Food budget set to ₹9,000 a month. Spent so far this month: ₹6,420 (71%).</Bubble>
                <Bubble mine>how much on food today?</Bubble>
                <Bubble>You spent ₹250 on Food today, in 1 expense.</Bubble>
              </div>
            </div>
          </div>
        </div>
      </section>

      <section className="mx-auto grid max-w-[1320px] items-center gap-x-8 px-5 py-20 sm:px-8 lg:grid-cols-[45fr_55fr] lg:py-28">
        <Reveal>
          <h2 className="text-3xl font-bold tracking-tight text-white sm:text-5xl">Your money stays your business.</h2>
          <ul className="my-8 grid list-none gap-5 p-0 text-lg text-soft">
            <li>Phone, card, account and UPI numbers are hidden before your text reaches the AI.</li>
            <li>Photos and voice notes can’t be masked, so send only what you are happy to share.</li>
            <li>Send “delete my data” to the bot and everything you logged is erased.</li>
          </ul>
          {actions}
        </Reveal>
        <div ref={shield} onClick={() => scene?.flip()} className="mt-12 h-[min(100vw,28rem)] lg:mt-0 lg:h-[min(84svh,42rem)]" />
      </section>

      <footer className="border-t border-white/10 bg-ink/70">
        <div className="mx-auto flex max-w-[1320px] flex-wrap items-center justify-between gap-4 px-5 py-6 text-soft sm:px-8">
          <span>
            MoneyGuard. Amounts and chats on this page are examples.{' '}
            <Link to="/privacy" className="underline underline-offset-4 hover:text-white">
              Privacy
            </Link>
          </span>
          <BackendStatus />
        </div>
      </footer>
    </>
  )
}

/** Rises into place when it is scrolled into view. */
function Reveal({ className = '', children }: { className?: string; children: ReactNode }) {
  const [element, seen] = useSeen<HTMLDivElement>()
  return (
    <div ref={element} className={`reveal ${seen ? 'shown' : ''} ${className}`}>
      {children}
    </div>
  )
}

/** The example month's total, counted up when it comes into view. */
function Total() {
  const [element, seen] = useSeen<HTMLSpanElement>()
  return (
    <span ref={element} className="text-3xl font-bold tabular-nums">
      {money(useCountUp(seen ? SAMPLE_TOTAL : 0))}
    </span>
  )
}

/** One chat message: the person's on the right, the bot's on the left. */
function Bubble({ mine, children }: { mine?: boolean; children: ReactNode }) {
  return (
    <p
      className={
        mine
          ? 'pop max-w-[88%] self-end rounded-2xl rounded-tr-sm bg-accent px-4 py-2.5 text-ink'
          : 'max-w-[92%] self-start rounded-2xl rounded-tl-sm bg-white/10 px-4 py-2.5 whitespace-pre-line text-white'
      }
    >
      {children}
    </p>
  )
}

/**
 * Plays each way to log once: the message first, then the bot's reply. Choosing one stops the
 * playing, and with "reduce motion" nothing moves until it is chosen.
 */
function useStory() {
  const [still] = useState(() => !motionAllowed())
  const [state, setState] = useState({ at: 0, replied: still, playing: !still })
  useEffect(() => {
    if (state.replied && !state.playing) return
    const timer = setTimeout(
      () =>
        setState(({ at, replied, playing }) => {
          if (!replied) return { at, replied: true, playing }
          const next = (at + 1) % WAYS.length
          return { at: next, replied: false, playing: next !== 0 }
        }),
      state.replied ? 4500 : 1100,
    )
    return () => clearTimeout(timer)
  }, [state])
  return { ...state, choose: (at: number) => setState({ at, replied: still, playing: false }) }
}

