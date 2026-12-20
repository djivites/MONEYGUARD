import { CameraIcon, ChatTextIcon, MicrophoneIcon, TelegramLogoIcon } from '@phosphor-icons/react'
import { useEffect, useRef, useState, type ReactNode, type RefObject } from 'react'
import { Link } from 'react-router-dom'
import type { Mesh, Object3D, Vector3 } from 'three'
import BackendStatus from '../components/BackendStatus.tsx'
import CategoryIcon from '../components/CategoryIcon.tsx'
import Budgets from '../dashboard/Budgets.tsx'
import CategoryBars from '../dashboard/CategoryBars.tsx'
import { BOT_NAME, botLink } from '../lib/bot.ts'
import { money } from '../lib/format.ts'
import { useSession } from '../lib/session.tsx'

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
const SCENE_RADIUS = 3.2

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
  'inline-flex min-h-12 items-center justify-center rounded-full bg-accent px-7 font-semibold text-ink no-underline shadow-[0_0_36px_-4px_var(--color-accent)] transition hover:bg-white hover:shadow-[0_0_48px_0_var(--color-accent)]'
const ghost =
  'inline-flex min-h-12 items-center justify-center rounded-full border border-white/20 bg-white/5 px-7 font-semibold text-white no-underline backdrop-blur-md transition hover:border-white/40 hover:bg-white/10'
const glass = 'rounded-3xl border border-white/10 bg-white/5 backdrop-blur-md'

export default function Home() {
  const { state } = useSession()
  const [active, setActive] = useState<number>()
  const hero = useRef<HTMLElement>(null)
  const canvas = useRef<HTMLCanvasElement>(null)
  const stage = useRef<HTMLDivElement>(null)
  const labels = useRef<(HTMLButtonElement | null)[]>([])
  const story = useStory()
  const way = WAYS[story.at]
  const lit = story.replied ? SAMPLE.findIndex((s) => s.name === way.node) : undefined
  const picture = useScene(hero, canvas, stage, labels, active ?? lit)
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
      <section
        ref={hero}
        className="relative -mt-16 flex min-h-svh flex-col overflow-hidden bg-[radial-gradient(ellipse_60%_70%_at_75%_45%,#0d3b39_0%,transparent_70%)] pt-16"
      >
        <canvas ref={canvas} className="absolute inset-0 size-full" aria-hidden="true" />

        <div className="relative mx-auto grid w-full max-w-[1320px] flex-1 items-center gap-x-8 px-5 sm:px-8 lg:grid-cols-[45fr_55fr]">
          <div className="pt-10 lg:py-10">
            <h1 className="text-5xl font-bold tracking-tight text-white sm:text-6xl xl:text-7xl">
              See where your money goes.
            </h1>
            <p className="mt-6 mb-8 max-w-[34rem] text-lg text-soft">
              Tell the Telegram bot what you spent, the way you would tell a friend. It sorts every rupee and warns you
              before a budget runs out.
            </p>
            {actions}
          </div>
          <div className="pb-8 lg:pt-4">
            <div ref={stage} className="relative h-[min(96vw,25rem)] lg:h-[clamp(22rem,54svh,38rem)]">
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
                <Bubble mine>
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
          className={`pointer-events-none absolute inset-0 transition-opacity duration-700 ${picture === 'ready' ? '' : 'invisible opacity-0'}`}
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
                className={`absolute top-full left-1/2 -translate-x-1/2 -translate-y-1.5 text-sm font-medium whitespace-nowrap [text-shadow:0_1px_6px_#09090b] lg:translate-y-0 ${i === lit ? 'text-[#f2bd4a]' : 'text-white'}`}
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
        <h2 className="text-3xl font-bold tracking-tight text-white sm:text-5xl">Every message lands on your dashboard.</h2>
        <p className="mt-4 max-w-[38rem] text-lg text-soft">
          No forms and no spreadsheets. This is an example month, shown the way yours will be.
        </p>
        <div className="mt-10 grid items-start gap-5 lg:grid-cols-[8fr_7fr]">
          <article className={`${glass} p-6 sm:p-8`}>
            <h3 className="mb-5 flex flex-wrap items-baseline justify-between gap-x-4 text-xl font-semibold text-white">
              Where it went <span className="text-3xl font-bold">{money(SAMPLE_TOTAL)}</span>
            </h3>
            <CategoryBars
              categories={SAMPLE.slice(0, 6).map((s, i) => ({ id: i + 1, name: s.name, total: s.amount, count: 1 }))}
              total={SAMPLE_TOTAL}
              selected={category}
              onSelect={(id) => setCategory(id === category ? '' : id)}
            />
          </article>
          <article className={`${glass} p-6 sm:p-8`}>
            <h3 className="mb-6 text-xl font-semibold text-white">Budgets this month</h3>
            <Budgets budgets={SAMPLE_BUDGETS} />
            <p className="mt-6 border-t border-white/10 pt-5 text-soft">
              Set them in the chat, like “food budget 9000”. The bot warns you at 80%, and on every expense once you are
              over.
            </p>
          </article>
        </div>
      </section>

      <section className="border-y border-white/10 bg-[linear-gradient(110deg,#0b2f2d,#0a1514_65%)]">
        <div className="mx-auto grid max-w-[1320px] items-center gap-10 px-5 py-20 sm:px-8 lg:grid-cols-2 lg:gap-20 lg:py-28">
          <div>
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
          </div>
          <div className="mx-auto w-full max-w-[26rem] overflow-hidden rounded-[2.5rem] border-[6px] border-[#1d2726] bg-[#0b1212] shadow-2xl">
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
      </section>

      <section className="mx-auto grid max-w-[1320px] gap-10 px-5 py-20 sm:px-8 lg:grid-cols-2 lg:gap-20 lg:py-28">
        <div>
          <h2 className="mb-8 text-3xl font-bold tracking-tight text-white sm:text-5xl">Your money stays your business.</h2>
          {actions}
        </div>
        <ul className="grid list-none content-center gap-5 p-0 text-lg text-soft">
          <li>Phone, card, account and UPI numbers are hidden before your text reaches the AI.</li>
          <li>Photos and voice notes can’t be masked, so send only what you are happy to share.</li>
          <li>Send “delete my data” to the bot and everything you logged is erased.</li>
        </ul>
      </section>

      <footer className="border-t border-white/10">
        <div className="mx-auto flex max-w-[1320px] flex-wrap items-center justify-between gap-4 px-5 py-6 text-soft sm:px-8">
          <span>MoneyGuard. Amounts and chats on this page are examples.</span>
          <BackendStatus />
        </div>
      </footer>
    </>
  )
}

