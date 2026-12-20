import { type FormEvent, useRef, useState } from 'react'
import { api, type Location, type Product, type Receipt, type User } from '../api'
import { dateTime, quantity, quantityStep } from '../format'
import { useResource } from '../hooks'
import { Alert, Badge, Card, ConfirmDialog, DataTable, notify, PageHeader } from '../ui'

interface Line { key: number; productId: string; packagingId: string; amount: string }
const emptyLine = (key: number): Line => ({ key, productId: '', packagingId: '', amount: '' })

export function Receipts({ user }: { user: User }) {
  const receipts = useResource<Receipt>('/inventory/receipts')
  const products = useResource<Product>('/catalog/products')
  const locations = useResource<Location>('/locations')
  const [locationId, setLocationId] = useState('')
  const [lines, setLines] = useState<Line[]>([emptyLine(0)])
  const [pending, setPending] = useState<{ action: 'post' | 'delete'; receipt: Receipt }>()
  const nextKey = useRef(1)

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
    if (await receipts.run(() => api('POST', '/inventory/receipts', body))) {
      setLines([emptyLine(nextKey.current++)])
      notify('Draft saved. Stock changes when you post it.')
    }
  }
  const confirm = async () => {
    if (!pending) return
    const { action, receipt } = pending
    const done = await receipts.run(() => action === 'post'
      ? api('POST', `/inventory/receipts/${receipt.id}/post`)
      : api('DELETE', `/inventory/receipts/${receipt.id}`))
    setPending(undefined)
    if (done) notify(action === 'post' ? `Receipt posted to ${receipt.locationName}` : 'Draft deleted')
  }

  const mayEdit = (receipt: Receipt) =>
    receipt.status === 'DRAFT' && (user.role === 'ADMIN' || receipt.createdById === user.id)
  // drafts still need work, so they come first
  const sorted = [...receipts.items].sort((a, b) =>
    Number(a.status === 'POSTED') - Number(b.status === 'POSTED') || b.createdAt.localeCompare(a.createdAt))
  const missing = [
    !locations.loading && locations.items.length === 0 && 'an active storage location',
    !products.loading && products.items.length === 0 && 'a product',
  ].filter(Boolean).join(' and ')

  return (
    <>
      <PageHeader title="Receipts" description="Record delivered goods. Stock changes only when a receipt is posted." />
      <Alert message={receipts.error || products.error || locations.error} />
      <Card title="New receipt">
        {missing && <p className="hint">A receipt needs {missing}. An administrator can add it.</p>}
        <form className="stack" onSubmit={save}>
          <label className="narrow-field">Location<select id="receipt-location" required value={locationId}
            onChange={(e) => setLocationId(e.target.value)}>
            <option value="">Choose a location</option>
            {locations.items.map((l) => <option key={l.id} value={l.id}>{l.name}</option>)}
          </select></label>
          {lines.map((line, index) => {
            const product = products.items.find((p) => p.id === line.productId)
            const packaging = product?.packagings.find((p) => p.id === line.packagingId)
            const unit = product?.unit.toLowerCase()
            return (
              <fieldset key={line.key} className="line">
                <legend>Line {index + 1}</legend>
                <label>Product<select id={`line-product-${index}`} required value={line.productId}
                  onChange={(e) => change(index, { productId: e.target.value, packagingId: '' })}>
                  <option value="">Choose a product</option>
                  {products.items.map((p) => <option key={p.id} value={p.id}>{p.sku} — {p.name}</option>)}
                </select></label>
                <label>Package<select id={`line-packaging-${index}`} value={line.packagingId}
                  onChange={(e) => change(index, { packagingId: e.target.value })}>
                  <option value="">Base unit{unit ? ` (${unit})` : ''}</option>
                  {product?.packagings.map((p) =>
                    <option key={p.id} value={p.id}>{p.code} × {quantity(p.baseQuantity)}</option>)}
                </select></label>
                <label>{line.packagingId ? 'Number of packages' : 'Quantity'}<input id={`line-amount-${index}`}
                  type="number" required min={line.packagingId ? 1 : quantityStep(product?.unit)}
                  step={line.packagingId ? 1 : quantityStep(product?.unit)}
                  value={line.amount} onChange={(e) => change(index, { amount: e.target.value })} /></label>
                <p className="hint">
                  {packaging && Number(line.amount) > 0
                    ? `= ${quantity(Number(line.amount) * packaging.baseQuantity)} ${unit}` : ''}
                </p>
                {lines.length > 1 && (
                  <button type="button" className="secondary" aria-label={`Remove line ${index + 1}`}
                    onClick={() => setLines(lines.filter((_, i) => i !== index))}>Remove</button>
                )}
              </fieldset>
            )
          })}
          <div className="form-actions">
            <button type="button" id="add-line" className="secondary"
              onClick={() => setLines([...lines, emptyLine(nextKey.current++)])}>Add line</button>
            <button id="save-draft" type="submit" disabled={receipts.busy}>Save draft</button>
          </div>
        </form>
      </Card>
      <Card title="Receipt history">
        <DataTable loading={receipts.loading} empty="No receipts yet."
          columns={['Location', 'Lines', 'Created', 'Status', 'Actions']}>
          {sorted.map((receipt) => (
            <tr key={receipt.id} data-testid={`receipt-${receipt.locationName}`}>
              <td data-label="Location"><strong>{receipt.locationName}</strong></td>
              <td data-label="Lines">
                <ul className="plain">
                  {receipt.lines.map((l) =>
                    <li key={l.lineNumber}>{l.sku}: {quantity(l.quantity)} {l.baseUnit}</li>)}
                </ul>
              </td>
              <td data-label="Created">
                <div>{dateTime(receipt.createdAt)}<small>by {receipt.createdByUsername}</small></div>
              </td>
              <td data-label="Status" className="status">
                <Badge tone={receipt.status === 'DRAFT' ? 'warn' : 'good'}>{receipt.status}</Badge>
              </td>
              <td data-label="Actions">
                {mayEdit(receipt) && (
                  <div className="actions">
                    <button className="post" disabled={receipts.busy}
                      onClick={() => setPending({ action: 'post', receipt })}>Post</button>
                    <button className="secondary delete" disabled={receipts.busy}
                      onClick={() => setPending({ action: 'delete', receipt })}>Delete</button>
                  </div>
                )}
              </td>
            </tr>
          ))}
        </DataTable>
      </Card>
      {pending && (
        <ConfirmDialog busy={receipts.busy} onConfirm={confirm} onCancel={() => setPending(undefined)}
          title={pending.action === 'post' ? 'Post this receipt?' : 'Delete this draft?'}
          confirmLabel={pending.action === 'post' ? 'Post receipt' : 'Delete draft'}
          danger={pending.action === 'delete'}>
          <p>{pending.action === 'post'
            ? `Stock at ${pending.receipt.locationName} will increase. A posted receipt cannot be edited or deleted.`
            : `The draft for ${pending.receipt.locationName} will be removed. Stock is not affected.`}</p>
          <ul>
            {pending.receipt.lines.map((l) =>
              <li key={l.lineNumber}>{l.sku}: {quantity(l.quantity)} {l.baseUnit}</li>)}
          </ul>
        </ConfirmDialog>
      )}
    </>
  )
}
