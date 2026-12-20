import * as THREE from 'three'
import { RoomEnvironment } from 'three/examples/jsm/environments/RoomEnvironment.js'
import { EffectComposer } from 'three/examples/jsm/postprocessing/EffectComposer.js'
import { OutputPass } from 'three/examples/jsm/postprocessing/OutputPass.js'
import { RenderPass } from 'three/examples/jsm/postprocessing/RenderPass.js'
import { UnrealBloomPass } from 'three/examples/jsm/postprocessing/UnrealBloomPass.js'

/** What the small coins build: a ring, one stack per category, a double spiral, or the logo's shield. */
export type Layout = 'orbit' | 'stacks' | 'helix' | 'shield'

export interface CoinSceneOptions {
  canvas: HTMLCanvasElement
  /** Empty page elements, top to bottom. The scene is drawn over the one in view. */
  stages: { slot: HTMLElement; layout: Layout }[]
  /** Categories around the big coin, largest first. Without them there are no nodes and no stacks. */
  nodes?: { amount: number; at: [number, number, number] }[]
  /** One page element per node, kept on top of it, and the layer that holds them. */
  labels?: (HTMLElement | null)[]
  layer?: HTMLElement | null
}

export interface CoinScene {
  /** Lights up a node, or none. */
  highlight: (node: number | undefined) => void
  /** Spins the big coin and pushes the small ones outwards for a moment. */
  flip: () => void
  dispose: () => void
}

/** Half the height of a stage, in scene units. */
const RADIUS = 3.2
const COIN = {
  orbit: { at: new THREE.Vector3(0, 0, 0), scale: 1 },
  stacks: { at: new THREE.Vector3(1.15, 1.75, -0.3), scale: 0.85 },
  helix: { at: new THREE.Vector3(2.1, 2.5, 0), scale: 0.5 },
  shield: { at: new THREE.Vector3(0, 0.25, 0.2), scale: 0.95 },
}
const NODE_SCALE = { orbit: 1, stacks: 0.62, helix: 0, shield: 0 }
const FLOOR = -2.7

const clamp = (x: number) => Math.min(1, Math.max(0, x))
const smooth = (x: number) => x * x * (3 - 2 * x)

