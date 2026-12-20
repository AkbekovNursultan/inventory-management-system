import { type Unit } from './api'

const quantityFormat = new Intl.NumberFormat('en-US', { maximumFractionDigits: 3 })
const moneyFormat = new Intl.NumberFormat('en-US', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
const dateFormat = new Intl.DateTimeFormat('en-GB', { dateStyle: 'medium', timeStyle: 'short' })

export const quantity = (value: number) => quantityFormat.format(value)
export const money = (value: number) => moneyFormat.format(value)
export const dateTime = (iso: string) => dateFormat.format(new Date(iso))

export const unitName: Record<Unit, string> = { PIECE: 'Piece', METRE: 'Metre' }

/** Pieces are counted whole; metres go down to millimetres. */
export const quantityStep = (unit?: Unit) => (unit === 'PIECE' ? 1 : 0.001)
