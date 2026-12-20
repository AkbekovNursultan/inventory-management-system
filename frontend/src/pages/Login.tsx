import { type FormEvent, useState } from 'react'
import { api, type User } from '../api'
import { Alert } from '../ui'

export function Login({ onLogin }: { onLogin: (user: User) => void }) {
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  const submit = (event: FormEvent) => {
    event.preventDefault()
    setError('')
    setBusy(true)
    api<User>('POST', '/auth/login', { username, password })
      .then(onLogin)
      .catch((e: Error) => { setError(e.message); setBusy(false) })
  }

  return (
    <main className="login">
      <div className="card">
        <p className="brand">Inventory</p>
        <h1>Sign in</h1>
        <Alert message={error} />
        <form className="stack" onSubmit={submit}>
          <label>Username<input id="username" autoComplete="username" autoFocus required value={username}
            onChange={(e) => setUsername(e.target.value)} /></label>
          <label>Password<input id="password" type="password" autoComplete="current-password" required
            value={password} onChange={(e) => setPassword(e.target.value)} /></label>
          <button id="sign-in" type="submit" disabled={busy}>{busy ? 'Signing in…' : 'Sign in'}</button>
        </form>
      </div>
    </main>
  )
}