export function createCoinScene({ canvas, stages, nodes = [], labels = [], layer }: CoinSceneOptions): CoinScene {
  const still = matchMedia('(prefers-reduced-motion: reduce)')
  const small = innerWidth < 900 || matchMedia('(pointer: coarse)').matches
  const count = small ? 150 : 320

  const renderer = new THREE.WebGLRenderer({ canvas, antialias: true })
  renderer.toneMapping = THREE.ACESFilmicToneMapping
  const scene = new THREE.Scene()
  scene.background = new THREE.Color('#09090b')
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

  const glowTexture = softCircle()
  const glow = new THREE.Sprite(
    new THREE.SpriteMaterial({ map: glowTexture, color: '#0f5f59', depthWrite: false, transparent: true, opacity: 0.6 }),
  )
  glow.scale.setScalar(17)
  glow.position.z = -5
  scene.add(glow)

  const world = new THREE.Group()
  scene.add(world)
  const gold = new THREE.MeshPhysicalMaterial({ color: '#eeb13c', roughness: 0.2, metalness: 0.8, clearcoat: 0.4 })
  const coin = bigCoin(gold)
  world.add(coin)

  const swarm = new THREE.InstancedMesh(new THREE.CylinderGeometry(1, 1, 1, small ? 14 : 22), gold, count)
  swarm.frustumCulled = false
  world.add(swarm)
  const tint = new THREE.Color()
  for (let i = 0; i < count; i++) swarm.setColorAt(i, tint.setHSL(0.1 + random(i, 1) * 0.03, 0.75, 0.55 + random(i, 2) * 0.25))

  const teal = new THREE.Color('#2dd4bf')
  const amber = new THREE.Color('#ffc94d')
  const wire = new THREE.MeshBasicMaterial({ color: teal, transparent: true })
  const spark = new THREE.MeshBasicMaterial({ color: '#d5fffa' })
  const sparkShape = new THREE.SphereGeometry(0.045, 10, 10)
  const stacks = stackUp(nodes, count)
  const balls = nodes.map((node, i) => {
    const at = new THREE.Vector3(...node.at)
    const radius = 0.24 + 0.17 * Math.sqrt(node.amount / nodes[0].amount)
    const ball = new THREE.Group()
    ball.add(
      new THREE.Mesh(
        new THREE.SphereGeometry(radius, 40, 28),
        new THREE.MeshPhysicalMaterial({
          color: '#2dd4bf',
          roughness: 0.1,
          metalness: 0.1,
          clearcoat: 1,
          transparent: true,
          opacity: 0.3,
          depthWrite: false,
        }),
      ),
    )
    const heart = new THREE.MeshStandardMaterial({ color: '#0f766e', emissive: teal })
    ball.add(new THREE.Mesh(new THREE.SphereGeometry(radius * 0.68, 32, 24), heart))

    const edge = new THREE.Vector3(at.x, at.y, 0).setLength(1.18)
    const bend = at.clone().add(edge).multiplyScalar(0.5)
    bend.add(new THREE.Vector3(-at.y, at.x, 0).multiplyScalar(0.16))
    const curve = new THREE.QuadraticBezierCurve3(at, bend, edge)
    const line = new THREE.Mesh(new THREE.TubeGeometry(curve, 40, 0.012, 8), wire)
    const pulse = new THREE.Mesh(sparkShape, spark)
    world.add(ball, line, pulse)
    return { at, top: stacks.tops[i], ball, heart, curve, line, pulse, size: 1 }
  })

  const dust = new THREE.Points(
    new THREE.BufferGeometry().setFromPoints(
      Array.from({ length: small ? 200 : 600 }, () =>
        new THREE.Vector3().randomDirection().multiplyScalar(4 + Math.random() * 8),
      ),
    ),
    new THREE.PointsMaterial({
      color: '#7fe9dc',
      size: 0.05,
      map: glowTexture,
      transparent: true,
      opacity: 0.7,
      depthWrite: false,
      blending: THREE.AdditiveBlending,
    }),
  )
  scene.add(dust)

  // The glow around bright spots costs several extra passes, so phones go without.
  let composer: EffectComposer | undefined
  const bloom = new UnrealBloomPass(new THREE.Vector2(1, 1), 0.42, 0.7, 0.82)
  const output = new OutputPass()
  if (!small) {
    composer = new EffectComposer(renderer, new THREE.WebGLRenderTarget(1, 1, { type: THREE.HalfFloatType, samples: 4 }))
    composer.addPass(new RenderPass(scene, camera))
    composer.addPass(bloom)
    composer.addPass(output)
  }

  const shield = shieldPoints(count)
  const tilt = new THREE.Quaternion().setFromEuler(new THREE.Euler(0.42, 0, 0.32))
  const euler = new THREE.Euler()
  type Place = { p: THREE.Vector3; q: THREE.Quaternion; s: THREE.Vector3 }
  const place = (): Place => ({ p: new THREE.Vector3(), q: new THREE.Quaternion(), s: new THREE.Vector3() })

  /** Where small coin `i` belongs in a layout at a moment. */
  function put(layout: Layout, i: number, time: number, out: Place) {
    if (layout === 'orbit') {
      const angle = i * 2.39996 + time * (0.16 + (i % 5) * 0.012)
      const r = (1.55 + random(i, 3) * 0.55) * (1 + burst * (0.3 + random(i, 4) * 0.8))
      out.p.set(Math.cos(angle) * r, (random(i, 5) - 0.5) * 0.16, Math.sin(angle) * r).applyQuaternion(tilt)
      out.q.setFromEuler(euler.set(i + time * 0.9, angle, i * 2 + time * 0.5))
      out.s.set(0.062, 0.02, 0.062)
    } else if (layout === 'stacks') {
      const { x, y, height } = stacks.coins[i]
      out.p.set(x + (random(i, 6) - 0.5) * 0.035, y, (random(i, 7) - 0.5) * 0.035)
      out.q.identity()
      out.s.set(0.31, height * 0.86, 0.31)
    } else if (layout === 'helix') {
      const along = (i / count + time * 0.012) % 1
      const angle = along * Math.PI * 7 + (i % 2) * Math.PI + time * 0.25
      out.p.set(Math.cos(angle) * 2.35, (along - 0.5) * 6.6, Math.sin(angle) * 2.35)
      out.q.setFromEuler(euler.set(Math.PI / 2, 0, -angle))
      const fade = Math.min(1, Math.sin(along * Math.PI) * 4) // coins leave at the top and return at the bottom
      out.s.set(0.16 * fade, 0.05 * fade, 0.16 * fade)
    } else {
      const point = shield[i]
      out.p.set(point.x, point.y, -0.22 * Math.abs(point.x))
      out.q.setFromEuler(euler.set(Math.PI / 2 + Math.sin(time * 1.4 + point.x + point.y) * 0.3, 0, 0))
      out.s.setScalar(0.13)
      out.s.y = 0.045
    }
  }

  let width = 1
  let height = 1
  let quality = Math.min(devicePixelRatio, small ? 2 : 1.75)
  let lit: number | undefined
  let stage = still.matches ? goal() : 0
  let spin = 0
  let burst = 0
  let last = performance.now()
  const born = last
  let slow = 0
  const pointer = { x: 0, y: 0 }
  const from = place()
  const to = place()
  const matrix = new THREE.Matrix4()
  const spot = new THREE.Vector3()

  function resize() {
    width = Math.max(1, canvas.clientWidth)
    height = Math.max(1, canvas.clientHeight)
    renderer.setPixelRatio(quality)
    renderer.setSize(width, height, false)
    composer?.setPixelRatio(quality)
    composer?.setSize(width, height)
    if (still.matches) draw(last)
  }

  /** How far down the stages the reader is: 0 at the first, 1 at the second, 1.5 halfway after it. */
  function goal(): number {
    const centers = stages.map(({ slot }) => {
      const box = slot.getBoundingClientRect()
      return box.top + box.height / 2
    })
    const eye = innerHeight * 0.55
    const next = centers.findIndex((y) => y > eye)
    if (next === 0) return 0
    if (next === -1) return stages.length - 1
    const along = (eye - centers[next - 1]) / (centers[next] - centers[next - 1])
    if (still.matches) return next - 1 + Math.round(along)
    return next - 1 + smooth(clamp((along - 0.22) / 0.56)) // rests at each stage before moving on
  }

  function draw(now: number) {
    const step = Math.min(0.1, (now - last) / 1000)
    last = now
    const time = still.matches ? 1.2 : now / 1000
    const follow = (rate: number) => (still.matches ? 1 : 1 - Math.exp(-step * rate))
    stage += (goal() - stage) * follow(5)
    const index = Math.min(stages.length - 1, Math.floor(stage + 0.0005))
    const a = stages[index]
    const b = stages[Math.min(stages.length - 1, index + 1)]
    const mix = clamp(stage - index)

    // Center the picture on the page element in view, or between two of them.
    const boxA = a.slot.getBoundingClientRect()
    const boxB = b.slot.getBoundingClientRect()
    const between = (pick: (box: DOMRect) => number) => pick(boxA) + (pick(boxB) - pick(boxA)) * mix
    const size = Math.max(1, between((box) => Math.min(box.width, box.height)))
    const distance = (RADIUS * height) / size / Math.tan(THREE.MathUtils.degToRad(camera.fov / 2))
    camera.aspect = width / height
    camera.setViewOffset(
      width,
      height,
      width / 2 - between((box) => box.left + box.width / 2),
      height / 2 - between((box) => box.top + box.height / 2),
      width,
      height,
    )
    camera.position.x += (pointer.x * distance * 0.11 - camera.position.x) * follow(4)
    camera.position.y += (-pointer.y * distance * 0.08 - camera.position.y) * follow(4)
    camera.position.z = distance
    camera.lookAt(0, 0, 0)

    const weight = (layout: Layout) => (a.layout === layout ? 1 - mix : 0) + (b.layout === layout ? mix : 0)
    const orbiting = weight('orbit')
    const stacked = weight('stacks')
    const intro = still.matches ? 1 : clamp((now - born) / 1700)
    const arrive = 1 - (1 - intro) ** 4

    world.rotation.x = stacked * 0.3
    world.rotation.y = Math.sin(time * 0.35) * (0.22 - stacked * 0.1) - stacked * 0.3
    world.position.y = Math.sin(time * 0.8) * 0.05
    dust.rotation.y = time * 0.015 + stage * 0.5
    glow.material.opacity = 0.6 + burst * 0.4

    spin *= Math.exp(-step * 1.6)
    burst *= Math.exp(-step * 2.2)
    const turn = spin + (1 - arrive) * 9 + Math.sin(mix * Math.PI) * Math.PI
    coin.rotation.set(Math.sin(time * 0.4) * 0.12, Math.sin(time * 0.6) * 0.6 + turn, 0)
    coin.position.lerpVectors(COIN[a.layout].at, COIN[b.layout].at, mix)
    coin.scale.setScalar(Math.max(0.001, THREE.MathUtils.lerp(COIN[a.layout].scale, COIN[b.layout].scale, mix) * arrive))

    for (let i = 0; i < count; i++) {
      put(a.layout, i, time, from)
      if (mix > 0.0005 && b !== a) {
        put(b.layout, i, time, to)
        // Coins set off one after another and swing out on the way.
        const own = smooth(clamp(mix * 1.6 - random(i, 8) * 0.6))
        const swing = Math.sin(own * Math.PI)
        from.p.lerp(to.p, own)
        from.p.x += swing * (random(i, 9) - 0.5) * 2.4
        from.p.y += swing * (random(i, 10) - 0.2) * 1.6
        from.p.z += swing * (random(i, 11) - 0.3) * 2.4
        from.q.slerp(to.q, own)
        from.s.lerp(to.s, own)
      }
      from.p.multiplyScalar(arrive)
      swarm.setMatrixAt(i, matrix.compose(from.p, from.q, from.s))
    }
    swarm.instanceMatrix.needsUpdate = true

    wire.opacity = 0.45 * orbiting * arrive
    balls.forEach((node, i) => {
      const on = i === lit
      node.size += ((on ? 1.3 : 1) - node.size) * follow(9)
      node.heart.emissive.copy(on ? amber : teal)
      node.heart.emissiveIntensity = on ? 1.1 : 0.1
      spotFor(a.layout, node, node.ball.position)
      node.ball.position.lerp(spotFor(b.layout, node, spot), mix).multiplyScalar(arrive)
      const scale = THREE.MathUtils.lerp(NODE_SCALE[a.layout], NODE_SCALE[b.layout], mix) * node.size * arrive
      node.ball.scale.setScalar(Math.max(0.001, scale))
      node.line.visible = node.pulse.visible = orbiting > 0.02
      node.curve.getPoint((time * (on ? 0.9 : 0.22) + i * 0.37) % 1, node.pulse.position)
      node.pulse.scale.setScalar(orbiting * (on ? 1.8 : 1))
    })

    if (composer) composer.render(step)
    else renderer.render(scene, camera)
    if (layer) moveLabels(Math.max(orbiting, stacked), stacked)
    watchSpeed(step)
  }

  function spotFor(layout: Layout, node: (typeof balls)[number], out: THREE.Vector3) {
    return layout === 'orbit' ? out.copy(node.at) : layout === 'stacks' ? out.copy(node.top) : out.set(0, 0, 0)
  }

  function moveLabels(shown: number, stacked: number) {
    const opacity = clamp((shown - 0.8) * 5) * clamp((performance.now() - born - 1100) / 500)
    layer!.style.opacity = String(still.matches ? Math.round(shown) : opacity)
    layer!.style.visibility = shown > 0.82 ? 'visible' : 'hidden'
    layer!.dataset.layout = stacked > 0.5 ? 'stacks' : 'orbit'
    balls.forEach(({ ball }, i) => {
      const label = labels[i]
      if (!label) return
      ball.getWorldPosition(spot).project(camera)
      const x = ((spot.x + 1) / 2) * width
      const y = ((1 - spot.y) / 2) * height
      label.style.transform = `translate(${(x - 32).toFixed(1)}px, ${(y - 32).toFixed(1)}px)`
      // Keeps the 12rem tooltip inside the screen on phones.
      const shift = Math.max(0, 104 - x) - Math.max(0, x + 104 - width)
      label.style.setProperty('--shift', `${shift.toFixed(0)}px`)
    })
  }

  /** On a computer that cannot keep up, first the glow goes, then the sharpness. */
  function watchSpeed(step: number) {
    if (still.matches || last - born < 3000) return
    slow = step > 0.028 ? slow + 1 : Math.max(0, slow - 1)
    if (slow < 45) return
    slow = 0
    if (composer) {
      composer.dispose()
      composer = undefined
    } else if (quality > 1) {
      quality = 1
      resize()
    }
  }

  const move = (e: PointerEvent) => {
    if (still.matches || e.pointerType !== 'mouse') return
    pointer.x = (e.clientX / innerWidth) * 2 - 1
    pointer.y = (e.clientY / innerHeight) * 2 - 1
  }
  const scrolled = () => still.matches && draw(performance.now())
  const play = () => {
    renderer.setAnimationLoop(still.matches ? null : draw)
    if (still.matches) draw(performance.now())
  }
  const sizes = new ResizeObserver(resize)
  sizes.observe(canvas)
  addEventListener('pointermove', move, { passive: true })
  addEventListener('scroll', scrolled, { passive: true })
  still.addEventListener('change', play)
  resize()
  play()

  return {
    highlight(node) {
      lit = node
      scrolled()
    },
    flip() {
      if (still.matches) return
      spin += Math.PI * 4
      burst = 1
    },
    dispose() {
      renderer.setAnimationLoop(null)
      sizes.disconnect()
      removeEventListener('pointermove', move)
      removeEventListener('scroll', scrolled)
      still.removeEventListener('change', play)
      scene.traverse((object) => {
        const { geometry, material } = object as Partial<THREE.Mesh>
        geometry?.dispose()
        for (const each of [material].flat()) each?.dispose()
      })
      swarm.dispose()
      composer?.dispose()
      bloom.dispose()
      output.dispose()
      glowTexture.dispose()
      reflections.dispose()
      renderer.dispose()
    },
  }
}

