import { useEffect, useRef, useState, type ReactNode, type RefObject } from 'react'
import { Link } from 'react-router-dom'
import type { Mesh, Object3D, Vector3 } from 'three'
import BackendStatus from '../components/BackendStatus.tsx'
import { botLink } from '../lib/bot.ts'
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

const WAYS: { title: string; text: string; chat: [me: ReactNode, bot: ReactNode] }[] = [
  {
    title: 'Type it',
    text: 'English, Hindi or Hinglish. Several expenses in one message are fine.',
    chat: ['kal 250 ka lunch swiggy se upi', '✅ Saved ₹250 · Swiggy · Food delivery · UPI · yesterday'],
  },
  {
    title: 'Say it',
    text: 'Hold the microphone and talk. You see what was heard before it is saved.',
    chat: ['🎤 Voice note, 0:04', 'Save ₹80 · Auto · Cab and auto?'],
  },
  {
    title: 'Snap it',
    text: 'Send a bill or a UPI screenshot. It finds the total, the shop and the date.',
    chat: ['🧾 Photo of a bill', 'Save ₹1,018.25 · Spice Route · Eating out · yesterday?'],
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
  const picture = useScene(hero, canvas, stage, labels, active)
  const loggedIn = state.status === 'in'

  const actions = (
    <div className="flex flex-wrap gap-3">
      <a className={primary} href={botLink()} target="_blank" rel="noreferrer">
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
              Tell a Telegram bot what you spent, in your own words. MoneyGuard sorts it, adds it up and warns you
              before a budget runs out.
            </p>
            {actions}
          </div>
          <div ref={stage} className="relative h-[min(96vw,27rem)] lg:h-[min(72svh,42rem)]">
            {picture === 'failed' && (
              <img src="/favicon.svg" alt="" className="absolute inset-0 m-auto size-2/5 drop-shadow-2xl" />
            )}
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
              <span className="absolute top-full left-1/2 -translate-x-1/2 text-sm font-medium whitespace-nowrap text-white [text-shadow:0_1px_6px_#09090b]">
                {s.name}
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
        <h2 className="text-3xl font-bold tracking-tight text-white sm:text-5xl">No forms. Just send a message.</h2>
        <div className="mt-10 grid gap-5 lg:grid-cols-3">
          {WAYS.map((way) => (
            <article key={way.title} className={`${glass} flex flex-col p-6`}>
              <h3 className="text-2xl font-semibold text-white">{way.title}</h3>
              <p className="mt-2 mb-8 text-soft">{way.text}</p>
              <Chat lines={way.chat} />
            </article>
          ))}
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
                <strong className="block text-white">Budgets that speak up</strong>
                You get a warning at 80%, and on every expense once you are over.
              </li>
              <li>
                <strong className="block text-white">Your week, every Monday</strong>
                What you spent, where it went and how it compares. Turn it off any time.
              </li>
            </ul>
          </div>
          <Chat
            lines={[
              'food budget 5000',
              '🎯 Food budget set to ₹5,000 a month. Spent so far this month: ₹3,900 (78%).',
              'how much on food today?',
              'You spent ₹250 on Food today, in 1 expense.',
            ]}
          />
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

/** Example chat: the person and the bot take turns. */
function Chat({ lines }: { lines: ReactNode[] }) {
  return (
    <div className="mt-auto flex flex-col gap-2.5">
      {lines.map((line, i) => (
        <p
          key={i}
          className={
            i % 2 === 0
              ? 'max-w-[88%] self-end rounded-2xl rounded-tr-sm bg-accent px-4 py-2.5 text-ink'
              : 'max-w-[92%] self-start rounded-2xl rounded-tl-sm bg-white/10 px-4 py-2.5 text-white'
          }
        >
          {line}
        </p>
      ))}
    </div>
  )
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
        const radius = 0.16 + 0.24 * Math.sqrt(s.amount / SAMPLE[0].amount)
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
          new THREE.SphereGeometry(radius * 0.5, 32, 24),
          new THREE.MeshStandardMaterial({ color: '#0b4f4a', emissive: teal, emissiveIntensity: 0.6 }),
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
