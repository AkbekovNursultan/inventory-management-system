import { type FormEvent, useState } from 'react'
import { api, type Account, type Role } from '../api'
import { dateTime } from '../format'
import { useResource } from '../hooks'
import { Alert, Badge, Card, DataTable, notify, PageHeader } from '../ui'

export function Users() {
  const { items, loading, busy, error, run } = useResource<Account>('/admin/users')
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [role, setRole] = useState<Role>('MANAGER')

  const create = async (event: FormEvent) => {
    event.preventDefault()
    if (await run(() => api('POST', '/admin/users', { username, password, role }))) {
      setUsername('')
      setPassword('')
      notify(`User ${username.trim()} created`)
    }
  }

  return (
    <>
      <PageHeader title="Users" description="Accounts that can sign in, and what each one may do." />
      <Alert message={error} />
      <Card title="Create user">
        <form className="grid" onSubmit={create}>
          <label>Username<input id="new-username" autoComplete="off" required maxLength={100} value={username}
            onChange={(e) => setUsername(e.target.value)} /></label>
          <label>Password (12+ characters)<input id="new-password" type="password" autoComplete="new-password"
            required minLength={12} maxLength={72} value={password}
            onChange={(e) => setPassword(e.target.value)} /></label>
          <label>Role<select id="new-role" value={role} onChange={(e) => setRole(e.target.value as Role)}>
            <option value="MANAGER">Manager</option>
            <option value="ADMIN">Administrator</option>
          </select></label>
          <div className="form-actions">
            <button id="create-user" type="submit" disabled={busy}>Create user</button>
          </div>
        </form>
      </Card>
      <Card title="All users">
        <DataTable loading={loading} empty="No users yet." columns={['Username', 'Role', 'Status', 'Created']}>
          {items.map((account) => (
            <tr key={account.id} data-testid={`user-${account.username}`}
              className={account.active ? undefined : 'muted'}>
              <td data-label="Username"><strong>{account.username}</strong></td>
              <td data-label="Role">{account.role === 'ADMIN' ? 'Administrator' : 'Manager'}</td>
              <td data-label="Status">
                <Badge tone={account.active ? 'good' : 'neutral'}>{account.active ? 'Active' : 'Inactive'}</Badge>
              </td>
              <td data-label="Created">{dateTime(account.createdAt)}</td>
            </tr>
          ))}
        </DataTable>
      </Card>
    </>
  )
}
