import { type FormEvent, useState } from 'react'
import { api, type Location, type Product, type Receipt, type User } from '../api'
import { useResource } from '../hooks'

interface Line { productId: string; packagingId: string; amount: string }
const emptyLine: Line = { productId: '', packagingId: '', amount: '' }

export function Receipts({ user }: { user: User }) {
  const receipts = useResource<Receipt>('/inventory/receipts')
  const products = useResource<Product>('/catalog/products')
  const locations = useResource<Location>('/locations')
  const [locationId, setLocationId] = useState('')
  const [lines, setLines] = useState<Line[]>([emptyLine])

  const change = (index: number, patch: Partial<Line>) =>
    setLines(lines.map((line, i) => (i === index ? { ...line, ...patch } : line)))

  const save = async (event: FormEvent) => {
    event.preventDefault()
    const body = {
      locationId,
      lines: lines.map(({ productId, packagingId, amount }) => packagingId
        ? { productId, packagingId, packageCount: Number(amount) }
        : { productId, quantity: Number(amount) }),
    }
    if (await receipts.run(() => api('POST', '/inventory/receipts', body))) setLines([emptyLine])
  }
  const mayEdit = (receipt: Receipt) =>
    receipt.status === 'DRAFT' && (user.role === 'ADMIN' || receipt.createdById === user.id)
  const error = receipts.error || products.error || locations.error

  return (
    <>
      <form onSubmit={save}>
        <label>Location<select id="receipt-location" required value={locationId}
          onChange={(e) => setLocationId(e.target.value)}>
          <option value="">Choose a location</option>
          {locations.items.map((l) => <option key={l.id} value={l.id}>{l.name}</option>)}
        </select></label>
        {lines.map((line, index) => {
          const packagings = products.items.find((p) => p.id === line.productId)?.packagings ?? []
          return (
            <fieldset key={index}>
              <legend>Line {index + 1}</legend>
              <label>Product<select id={`line-product-${index}`} required value={line.productId}
                onChange={(e) => change(index, { productId: e.target.value, packagingId: '' })}>
                <option value="">Choose a product</option>
                {products.items.map((p) => <option key={p.id} value={p.id}>{p.sku} — {p.name}</option>)}
              </select></label>
              <label>Package<select id={`line-packaging-${index}`} value={line.packagingId}
                onChange={(e) => change(index, { packagingId: e.target.value })}>
                <option value="">Base unit</option>
                {packagings.map((p) => <option key={p.id} value={p.id}>{p.code} × {p.baseQuantity}</option>)}
              </select></label>
              <label>{line.packagingId ? 'Number of packages' : 'Quantity'}<input id={`line-amount-${index}`}
                type="number" required min={line.packagingId ? 1 : 0.001} step={line.packagingId ? 1 : 0.001}
                value={line.amount} onChange={(e) => change(index, { amount: e.target.value })} /></label>
              {lines.length > 1 && (
                <button type="button" onClick={() => setLines(lines.filter((_, i) => i !== index))}>Remove line</button>
              )}
            </fieldset>
          )
        })}
        <button type="button" id="add-line" onClick={() => setLines([...lines, emptyLine])}>Add line</button>
        <button id="save-draft" type="submit">Save draft</button>
      </form>
      {error && <p role="alert">{error}</p>}
      <table>
        <thead><tr><th>Location</th><th>Lines</th><th>Created by</th><th>Status</th><th>Actions</th></tr></thead>
        <tbody>
          {receipts.items.map((receipt) => (
            <tr key={receipt.id} data-testid={`receipt-${receipt.locationName}`}>
              <td>{receipt.locationName}</td>
              <td>{receipt.lines.map((l) => `${l.sku}: ${l.quantity} ${l.baseUnit}`).join(', ')}</td>
              <td>{receipt.createdByUsername}</td>
              <td className="status">{receipt.status}</td>
              <td>
                {mayEdit(receipt) && (
                  <>
                    <button className="post"
                      onClick={() => receipts.run(() => api('POST', `/inventory/receipts/${receipt.id}/post`))}>
                      Post</button>
                    <button className="delete"
                      onClick={() => receipts.run(() => api('DELETE', `/inventory/receipts/${receipt.id}`))}>
                      Delete</button>
                  </>
                )}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </>
  )
}
