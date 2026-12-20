import { useEffect, useRef, useState } from 'react'
import type { CoinScene, CoinSceneOptions } from './coinScene.ts'

/**
 * Runs the 3D scene while the page is open. Three.js is loaded here, after the text is on screen.
 * `options` is asked once, when the page's elements exist. "failed" means no WebGL or no network;
 * the page must still read well then.
 */
export function useCoinScene(options: () => CoinSceneOptions) {
  const [picture, setPicture] = useState<'loading' | 'ready' | 'failed'>('loading')
  const [scene, setScene] = useState<CoinScene>()
  const ask = useRef(options)

  useEffect(() => {
    let stopped = false
    let running: CoinScene | undefined
    import('./coinScene.ts')
      .then(({ createCoinScene }) => {
        if (stopped) return
        running = createCoinScene(ask.current())
        setScene(running)
        setPicture('ready')
      })
      .catch(() => {
        if (!stopped) setPicture('failed')
      })
    return () => {
      stopped = true
      running?.dispose()
      setScene(undefined)
    }
  }, [])

  return { picture, scene }
}
