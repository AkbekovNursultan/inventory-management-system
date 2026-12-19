import { type FormEvent, useState } from 'react'
import { api, type Product, type Unit } from '../api'
import { useResource } from '../hooks'

const empty = { sku: '', name: '', category: '', minimum: '0', packCode: '', packSize: '' }

export function Products({ isAdmin }: { isAdmin: boolean }) {
  const { items, error, run } = useResource<Product>('/catalog/products?includeArchived=true')
  const [form, setForm] = useState(empty)
  const [unit, setUnit] = useState<Unit>('PIECE')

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
    if (await run(() => api('POST', '/catalog/products', body))) setForm(empty)
  }
  const toggleArchived = (product: Product) =>
    run(() => api('PATCH', `/catalog/products/${product.id}/${product.archived ? 'restore' : 'archive'}`))

  return (
    <>
      {isAdmin && (
        <form onSubmit={create}>
          <label>SKU<input id="product-sku" required maxLength={80} {...field('sku')} /></label>
          <label>Name<input id="product-name" required maxLength={200} {...field('name')} /></label>
          <label>Category<input id="product-category" required maxLength={120} {...field('category')} /></label>
          <label>Unit<select id="product-unit" value={unit} onChange={(e) => setUnit(e.target.value as Unit)}>
            <option value="PIECE">Piece</option>
            <option value="METRE">Metre</option>
          </select></label>
          <label>Minimum stock<input id="product-minimum" type="number" min="0" step="0.001" required
            {...field('minimum')} /></label>
          <label>Package code (optional)<input id="product-pack-code" maxLength={40} {...field('packCode')} /></label>
          <label>Units per package<input id="product-pack-size" type="number" min="0.001" step="0.001"
            required={form.packCode !== ''} {...field('packSize')} /></label>
          <button id="create-product" type="submit">Add product</button>
        </form>
      )}
      {error && <p role="alert">{error}</p>}
      <table>
        <thead><tr><th>SKU</th><th>Name</th><th>Category</th><th>Unit</th><th>Packages</th><th>Status</th>
          {isAdmin && <th>Actions</th>}</tr></thead>
        <tbody>
          {items.map((product) => (
            <tr key={product.id} data-testid={`product-${product.sku}`}>
              <td>{product.sku}</td><td>{product.name}</td><td>{product.category}</td><td>{product.unit}</td>
              <td>{product.packagings.map((p) => `${p.code} × ${p.baseQuantity}`).join(', ')}</td>
              <td className="status">{product.archived ? 'Archived' : 'Active'}</td>
              {isAdmin && (
                <td><button className="toggle" onClick={() => toggleArchived(product)}>
                  {product.archived ? 'Restore' : 'Archive'}</button></td>
              )}
            </tr>
          ))}
        </tbody>
      </table>
    </>
  )
}