/** The same "random" number between 0 and 1 every time, so a coin keeps its place. */
function random(i: number, salt: number): number {
  const x = Math.sin(i * 127.1 + salt * 311.7) * 43758.5453
  return x - Math.floor(x)
}

function bigCoin(gold: THREE.Material): THREE.Group {
  const coin = new THREE.Group()
  const face = new THREE.MeshPhysicalMaterial({ color: '#7d4a0c', roughness: 0.4, metalness: 0.8 })
  const add = (parent: THREE.Object3D, shape: THREE.BufferGeometry, material: THREE.Material, x = 0, y = 0, z = 0) => {
    const mesh = new THREE.Mesh(shape, material)
    mesh.position.set(x, y, z)
    parent.add(mesh)
    return mesh
  }
  add(coin, new THREE.CylinderGeometry(1.08, 1.08, 0.2, 64), face).rotation.x = Math.PI / 2
  add(coin, new THREE.TorusGeometry(1.08, 0.13, 20, 96), gold)
  for (const side of [0, Math.PI]) {
    const front = new THREE.Group()
    front.rotation.y = side
    coin.add(front)
    add(front, new THREE.TorusGeometry(0.86, 0.018, 12, 80), gold, 0, 0, 0.1)
    // The rupee sign: two bars, the bowl, its closing bar and the leg.
    const bar = (width: number, x: number, y: number) =>
      add(front, new THREE.BoxGeometry(width, 0.11, 0.12), gold, x, y, 0.13)
    bar(0.8, 0, 0.5)
    bar(0.8, 0, 0.22)
    bar(0.36, -0.22, -0.06)
    add(front, new THREE.TorusGeometry(0.28, 0.055, 16, 40, Math.PI), gold, -0.04, 0.22, 0.13).rotation.z = -Math.PI / 2
    bar(0.82, -0.08, -0.33).rotation.z = -0.8
  }
  return coin
}

