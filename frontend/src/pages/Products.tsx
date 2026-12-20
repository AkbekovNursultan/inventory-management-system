import { type FormEvent, useState } from 'react'
import { api, type Product, type ProductCost, type Unit } from '../api'
import { money, quantity, quantityStep, unitName } from '../format'
import { useResource } from '../hooks'
import { Alert, Badge, Card, DataTable, Modal, notify, PageHeader } from '../ui'
import { CostForm } from './CostForm'

const empty = { sku: '', name: '', category: '', minimum: '0', packCode: '', packSize: '' }

export function Products({ isAdmin }: { isAdmin: boolean }) {
  const products = useResource<Product>('/catalog/products?includeArchived=true')
  const costs = useResource<ProductCost>('/catalog/product-costs')
  const [form, setForm] = useState(empty)
  const [unit, setUnit] = useState<Unit>('PIECE')
  const [costing, setCosting] = useState<Product>()
  const [filter, setFilter] = useState('')

  const field = (key: keyof typeof empty) => ({
    value: form[key],
    onChange: (e: { target: { value: string } }) => setForm({ ...form, [key]: e.target.value }),
  })

  const create = async (event: FormEvent) => {
    event.preventDefault()
    const packagings = form.packCode
      ? [{ code: form.packCode, name: form.packCode, baseQuantity: Number(form.packSize) }]
      : []
    const body = { sku: form.sku, name: form.name, category: form.category, unit,
      minimumQuantity: Number(form.minimum), packagings }
    if (await products.run(() => api('POST', '/catalog/products', body))) {
      setForm(empty)
      notify(`Product ${body.sku} added`)
    }
  }
  const toggleArchived = async (product: Product) => {
    const action = product.archived ? 'restore' : 'archive'
    if (await products.run(() => api('PATCH', `/catalog/products/${product.id}/${action}`))) {
      notify(`Product ${product.sku} ${action}d`)
    }
  }
  const saveCost = async (product: Product, body: object) => {
    if (await costs.run(() => api('POST', `/catalog/products/${product.id}/costs`, body))) {
      setCosting(undefined)
      notify(`Cost of ${product.sku} saved`)
    }
  }
  const openCost = (product: Product) => {
    costs.clearError()
    setCosting(product)
  }

  const needle = filter.trim().toLowerCase()
  const shown = products.items.filter((p) =>
    [p.sku, p.name, p.category].some((text) => text.toLowerCase().includes(needle)))

  return (
    <>
      <PageHeader title="Products" description="The catalogue, with the current cost of one piece or metre in KGS." />
      <Alert message={products.error || (costing ? '' : costs.error)} />
      {isAdmin && (
        <Card title="Add product">
          <form className="grid" onSubmit={create}>
            <label>SKU<input id="product-sku" required maxLength={80} {...field('sku')} /></label>
            <label className="wide">Name<input id="product-name" required maxLength={200} {...field('name')} /></label>
            <label>Category<input id="product-category" required maxLength={120} list="product-categories"
              {...field('category')} /></label>
            <datalist id="product-categories">
              {[...new Set(products.items.map((p) => p.category))].map((c) => <option key={c} value={c} />)}
            </datalist>
            <label>Unit<select id="product-unit" value={unit} onChange={(e) => setUnit(e.target.value as Unit)}>
              <option value="PIECE">Piece</option>
              <option value="METRE">Metre</option>
            </select></label>
            <label>Minimum stock<input id="product-minimum" type="number" min="0" step={quantityStep(unit)} required
              {...field('minimum')} /></label>
            <label>Package code (optional)<input id="product-pack-code" maxLength={40} placeholder="e.g. BOX"
              required={form.packSize !== ''} {...field('packCode')} /></label>
            <label>Units per package<input id="product-pack-size" type="number" min={quantityStep(unit)}
              step={quantityStep(unit)} required={form.packCode !== ''} {...field('packSize')} /></label>
            <div className="form-actions">
              <button id="create-product" type="submit" disabled={products.busy}>Add product</button>
            </div>
          </form>
        </Card>
      )}
      <Card title="Catalogue" actions={
        <label>Filter<input id="product-filter" type="search" placeholder="SKU, name or category"
          value={filter} onChange={(e) => setFilter(e.target.value)} /></label>
      }>
        <DataTable loading={products.loading}
          empty={needle ? 'No products match this filter.' : 'No products yet.'}
          columns={['Product', 'Unit', { label: 'Minimum', numeric: true }, { label: 'Original, KGS', numeric: true },
            { label: 'Shipping, KGS', numeric: true }, { label: 'Total, KGS', numeric: true }, 'Status',
            ...(isAdmin ? ['Actions'] : [])]}>
          {shown.map((product) => {
            const cost = costs.items.find((c) => c.productId === product.id)
            return (
              <tr key={product.id} data-testid={`product-${product.sku}`}
                className={product.archived ? 'muted' : undefined}>
                <td data-label="Product">
                  <div><strong>{product.name}</strong><small>{product.sku} · {product.category}</small></div>
                </td>
                <td data-label="Unit">
                  <div>{unitName[product.unit]}
                    <small>{product.packagings.map((p) => `${p.code} × ${quantity(p.baseQuantity)}`).join(', ')}</small>
                  </div>
                </td>
                <td data-label="Minimum" className="numeric">{quantity(product.minimumQuantity)}</td>
                <td data-label="Original, KGS" className="numeric cost-original">
                  {cost ? money(cost.originalCostKgs) : '—'}</td>
                <td data-label="Shipping, KGS" className="numeric cost-shipping">
                  {cost ? money(cost.shippingCostKgs) : '—'}</td>
                <td data-label="Total, KGS" className="numeric cost-total">
                  {cost ? money(cost.totalCostKgs) : '—'}</td>
                <td data-label="Status" className="status">
                  <Badge tone={product.archived ? 'neutral' : 'good'}>{product.archived ? 'Archived' : 'Active'}</Badge>
                </td>
                {isAdmin && (
                  <td data-label="Actions">
                    <div className="actions">
                      <button className="secondary set-cost" onClick={() => openCost(product)}>Set cost</button>
                      <button className="secondary toggle" disabled={products.busy}
                        onClick={() => toggleArchived(product)}>{product.archived ? 'Restore' : 'Archive'}</button>
                    </div>
                  </td>
                )}
              </tr>
            )
          })}
        </DataTable>
      </Card>
      {costing && (
        <Modal title={`Cost of ${costing.sku}`} onClose={() => setCosting(undefined)}>
          <CostForm key={costing.id} product={costing} busy={costs.busy} error={costs.error}
            current={costs.items.find((c) => c.productId === costing.id)}
            onCancel={() => setCosting(undefined)}
            onSave={(body) => void saveCost(costing, body)} />
        </Modal>
      )}
    </>
  )
}
