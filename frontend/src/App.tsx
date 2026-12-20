import { useEffect, useState } from 'react'
import { api, setSessionLostHandler, type User } from './api'
import { Locations } from './pages/Locations'
import { Login } from './pages/Login'
import { Products } from './pages/Products'
import { Receipts } from './pages/Receipts'
import { StockView } from './pages/StockView'
import { Users } from './pages/Users'
import { Toaster } from './ui'

const pages = ['Stock', 'Products', 'Locations', 'Receipts', 'Users'] as const
type Page = (typeof pages)[number]

const hashOf = (page: Page) => `#/${page.toLowerCase()}`

/** The page lives in the address, so reload, back and bookmarks work. */
function useHash() {
  const [hash, setHash] = useState(window.location.hash)
  useEffect(() => {
    const update = () => setHash(window.location.hash)
    window.addEventListener('hashchange', update)
    return () => window.removeEventListener('hashchange', update)
  }, [])
  return hash
}

export function App() {
  const [user, setUser] = useState<User | null>()
  const hash = useHash()

  useEffect(() => {
    setSessionLostHandler(() => setUser(null))
    api<User>('GET', '/auth/me').then(setUser).catch(() => setUser(null))
  }, [])

  const isAdmin = user?.role === 'ADMIN'
  const allowed = pages.filter((name) => name !== 'Users' || isAdmin)
  const page = allowed.find((name) => hashOf(name) === hash) ?? 'Stock'

  useEffect(() => { document.title = user ? `${page} · Inventory` : 'Sign in · Inventory' }, [user, page])

  if (user === undefined) return <p className="placeholder">Loading…</p>
  if (user === null) {
    return <Login onLogin={(signedIn) => { window.location.hash = hashOf('Stock'); setUser(signedIn) }} />
  }

  const signOut = () => api('POST', '/auth/logout').finally(() => setUser(null))

  return (
    <>
      <header className="app-header">
        <div className="app-bar">
          <span className="brand">Inventory</span>
          <nav aria-label="Main">
            {allowed.map((name) => (
              <a key={name} id={`nav-${name.toLowerCase()}`} href={hashOf(name)}
                aria-current={page === name ? 'page' : undefined}>{name}</a>
            ))}
          </nav>
          <div className="account">
            <span id="current-user">{user.username}</span>
            <span id="current-role" className="badge badge-neutral">{user.role}</span>
            <button id="sign-out" className="secondary" onClick={signOut}>Sign out</button>
          </div>
        </div>
      </header>
      <main>
        {page === 'Stock' && <StockView />}
        {page === 'Products' && <Products isAdmin={isAdmin} />}
        {page === 'Locations' && <Locations isAdmin={isAdmin} />}
        {page === 'Receipts' && <Receipts user={user} />}
        {page === 'Users' && <Users />}
      </main>
      <Toaster />
    </>
  )
}
