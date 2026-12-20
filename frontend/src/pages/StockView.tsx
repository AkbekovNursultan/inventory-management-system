import { useState } from 'react'
import { type Stock } from '../api'
import { quantity, unitName } from '../format'
import { useDebounced, useResource } from '../hooks'
import { Alert, Badge, Card, DataTable, PageHeader } from '../ui'

export function StockView() {
  const [query, setQuery] = useState('')
  const [category, setCategory] = useState('')
  const [lowOnly, setLowOnly] = useState(false)
  const search = useDebounced(query)
  const { items, loading, error } = useResource<Stock>(`/inventory/stock?query=${encodeURIComponent(search)}`)

  // the chosen category stays listed even when the search leaves it with no products
  const categories = [...new Set([...items.map((s) => s.category), category].filter(Boolean))].sort()
  const inCategory = items.filter((s) => !category || s.category === category)
  const lowCount = inCategory.filter((s) => s.belowMinimum).length
  const shown = lowOnly ? inCategory.filter((s) => s.belowMinimum) : inCategory

  return (
    <>
      <PageHeader title="Stock" description="Quantities on hand across all storage locations." />
      <Alert message={error} />
      <Card title="Balances" actions={
        <>
          <label>Search by name or SKU<input id="stock-search" type="search" value={query}
            onChange={(e) => setQuery(e.target.value)} /></label>
          <label>Category<select id="stock-category" value={category} onChange={(e) => setCategory(e.target.value)}>
            <option value="">All categories</option>
            {categories.map((name) => <option key={name}>{name}</option>)}
          </select></label>
          <label className="check"><input id="stock-low-only" type="checkbox" checked={lowOnly}
            onChange={(e) => setLowOnly(e.target.checked)} />Low stock only ({lowCount})</label>
        </>
      }>
        <DataTable loading={loading}
          empty={query || category || lowOnly ? 'No products match these filters.' : 'No products yet.'}
          columns={['Product', 'Category', { label: 'Total', numeric: true }, 'Unit', 'By location',
            { label: 'To order', numeric: true }, 'Level']}>
          {shown.map((stock) => (
            <tr key={stock.productId} data-testid={`stock-${stock.sku}`}>
              <td data-label="Product">
                <div><strong>{stock.name}</strong><small>{stock.sku}</small></div>
              </td>
              <td data-label="Category">{stock.category}</td>
              <td data-label="Total" className="numeric total">{quantity(stock.totalQuantity)}</td>
              <td data-label="Unit">{unitName[stock.unit]}</td>
              <td data-label="By location" className="locations">
                {stock.locations.length === 0 ? '—' : (
                  <div className="chips">
                    {stock.locations.map((l) => (
                      <span key={l.locationId} className="chip">{l.locationName}: {quantity(l.quantity)}</span>
                    ))}
                  </div>
                )}
              </td>
              <td data-label="To order" className="numeric">
                {stock.suggestedOrderQuantity > 0 ? quantity(stock.suggestedOrderQuantity) : '—'}
              </td>
              <td data-label="Level">
                <Badge tone={stock.belowMinimum ? 'warn' : 'good'}>{stock.belowMinimum ? 'Low' : 'OK'}</Badge>
              </td>
            </tr>
          ))}
        </DataTable>
      </Card>
    </>
  )
}
