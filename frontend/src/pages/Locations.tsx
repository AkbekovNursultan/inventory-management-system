import { type FormEvent, useState } from 'react'
import { api, type Location } from '../api'
import { useResource } from '../hooks'
import { Alert, Badge, Card, DataTable, notify, PageHeader } from '../ui'

export function Locations({ isAdmin }: { isAdmin: boolean }) {
  const { items, loading, busy, error, run } = useResource<Location>('/locations?includeInactive=true')
  const [name, setName] = useState('')

  const create = async (event: FormEvent) => {
    event.preventDefault()
    if (await run(() => api('POST', '/locations', { name }))) {
      setName('')
      notify(`Location “${name}” added`)
    }
  }
  const setActive = async (location: Location) => {
    if (await run(() => api('PATCH', `/locations/${location.id}/status`, { active: !location.active }))) {
      notify(`Location “${location.name}” ${location.active ? 'deactivated' : 'activated'}`)
    }
  }

  return (
    <>
      <PageHeader title="Locations" description="Warehouses and shops that hold stock." />
      <Alert message={error} />
      {isAdmin && (
        <Card title="Add location">
          <form className="row" onSubmit={create}>
            <label>Name<input id="location-name" required maxLength={160} value={name}
              onChange={(e) => setName(e.target.value)} /></label>
            <button id="create-location" type="submit" disabled={busy}>Add location</button>
          </form>
        </Card>
      )}
      <Card title="All locations">
        <DataTable loading={loading} empty="No storage locations yet."
          columns={['Name', 'Status', ...(isAdmin ? ['Actions'] : [])]}>
          {items.map((location) => (
            <tr key={location.id} data-testid={`location-${location.name}`}
              className={location.active ? undefined : 'muted'}>
              <td data-label="Name"><strong>{location.name}</strong></td>
              <td data-label="Status" className="status">
                <Badge tone={location.active ? 'good' : 'neutral'}>{location.active ? 'Active' : 'Inactive'}</Badge>
              </td>
              {isAdmin && (
                <td data-label="Actions">
                  <div className="actions">
                    <button className="secondary toggle" disabled={busy} onClick={() => setActive(location)}>
                      {location.active ? 'Deactivate' : 'Activate'}</button>
                  </div>
                </td>
              )}
            </tr>
          ))}
        </DataTable>
      </Card>
    </>
  )
}
