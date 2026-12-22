import { useCallback, useEffect, useRef, useState } from 'react'

/** The same limit as the bot's: longer voice notes are refused. */
export const MAX_SECONDS = 30

const LONGEST_SIDE = 1600

/**
 * Shrinks a phone photo (often 4 MB or more) to a JPEG of at most 1600 px a side, still sharp
 * enough to read a bill. A photo the browser cannot open, such as HEIC on most of them, goes as it is.
 */
export async function shrinkPhoto(file: File): Promise<Blob> {
  try {
    const bitmap = await createImageBitmap(file)
    const scale = Math.min(1, LONGEST_SIDE / Math.max(bitmap.width, bitmap.height))
    const canvas = document.createElement('canvas')
    canvas.width = Math.round(bitmap.width * scale)
    canvas.height = Math.round(bitmap.height * scale)
    canvas.getContext('2d')?.drawImage(bitmap, 0, 0, canvas.width, canvas.height)
    bitmap.close()
    const blob = await new Promise<Blob | null>((done) => canvas.toBlob(done, 'image/jpeg', 0.85))
    return blob && blob.size < file.size ? blob : file
  } catch {
    return file
  }
}

/** Formats the browser can record in, best first; Safari only records MP4. */
const FORMATS = ['audio/webm;codecs=opus', 'audio/ogg;codecs=opus', 'audio/mp4']

export type Recording =
  | { state: 'idle' }
  | { state: 'recording'; seconds: number }
  | { state: 'failed'; message: string }

/**
 * Records a voice note. `levels` holds a few loudness values from 0 to 1 while recording, for the
 * moving bars. Stops by itself at {@link MAX_SECONDS}.
 */
export function useRecorder(onDone: (recording: Blob, seconds: number) => void) {
  const [status, setStatus] = useState<Recording>({ state: 'idle' })
  const [levels, setLevels] = useState<number[]>([])
  const parts = useRef<{ recorder: MediaRecorder; stream: MediaStream; audio: AudioContext; frame: number; started: number; keep: boolean } | null>(null)
  const done = useRef(onDone)
  useEffect(() => {
    done.current = onDone
  }, [onDone])

  const finish = useCallback((keep: boolean) => {
    const current = parts.current
    if (!current) return
    current.keep = keep
    if (current.recorder.state !== 'inactive') current.recorder.stop()
  }, [])

  const start = useCallback(async () => {
    if (parts.current) return
    if (!navigator.mediaDevices?.getUserMedia || typeof MediaRecorder === 'undefined') {
      setStatus({ state: 'failed', message: "This browser can't record. Type it instead." })
      return
    }
    let stream: MediaStream
    try {
      stream = await navigator.mediaDevices.getUserMedia({ audio: true })
    } catch {
      setStatus({ state: 'failed', message: 'Allow the microphone to send a voice note.' })
      return
    }
    const mimeType = FORMATS.find((f) => MediaRecorder.isTypeSupported(f))
    const recorder = new MediaRecorder(stream, mimeType ? { mimeType } : undefined)
    const chunks: Blob[] = []
    const audio = new AudioContext()
    const analyser = audio.createAnalyser()
    analyser.fftSize = 64
    audio.createMediaStreamSource(stream).connect(analyser)
    const bins = new Uint8Array(analyser.frequencyBinCount)
    const started = performance.now()

    const tick = () => {
      analyser.getByteFrequencyData(bins)
      setLevels(Array.from({ length: 12 }, (_, i) => bins[i + 1] / 255))
      const seconds = Math.floor((performance.now() - started) / 1000)
      setStatus({ state: 'recording', seconds })
      if (seconds >= MAX_SECONDS) finish(true)
      else if (parts.current) parts.current.frame = requestAnimationFrame(tick)
    }

    recorder.ondataavailable = (e) => e.data.size > 0 && chunks.push(e.data)
    recorder.onstop = () => {
      const current = parts.current
      parts.current = null
      if (!current) return
      cancelAnimationFrame(current.frame)
      current.stream.getTracks().forEach((t) => t.stop())
      void current.audio.close()
      setLevels([])
      setStatus({ state: 'idle' })
      const seconds = Math.max(1, Math.round((performance.now() - current.started) / 1000))
      if (current.keep && chunks.length > 0) done.current(new Blob(chunks, { type: recorder.mimeType }), seconds)
    }
    parts.current = { recorder, stream, audio, frame: requestAnimationFrame(tick), started, keep: false }
    recorder.start()
    setStatus({ state: 'recording', seconds: 0 })
  }, [finish])

  // Leaving the page or closing the chat mid-recording drops the recording and frees the microphone.
  useEffect(() => () => finish(false), [finish])

  return { status, levels, start, send: () => finish(true), cancel: () => finish(false), clearError: () => setStatus({ state: 'idle' }) }
}
