import { useState } from 'react'
import { type Stock } from '../api'
import { useResource } from '../hooks'

export function StockView() {
  const [query, setQuery] = useState('')
  const { items, error } = useResource<Stock>(`/inventory/stock?query=${encodeURIComponent(query)}`)

  return (
    <>
      <label>Search by name or SKU<input id="stock-search" type="search" value={query}
        onChange={(e) => setQuery(e.target.value)} /></label>
      {error && <p role="alert">{error}</p>}
      <table>
        <thead><tr><th>SKU</th><th>Name</th><th>Total</th><th>By location</th><th>Level</th></tr></thead>
        <tbody>
          {items.map((stock) => (
            <tr key={stock.productId} data-testid={`stock-${stock.sku}`}>
              <td>{stock.sku}</td><td>{stock.name}</td>
              <td className="total">{stock.totalQuantity}</td>
              <td className="locations">
                {stock.locations.map((l) => `${l.locationName}: ${l.quantity}`).join(', ')}</td>
              <td>{stock.belowMinimum ? 'Low' : 'OK'}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </>
  )
}
