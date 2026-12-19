import { useCallback, useEffect, useState } from 'react'
import { api } from './api'

const message = (error: unknown) => (error instanceof Error ? error.message : String(error))

/** Loads a list and runs changes against it, keeping the last error for display. */
export function useResource<T>(path: string) {
  const [items, setItems] = useState<T[]>([])
  const [error, setError] = useState('')

  const reload = useCallback(
    () => api<T[]>('GET', path).then(setItems).catch((e) => setError(message(e))),
    [path],
  )
  useEffect(() => { void reload() }, [reload])

  const run = useCallback(async (change: () => Promise<unknown>) => {
    setError('')
    try {
      await change()
      await reload()
      return true
    } catch (e) {
      setError(message(e))
      return false
    }
  }, [reload])

  return { items, error, run }
}
