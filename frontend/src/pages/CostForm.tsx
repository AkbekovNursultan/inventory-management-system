import { type FormEvent, useState } from 'react'
import { type Currency, type Product, type ProductCost } from '../api'
import { money } from '../format'
import { Alert } from '../ui'

interface Props {
  product: Product
  current?: ProductCost
  busy: boolean
  error: string
  onSave: (body: object) => void
  onCancel: () => void
}

/** Cost of one piece or metre: original price plus shipping by mass. */
export function CostForm({ product, current, busy, error, onSave, onCancel }: Props) {
  const text = (value?: number) => (value === undefined ? '' : String(value))
  const [amount, setAmount] = useState(text(current?.originalAmount))
  const [currency, setCurrency] = useState<Currency>(current?.originalCurrency ?? 'CNY')
  const [mass, setMass] = useState(text(current?.massKg))
  const [coefficient, setCoefficient] = useState(text(current?.freightCoefficient))
  const [freightCurrency, setFreightCurrency] = useState<Currency>(current?.freightCurrency ?? 'USD')
  const [rates, setRates] = useState<Record<string, string>>(() => {
    const known: Record<string, string> = { USD: '', CNY: '' }
    if (current) {
      known[current.originalCurrency] = String(current.originalRate)
      known[current.freightCurrency] = String(current.freightRate)
    }
    return known
  })

  const unit = product.unit === 'METRE' ? 'metre' : 'piece'
  // one field per foreign currency in use, so the same currency never gets two different rates
  const needed = [...new Set([currency, freightCurrency])].filter((c) => c !== 'KGS')
  const original = Number(amount) * (currency === 'KGS' ? 1 : Number(rates[currency]))
  const shipping = Number(mass) * Number(coefficient) * Number(rates[freightCurrency])

  const submit = (event: FormEvent) => {
    event.preventDefault()
    onSave({
      originalAmount: Number(amount), originalCurrency: currency,
      originalRate: currency === 'KGS' ? null : Number(rates[currency]),
      massKg: Number(mass), freightCoefficient: Number(coefficient),
      freightCurrency, freightRate: Number(rates[freightCurrency]),
    })
  }

  return (
    <form className="grid" onSubmit={submit}>
      <p className="hint full">Cost of one {unit} of {product.name}. Saving keeps the earlier entries as history.</p>
      <label>Original price<input id="cost-amount" type="number" min="0" step="0.0001" required
        value={amount} onChange={(e) => setAmount(e.target.value)} /></label>
      <label>Price currency<select id="cost-currency" value={currency}
        onChange={(e) => setCurrency(e.target.value as Currency)}>
        <option value="CNY">Yuan (CNY)</option>
        <option value="USD">Dollar (USD)</option>
        <option value="KGS">Som (KGS)</option>
      </select></label>
      <label>Mass, kg per {unit}<input id="cost-mass" type="number" min="0" step="0.000001" required
        value={mass} onChange={(e) => setMass(e.target.value)} /></label>
      <label>Cargo price per kg<input id="cost-coefficient" type="number" min="0" step="0.0001" required
        value={coefficient} onChange={(e) => setCoefficient(e.target.value)} /></label>
      <label>Cargo currency<select id="cost-freight-currency" value={freightCurrency}
        onChange={(e) => setFreightCurrency(e.target.value as Currency)}>
        <option value="USD">Dollar (USD)</option>
        <option value="CNY">Yuan (CNY)</option>
      </select></label>
      {needed.map((code) => (
        <label key={code}>Today's rate, KGS per 1 {code}<input id={`cost-rate-${code.toLowerCase()}`}
          type="number" min="0.0001" step="0.0001" required value={rates[code]}
          onChange={(e) => setRates({ ...rates, [code]: e.target.value })} /></label>
      ))}
      <p id="cost-preview" className="summary full">Original {money(original)} + shipping {money(shipping)} = about{' '}
        <strong>{money(original + shipping)} KGS</strong></p>
      <div className="full"><Alert message={error} /></div>
      <div className="form-actions full">
        <button type="button" className="secondary" onClick={onCancel}>Cancel</button>
        <button id="save-cost" type="submit" disabled={busy}>Save cost</button>
      </div>
    </form>
  )
}
