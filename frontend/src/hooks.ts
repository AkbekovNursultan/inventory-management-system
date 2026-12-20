import { useCallback, useEffect, useRef, useState } from 'react'
import { api } from './api'

const message = (error: unknown) => (error instanceof Error ? error.message : String(error))

/** Loads a list and runs changes against it, one at a time. */
export function useResource<T>(path: string) {
  const [items, setItems] = useState<T[]>([])
  const [loading, setLoading] = useState(true)
  const [busy, setBusy] = useState(false)
  const [loadError, setLoadError] = useState('')
  const [actionError, setActionError] = useState('')
  const latest = useRef(0)
  const running = useRef(false)

  const reload = useCallback(async () => {
    const request = ++latest.current
    try {
      const data = await api<T[]>('GET', path)
      // a slow earlier request (typing in a search box) must not overwrite a newer one
      if (request !== latest.current) return
      setItems(data)
      setLoadError('')
    } catch (e) {
      if (request === latest.current) setLoadError(message(e))
    }
    if (request === latest.current) setLoading(false)
  }, [path])
  useEffect(() => { void reload() }, [reload])

  const run = useCallback(async (change: () => Promise<unknown>) => {
    if (running.current) return false
    running.current = true
    setBusy(true)
    setActionError('')
    let done = false
    try {
      await change()
      done = true
    } catch (e) {
      setActionError(message(e))
    }
    // reload after a failure too: it often means the list on screen is out of date
    await reload()
    running.current = false
    setBusy(false)
    return done
  }, [reload])

  const clearError = useCallback(() => setActionError(''), [])

  return { items, loading, busy, error: actionError || loadError, run, clearError }
}

export function useDebounced<T>(value: T, delayMs = 250) {
  const [debounced, setDebounced] = useState(value)
  useEffect(() => {
    const timer = setTimeout(() => setDebounced(value), delayMs)
    return () => clearTimeout(timer)
  }, [value, delayMs])
  return debounced
}
