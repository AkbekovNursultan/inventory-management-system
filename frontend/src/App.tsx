import { type FormEvent, useEffect, useState } from 'react'
import { api, setSessionLostHandler, type User } from './api'
import { Locations } from './pages/Locations'
import { Products } from './pages/Products'
import { Receipts } from './pages/Receipts'
import { StockView } from './pages/StockView'
import { Users } from './pages/Users'

const pages = ['Stock', 'Products', 'Locations', 'Receipts', 'Users'] as const
type Page = (typeof pages)[number]

export function App() {
  const [user, setUser] = useState<User | null>()
  const [page, setPage] = useState<Page>('Stock')

  useEffect(() => {
    setSessionLostHandler(() => setUser(null))
    api<User>('GET', '/auth/me').then(setUser).catch(() => setUser(null))
  }, [])

  if (user === undefined) return <p>Loading…</p>
  if (user === null) return <Login onLogin={(signedIn) => { setPage('Stock'); setUser(signedIn) }} />

  const isAdmin = user.role === 'ADMIN'
  const signOut = () => api('POST', '/auth/logout').finally(() => setUser(null))

  return (
    <>
      <header>
        <nav aria-label="Main">
          {pages.filter((name) => name !== 'Users' || isAdmin).map((name) => (
            <button key={name} id={`nav-${name.toLowerCase()}`} aria-current={page === name ? 'page' : undefined}
              onClick={() => setPage(name)}>{name}</button>
          ))}
        </nav>
        <p><span id="current-user">{user.username}</span> (<span id="current-role">{user.role}</span>)
          <button id="sign-out" onClick={signOut}>Sign out</button></p>
      </header>
      <main>
        <h1>{page}</h1>
        {page === 'Stock' && <StockView />}
        {page === 'Products' && <Products isAdmin={isAdmin} />}
        {page === 'Locations' && <Locations isAdmin={isAdmin} />}
        {page === 'Receipts' && <Receipts user={user} />}
        {page === 'Users' && isAdmin && <Users />}
      </main>
    </>
  )
}

function Login({ onLogin }: { onLogin: (user: User) => void }) {
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState('')

  const submit = (event: FormEvent) => {
    event.preventDefault()
    setError('')
    api<User>('POST', '/auth/login', { username, password }).then(onLogin).catch((e: Error) => setError(e.message))
  }

  return (
    <main className="login">
      <h1>Sign in</h1>
      <form onSubmit={submit}>
        <label>Username<input id="username" autoComplete="username" required value={username}
          onChange={(e) => setUsername(e.target.value)} /></label>
        <label>Password<input id="password" type="password" autoComplete="current-password" required
          value={password} onChange={(e) => setPassword(e.target.value)} /></label>
        <button id="sign-in" type="submit">Sign in</button>
      </form>
      {error && <p role="alert">{error}</p>}
    </main>
  )
}
