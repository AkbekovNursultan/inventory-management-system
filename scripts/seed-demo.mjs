// Loads synthetic demo data into a running API. Safe to run again: what already exists is left alone.
//   node scripts/seed-demo.mjs
// The API address is API_URL (default http://localhost:8080). It asks for an administrator's sign-in,
// or reads SEED_ADMIN_USERNAME, SEED_ADMIN_PASSWORD and SEED_MANAGER_PASSWORD.
import { createInterface } from 'node:readline/promises'
import { Writable } from 'node:stream'

const API = `${process.env.API_URL ?? 'http://localhost:8080'}/api/v1`
const MANAGER = 'aigerim'
const LOCATIONS = ['Main warehouse', 'Shop on Chui avenue']

// sku, name, category, unit, minimum, package, price in CNY (null: no cost recorded)
const PRODUCTS = [
  ['CBL-3x2.5', 'Copper cable 3×2.5 mm²', 'Cables', 'METRE', 200, ['COIL', 100], 9.5],
  ['CBL-2x1.5', 'Copper cable 2×1.5 mm²', 'Cables', 'METRE', 300, ['COIL', 100], 6.2],
  ['SW-1G', 'Wall switch, one gang', 'Switches', 'PIECE', 50, ['BOX', 20], 8],
  ['SKT-2P', 'Double socket with earth', 'Sockets', 'PIECE', 40, ['BOX', 10], null],
  ['LED-9W', 'LED bulb 9 W E27', 'Lighting', 'PIECE', 100, ['CARTON', 180], 5.4],
  ['BRK-16A', 'Circuit breaker 16 A', 'Protection', 'PIECE', 30, null, null],
]

// location, whether to post, lines as [sku, amount, amount counts packages]
const RECEIPTS = [
  ['Main warehouse', true, [['CBL-3x2.5', 12, true], ['SW-1G', 140], ['LED-9W', 4, true]]],
  ['Shop on Chui avenue', true, [['CBL-3x2.5', 85.5], ['SKT-2P', 25], ['CBL-2x1.5', 120]]],
  ['Shop on Chui avenue', false, [['BRK-16A', 60]]],
]

const cookies = new Map()

async function send(method, path, body, token) {
  const headers = { 'Content-Type': 'application/json', cookie: [...cookies].map((c) => c.join('=')).join('; ') }
  if (token) headers['X-XSRF-TOKEN'] = token
  const response = await fetch(API + path, { method, headers, body: body && JSON.stringify(body) })
  for (const cookie of response.headers.getSetCookie()) {
    const [name, value] = cookie.split(';')[0].split('=')
    if (value) cookies.set(name, value)
    else cookies.delete(name)
  }
  const text = await response.text()
  const data = text ? JSON.parse(text) : undefined
  if (!response.ok) throw new Error(`${method} ${path}: ${response.status} ${data?.detail ?? data?.error ?? ''}`)
  return data
}

const get = (path) => send('GET', path)
const change = async (method, path, body) => send(method, path, body, (await get('/auth/csrf')).token)

async function ask(label, variable, hidden) {
  if (process.env[variable] !== undefined) return process.env[variable]
  let muted = false
  const output = new Writable({ write(chunk, _, done) { if (!muted) process.stdout.write(chunk); done() } })
  const terminal = createInterface({ input: process.stdin, output, terminal: true })
  const answer = terminal.question(label)
  muted = hidden
  const value = await answer
  terminal.close()
  if (hidden) process.stdout.write('\n')
  return value
}

async function main() {
  const username = await ask('Administrator username: ', 'SEED_ADMIN_USERNAME', false)
  const password = await ask('Administrator password: ', 'SEED_ADMIN_PASSWORD', true)
  await change('POST', '/auth/login', { username, password })

  if (!(await get('/admin/users')).some((user) => user.username === MANAGER)) {
    const secret = await ask(`Password for the demo manager "${MANAGER}" (12+ characters, empty to skip): `,
      'SEED_MANAGER_PASSWORD', true)
    if (secret) {
      await change('POST', '/admin/users', { username: MANAGER, password: secret, role: 'MANAGER' })
      console.log(`added user ${MANAGER}`)
    }
  }

  const locations = await get('/locations?includeInactive=true')
  for (const name of LOCATIONS) {
    if (locations.some((location) => location.name === name)) continue
    locations.push(await change('POST', '/locations', { name }))
    console.log(`added location ${name}`)
  }

  const products = await get('/catalog/products?includeArchived=true')
  const costed = new Set((await get('/catalog/product-costs')).map((cost) => cost.productId))
  for (const [sku, name, category, unit, minimumQuantity, pack, price] of PRODUCTS) {
    let product = products.find((p) => p.sku === sku)
    if (!product) {
      const packagings = pack ? [{ code: pack[0], name: pack[0], baseQuantity: pack[1] }] : []
      product = await change('POST', '/catalog/products',
        { sku, name, category, unit, minimumQuantity, packagings })
      products.push(product)
      console.log(`added product ${sku}`)
    }
    if (price !== null && !costed.has(product.id)) {
      await change('POST', `/catalog/products/${product.id}/costs`, { originalAmount: price, originalCurrency: 'CNY',
        originalRate: 12.1, massKg: 0.08, freightCoefficient: 3, freightCurrency: 'USD', freightRate: 87.5 })
      console.log(`added cost of ${sku}`)
    }
  }

  // a demo receipt is recognised by its location and products, so stock is never received twice
  const signature = (location, skus) => `${location}: ${[...skus].sort().join(', ')}`
  const receipts = await get('/inventory/receipts')
  for (const [locationName, post, lines] of RECEIPTS) {
    const key = signature(locationName, lines.map(([sku]) => sku))
    let receipt = receipts.find((r) => signature(r.locationName, r.lines.map((l) => l.sku)) === key)
    if (!receipt) {
      receipt = await change('POST', '/inventory/receipts', {
        locationId: locations.find((l) => l.name === locationName).id,
        lines: lines.map(([sku, amount, packaged]) => {
          const product = products.find((p) => p.sku === sku)
          return packaged
            ? { productId: product.id, packagingId: product.packagings[0].id, packageCount: amount }
            : { productId: product.id, quantity: amount }
        }),
      })
      console.log(`added receipt for ${key}`)
    }
    if (post && receipt.status === 'DRAFT') {
      await change('POST', `/inventory/receipts/${receipt.id}/post`)
      console.log(`posted receipt for ${key}`)
    }
  }
  console.log('Done.')
}

main().catch((error) => {
  console.error(error.cause?.code === 'ECONNREFUSED' ? `No API is listening at ${API}` : error.message)
  process.exitCode = 1
})