/** One chat message: the person's on the right, the bot's on the left. */
function Bubble({ mine, children }: { mine?: boolean; children: ReactNode }) {
  return (
    <p
      className={
        mine
          ? 'max-w-[88%] self-end rounded-2xl rounded-tr-sm bg-accent px-4 py-2.5 text-ink'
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
  const [still] = useState(() => window.matchMedia?.('(prefers-reduced-motion: reduce)').matches ?? true)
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

type Picture = 'loading' | 'ready' | 'failed'

/**
 * Draws the coin and its category nodes on the canvas, centered on the stage element, and keeps the
 * HTML buttons on top of the nodes. Three.js is loaded here, after the text is already on screen.
 */
function useScene(
  hero: RefObject<HTMLElement | null>,
  canvas: RefObject<HTMLCanvasElement | null>,
  stage: RefObject<HTMLDivElement | null>,
  labels: RefObject<(HTMLButtonElement | null)[]>,
  active: number | undefined,
): Picture {
  const [picture, setPicture] = useState<Picture>('loading')
  const highlighted = useRef(active)
  const redraw = useRef<() => void>(undefined)

  useEffect(() => {
    highlighted.current = active
    redraw.current?.()
  }, [active])

  useEffect(() => {
    let stopped = false
    let cleanUp = () => {}

    async function start() {
      const [THREE, { RoomEnvironment }] = await Promise.all([
        import('three'),
        import('three/examples/jsm/environments/RoomEnvironment.js'),
      ])
      const area = hero.current
      const target = stage.current
      if (stopped || !area || !target || !canvas.current) return

      const renderer = new THREE.WebGLRenderer({ canvas: canvas.current, antialias: true, alpha: true })
      renderer.toneMapping = THREE.ACESFilmicToneMapping
      const scene = new THREE.Scene()
      const camera = new THREE.PerspectiveCamera(32, 1, 0.1, 200)

      // Metal needs something to reflect; the lights then shape it: warm key, soft fill, teal rim.
      const pmrem = new THREE.PMREMGenerator(renderer)
      const room = new RoomEnvironment()
      const reflections = pmrem.fromScene(room, 0.04)
      room.dispose()
      pmrem.dispose()
      scene.environment = reflections.texture
      scene.environmentIntensity = 0.45
      const light = (color: string, intensity: number, x: number, y: number, z: number) => {
        const lamp = new THREE.DirectionalLight(color, intensity)
        lamp.position.set(x, y, z)
        scene.add(lamp)
      }
      light('#fff1d6', 2.6, 4, 5, 6)
      light('#9fd8d2', 0.7, -5, 0, 5)
      light('#2dd4bf', 5, -3, 3, -5)

      const world = new THREE.Group()
      scene.add(world)

      const gold = new THREE.MeshPhysicalMaterial({ color: '#eeb13c', roughness: 0.2, metalness: 0.8, clearcoat: 0.4 })
      const face = new THREE.MeshPhysicalMaterial({ color: '#7d4a0c', roughness: 0.4, metalness: 0.8 })
      const coin = new THREE.Group()
      world.add(coin)
      const add = (parent: Object3D, mesh: Mesh, x = 0, y = 0, z = 0) => {
        mesh.position.set(x, y, z)
        parent.add(mesh)
        return mesh
      }
      add(coin, new THREE.Mesh(new THREE.CylinderGeometry(1.08, 1.08, 0.2, 96), face)).rotation.x = Math.PI / 2
      add(coin, new THREE.Mesh(new THREE.TorusGeometry(1.08, 0.13, 24, 128), gold))
      for (const side of [0, Math.PI]) {
        const front = new THREE.Group()
        front.rotation.y = side
        coin.add(front)
        add(front, new THREE.Mesh(new THREE.TorusGeometry(0.86, 0.018, 12, 96), gold), 0, 0, 0.1)
        // The rupee sign: two bars, the bowl, its closing bar and the leg.
        const bar = (width: number, x: number, y: number) =>
          add(front, new THREE.Mesh(new THREE.BoxGeometry(width, 0.11, 0.12), gold), x, y, 0.13)
        bar(0.8, 0, 0.5)
        bar(0.8, 0, 0.22)
        bar(0.36, -0.22, -0.06)
        add(front, new THREE.Mesh(new THREE.TorusGeometry(0.28, 0.055, 16, 48, Math.PI), gold), -0.04, 0.22, 0.13)
          .rotation.z = -Math.PI / 2
        bar(0.82, -0.08, -0.33).rotation.z = -0.8
      }

      const teal = new THREE.Color('#2dd4bf')
      const amber = new THREE.Color('#ffc94d')
      const wire = new THREE.MeshBasicMaterial({ color: teal, transparent: true, opacity: 0.45 })
      const spark = new THREE.MeshBasicMaterial({ color: '#d5fffa' })
      const sparkShape = new THREE.SphereGeometry(0.04, 12, 12)
      const nodes = SAMPLE.map((s) => {
        const at = new THREE.Vector3(...s.at)
        const radius = 0.24 + 0.17 * Math.sqrt(s.amount / SAMPLE[0].amount)
        const shell = new THREE.Mesh(
          new THREE.SphereGeometry(radius, 48, 32),
          new THREE.MeshPhysicalMaterial({
            color: '#2dd4bf',
            roughness: 0.1,
            metalness: 0.1,
            clearcoat: 1,
            transparent: true,
            opacity: 0.3,
            depthWrite: false,
          }),
        )
        const core = new THREE.Mesh(
          new THREE.SphereGeometry(radius * 0.68, 32, 24),
          new THREE.MeshStandardMaterial({ color: '#0f766e', emissive: teal, emissiveIntensity: 0.08 }),
        )
        shell.position.copy(at)
        core.position.copy(at)

        const edge = new THREE.Vector3(at.x, at.y, 0).setLength(1.18)
        const bend = at.clone().add(edge).multiplyScalar(0.5)
        bend.add(new THREE.Vector3(-at.y, at.x, 0).multiplyScalar(0.16))
        const curve = new THREE.QuadraticBezierCurve3(at, bend, edge)
        const line = new THREE.Mesh(new THREE.TubeGeometry(curve, 40, 0.012, 8), wire)
        const pulse = new THREE.Mesh(sparkShape, spark)
        world.add(shell, core, line, pulse)
        return { shell, core, curve, pulse }
      })

      const dust = new THREE.BufferGeometry()
      const points = Array.from({ length: 260 }, () => new THREE.Vector3().randomDirection().multiplyScalar(4 + Math.random() * 6))
      dust.setFromPoints(points)
      scene.add(
        new THREE.Points(
          dust,
          new THREE.PointsMaterial({ color: '#7fe9dc', size: 0.025, transparent: true, opacity: 0.5 }),
        ),
      )

      let width = 1
      let height = 1
      let distance = 10
      const pointer = { x: 0, y: 0 }
      const spot: Vector3 = new THREE.Vector3()
      const still = matchMedia('(prefers-reduced-motion: reduce)')

      /** Fits the scene to the stage and moves its center there, while the canvas fills the whole hero. */
      function resize() {
        const outer = area!.getBoundingClientRect()
        const inner = target!.getBoundingClientRect()
        width = Math.max(1, outer.width)
        height = Math.max(1, outer.height)
        renderer.setPixelRatio(Math.min(devicePixelRatio, 2))
        renderer.setSize(width, height, false)
        const size = Math.max(1, Math.min(inner.width, inner.height))
        distance = (SCENE_RADIUS * height) / size / Math.tan(THREE.MathUtils.degToRad(camera.fov / 2))
        const x = inner.left - outer.left + inner.width / 2
        const y = inner.top - outer.top + inner.height / 2
        camera.aspect = width / height
        camera.setViewOffset(width, height, width / 2 - x, height / 2 - y, width, height)
        draw(performance.now(), true)
      }

      function draw(now: number, jump = false) {
        const time = still.matches ? 1.2 : now / 1000
        const ease = jump || still.matches ? 1 : 0.06
        camera.position.x += (pointer.x * distance * 0.09 - camera.position.x) * ease
        camera.position.y += (-pointer.y * distance * 0.07 - camera.position.y) * ease
        camera.position.z = distance
        camera.lookAt(0, 0, 0)
        world.rotation.y = Math.sin(time * 0.35) * 0.22
        world.position.y = Math.sin(time * 0.8) * 0.05
        coin.rotation.y = Math.sin(time * 0.6) * 0.65
        coin.rotation.x = Math.sin(time * 0.4) * 0.12

        nodes.forEach(({ shell, core, curve, pulse }, i) => {
          const on = i === highlighted.current
          const scale = shell.scale.x + ((on ? 1.3 : 1) - shell.scale.x) * (still.matches ? 1 : 0.15)
          shell.scale.setScalar(scale)
          core.scale.setScalar(scale)
          core.material.emissive.copy(on ? amber : teal)
          core.material.emissiveIntensity = on ? 0.9 : 0.08
          curve.getPoint((time * 0.22 + i * 0.37) % 1, pulse.position)
        })
        renderer.render(scene, camera)

        nodes.forEach(({ shell }, i) => {
          const label = labels.current[i]
          if (!label) return
          shell.getWorldPosition(spot).project(camera)
          const x = ((spot.x + 1) / 2) * width
          const y = ((1 - spot.y) / 2) * height
          label.style.transform = `translate(${(x - 32).toFixed(1)}px, ${(y - 32).toFixed(1)}px)`
          // Keeps the 12rem tooltip inside the screen on phones.
          const shift = Math.max(0, 104 - x) - Math.max(0, x + 104 - width)
          label.style.setProperty('--shift', `${shift.toFixed(0)}px`)
        })
      }

      const move = (e: PointerEvent) => {
        if (still.matches || e.pointerType !== 'mouse') return
        pointer.x = (e.clientX / innerWidth) * 2 - 1
        pointer.y = (e.clientY / innerHeight) * 2 - 1
      }
      // Animates only while the hero is on screen and the person has not asked for less motion.
      let visible = true
      const play = () => {
        renderer.setAnimationLoop(visible && !still.matches ? (now) => draw(now) : null)
        if (still.matches) draw(0, true)
      }
      const sizes = new ResizeObserver(resize)
      sizes.observe(area)
      sizes.observe(target)
      const onScreen = new IntersectionObserver(([entry]) => {
        visible = entry.isIntersecting
        play()
      })
      onScreen.observe(area)
      addEventListener('pointermove', move, { passive: true })
      still.addEventListener('change', play)
      redraw.current = () => still.matches && draw(0, true)

      cleanUp = () => {
        redraw.current = undefined
        renderer.setAnimationLoop(null)
        sizes.disconnect()
        onScreen.disconnect()
        removeEventListener('pointermove', move)
        still.removeEventListener('change', play)
        scene.traverse((object) => {
          const { geometry, material } = object as Partial<Mesh>
          geometry?.dispose()
          for (const each of [material].flat()) each?.dispose()
        })
        reflections.dispose()
        renderer.dispose()
      }
      resize()
      setPicture('ready')
    }

    // Without WebGL, or if the library cannot be fetched, the page still works with a plain picture.
    start().catch(() => {
      cleanUp()
      if (!stopped) setPicture('failed')
    })
    return () => {
      stopped = true
      cleanUp()
    }
  }, [hero, canvas, stage, labels])

  return picture
}
