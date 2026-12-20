export type Role = 'ADMIN' | 'MANAGER'
export type Unit = 'PIECE' | 'METRE'

export interface User { id: string; username: string; role: Role }
export interface Account extends User { active: boolean; createdAt: string }
export interface Packaging { id: string; code: string; name: string; baseQuantity: number }
export interface Product {
  id: string; sku: string; name: string; category: string; unit: Unit
  minimumQuantity: number; archived: boolean; packagings: Packaging[]
}
export type Currency = 'KGS' | 'USD' | 'CNY'
export interface ProductCost {
  productId: string; originalAmount: number; originalCurrency: Currency; originalRate: number
  massKg: number; freightCoefficient: number; freightCurrency: Currency; freightRate: number
  originalCostKgs: number; shippingCostKgs: number; totalCostKgs: number
}
export interface Location { id: string; name: string; active: boolean }
export interface ReceiptLine { lineNumber: number; sku: string; quantity: number; baseUnit: Unit }
export interface Receipt {
  id: string; status: 'DRAFT' | 'POSTED'; locationName: string
  createdById: string; createdByUsername: string; createdAt: string; lines: ReceiptLine[]
}
export interface Stock {
  productId: string; sku: string; name: string; category: string; unit: Unit
  totalQuantity: number; belowMinimum: boolean; suggestedOrderQuantity: number
  locations: { locationId: string; locationName: string; quantity: number }[]
}

export class ApiError extends Error {
  constructor(readonly status: number, message: string) {
    super(message)
  }
}

let onSessionLost = () => {}
export const setSessionLostHandler = (handler: () => void) => { onSessionLost = handler }

export async function api<T>(method: string, path: string, body?: unknown): Promise<T> {
  const headers: Record<string, string> = {}
  if (body !== undefined) headers['Content-Type'] = 'application/json'
  if (method !== 'GET') {
    // Ask for the token before each change, so the header always matches the current cookie.
    headers['X-XSRF-TOKEN'] = (await api<{ token: string }>('GET', '/auth/csrf')).token
  }

  const response = await fetch(`/api/v1${path}`, {
    method, headers, body: body === undefined ? undefined : JSON.stringify(body),
  }).catch(() => {
    throw new ApiError(0, 'Cannot reach the server. Check your connection and try again.')
  })
  const text = await response.text()
  const data = text.startsWith('{') || text.startsWith('[') ? JSON.parse(text) : undefined
  if (!response.ok) {
    if (response.status === 401 && path !== '/auth/login') onSessionLost()
    const fallback = response.status >= 500
      ? `The server could not complete the request (${response.status}). Try again.`
      : `Request failed (${response.status})`
    throw new ApiError(response.status, data?.detail ?? data?.error ?? fallback)
  }
  return data as T
}
