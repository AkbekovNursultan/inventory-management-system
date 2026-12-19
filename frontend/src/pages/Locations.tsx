import { type FormEvent, useState } from 'react'
import { api, type Location } from '../api'
import { useResource } from '../hooks'

export function Locations({ isAdmin }: { isAdmin: boolean }) {
  const { items, error, run } = useResource<Location>('/locations?includeInactive=true')
  const [name, setName] = useState('')

  const create = async (event: FormEvent) => {
    event.preventDefault()
    if (await run(() => api('POST', '/locations', { name }))) setName('')
  }
  const setActive = (location: Location) =>
    run(() => api('PATCH', `/locations/${location.id}/status`, { active: !location.active }))

  return (
    <>
      {isAdmin && (
        <form onSubmit={create}>
          <label>Name<input id="location-name" required maxLength={160} value={name}
            onChange={(e) => setName(e.target.value)} /></label>
          <button id="create-location" type="submit">Add location</button>
        </form>
      )}
      {error && <p role="alert">{error}</p>}
      <table>
        <thead><tr><th>Name</th><th>Status</th>{isAdmin && <th>Actions</th>}</tr></thead>
        <tbody>
          {items.map((location) => (
            <tr key={location.id} data-testid={`location-${location.name}`}>
              <td>{location.name}</td>
              <td className="status">{location.active ? 'Active' : 'Inactive'}</td>
              {isAdmin && (
                <td><button className="toggle" onClick={() => setActive(location)}>
                  {location.active ? 'Deactivate' : 'Activate'}</button></td>
              )}
            </tr>
          ))}
        </tbody>
      </table>
    </>
  )
}
