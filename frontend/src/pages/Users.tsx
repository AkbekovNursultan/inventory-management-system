import { type FormEvent, useState } from 'react'
import { api, type Account, type Role } from '../api'
import { useResource } from '../hooks'

export function Users() {
  const { items, error, run } = useResource<Account>('/admin/users')
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [role, setRole] = useState<Role>('MANAGER')

  const create = async (event: FormEvent) => {
    event.preventDefault()
    if (await run(() => api('POST', '/admin/users', { username, password, role }))) {
      setUsername('')
      setPassword('')
    }
  }

  return (
    <>
      <form onSubmit={create}>
        <label>Username<input id="new-username" required value={username}
          onChange={(e) => setUsername(e.target.value)} /></label>
        <label>Password (12+ characters)<input id="new-password" type="password" autoComplete="new-password"
          required minLength={12} value={password} onChange={(e) => setPassword(e.target.value)} /></label>
        <label>Role<select id="new-role" value={role} onChange={(e) => setRole(e.target.value as Role)}>
          <option value="MANAGER">Manager</option>
          <option value="ADMIN">Administrator</option>
        </select></label>
        <button id="create-user" type="submit">Create user</button>
      </form>
      {error && <p role="alert">{error}</p>}
      <table>
        <thead><tr><th>Username</th><th>Role</th><th>Status</th></tr></thead>
        <tbody>
          {items.map((account) => (
            <tr key={account.id} data-testid={`user-${account.username}`}>
              <td>{account.username}</td><td>{account.role}</td><td>{account.active ? 'Active' : 'Inactive'}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </>
  )
}