/** Shares the coins between the categories by amount: a 3D bar chart made of money. */
function stackUp(nodes: { amount: number }[], count: number) {
  const total = nodes.reduce((sum, n) => sum + n.amount, 0)
  const shares = nodes.map((n) => Math.max(1, Math.floor((n.amount / total) * count)))
  if (nodes.length > 0) shares[0] += count - shares.reduce((sum, n) => sum + n, 0)
  const height = 4.7 / Math.max(1, ...shares)
  const x = (column: number) => (column - (nodes.length - 1) / 2) * 0.76
  const coins = shares.flatMap((share, column) =>
    Array.from({ length: share }, (_, level) => ({ x: x(column), y: FLOOR + (level + 0.5) * height, height })),
  )
  const tops = shares.map((share, column) => new THREE.Vector3(x(column), FLOOR + share * height + 0.36, 0))
  return { coins, tops }
}

/** Points along the logo's shield, as two nested outlines. */
function shieldPoints(count: number): THREE.Vector2[] {
  const outline = new THREE.Shape()
  outline.moveTo(0, 28)
  outline.lineTo(-24, 19)
  outline.lineTo(-24, 2)
  outline.bezierCurveTo(-24, -13, -13.8, -24.6, 0, -28)
  outline.bezierCurveTo(13.8, -24.6, 24, -13, 24, 2)
  outline.lineTo(24, 19)
  outline.lineTo(0, 28)
  const outer = Math.ceil(count * 0.54)
  const ring = (points: number, scale: number) =>
    outline.getSpacedPoints(points).slice(0, points).map((p) => p.multiplyScalar(scale / 28))
  return [...ring(outer, 2.95), ...ring(count - outer, 2.55)]
}

function softCircle(): THREE.Texture {
  const size = 128
  const canvas = document.createElement('canvas')
  canvas.width = canvas.height = size
  const context = canvas.getContext('2d')!
  const gradient = context.createRadialGradient(size / 2, size / 2, 0, size / 2, size / 2, size / 2)
  gradient.addColorStop(0, 'rgba(255,255,255,1)')
  gradient.addColorStop(0.4, 'rgba(255,255,255,0.35)')
  gradient.addColorStop(1, 'rgba(255,255,255,0)')
  context.fillStyle = gradient
  context.fillRect(0, 0, size, size)
  return new THREE.CanvasTexture(canvas)
}
