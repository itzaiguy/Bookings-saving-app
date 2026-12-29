import { test } from 'node:test'
import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import { stripTypeScriptTypes } from 'node:module'
import { chromium } from '@playwright/test'
import {
  initialState,
  available,
  backup,
  parseBackup,
  plans,
  quote,
  rooms,
  type Booking,
  type BookingInput,
} from '../src/model.ts'

const guest: BookingInput = {
  name: 'Test Guest',
  phone: '',
  notes: '',
  status: 'confirmed',
  room: 'Superior',
  plan: 'BB',
  checkIn: '2028-02-28',
  checkOut: '2028-03-01',
  adults: 2,
  ages: [],
  extraBed: false,
}

function entry(checkIn: string, checkOut: string): Booking {
  const input = { ...guest, checkIn, checkOut }
  const now = new Date().toISOString()
  return {
    ...input,
    id: crypto.randomUUID(),
    createdAt: now,
    updatedAt: now,
    quote: quote(input, initialState().settings),
  }
}

test('initial data contains only sample rates and no guests', () => {
  const state = initialState()
  assert.equal(state.bookings.length, 0)
  assert.equal(state.settings.sampleRates, true)
  assert.deepEqual(
    rooms.map((room) => quote({ ...guest, room }, state.settings).nightly),
    [19000, 15000, 20000],
  )
})

test('each board and room has independent single, double and triple prices', () => {
  const { settings } = initialState()
  for (const room of rooms) {
    for (const plan of plans) {
      const rate = settings.rates[room][plan]
      rate.triple += 123
      for (const [i, amount] of [rate.single, rate.double, rate.triple].entries()) {
        const q = quote({ ...guest, room, plan, adults: i + 1 }, settings)
        assert.equal(q.nightly, amount)
        assert.equal(q.nights, 2) // Leap day
        assert.equal(q.total, 2 * amount)
      }
    }
  }
})

test('children and optional bed are charged per night with configurable boundaries', () => {
  const { settings } = initialState()
  settings.rates.Superior.BB = { single: 10000, double: 14000, triple: 18000, child: 1450, bed: 2050 }
  const stay = { ...guest, ages: [4, 5, 11], extraBed: true }
  assert.deepEqual(quote(stay, settings), {
    nights: 2,
    adults: 2,
    freeChildren: 1,
    paidChildren: 2,
    room: 14000,
    children: 2900,
    bed: 2050,
    nightly: 18950,
    total: 37900,
  })
  assert.equal(quote({ ...guest, ages: [12] }, settings).room, 18000)
  settings.freeUnder = 6
  settings.adultFrom = 11
  assert.deepEqual(quote(stay, settings), {
    nights: 2,
    adults: 3,
    freeChildren: 2,
    paidChildren: 0,
    room: 18000,
    children: 0,
    bed: 2050,
    nightly: 20050,
    total: 40100,
  })
})

test('invalid dates, missing ages, unsupported occupancy and long stays are rejected', () => {
  const { settings } = initialState()
  assert.throws(() => quote({ ...guest, checkIn: '0000-01-01', checkOut: '0000-01-02' }, settings))
  for (const patch of [
    { checkIn: '2028-02-30' },
    { checkOut: '2028-02-28' },
    { checkOut: '2028-02-27' },
    { checkOut: '2029-02-28' },
    { checkIn: '02/27/2028' },
    { checkIn: '' },
    { ages: [NaN] },
    { ages: [-1] },
    { ages: [3.5] },
    { ages: [18] },
    { ages: [1, 1, 1, 1] },
    { ages: [12, 13] },
    { adults: 0 },
    { adults: 4 },
    { adults: 1.5 },
  ]) {
    assert.throws(() => quote({ ...guest, ...patch }, settings))
  }
})

test('availability considers only simultaneous stays for a specific room type and supports editing', () => {
  const state = initialState()
  state.settings.inventory.Superior = 2
  const a = entry('2028-02-26', '2028-02-29')
  const b = entry('2028-02-29', '2028-03-01')
  const c = entry('2028-03-01', '2028-03-04')
  state.bookings = [
    a,
    b,
    c,
    { ...a, room: 'Deluxe' },
    { ...a, status: 'cancelled' },
    { ...a, status: 'checked-out' },
  ]
  assert.equal(available(state, guest), 1)
  const d = entry('2028-02-28', '2028-03-03')
  state.bookings.push({ ...d, status: 'checked-in' })
  assert.equal(available(state, guest), 0)
  assert.equal(available(state, guest, d.id), 1)
  assert.equal(available(state, { ...guest, checkIn: '2028-03-04', checkOut: '2028-03-05' }), 2)
})

test('backup round trips independently of current prices, ignores untrusted keys, rejects invalid snapshot data', () => {
  const state = initialState()
  state.bookings.push(entry(guest.checkIn, guest.checkOut))
  state.settings.rates.Superior.BB.double = 123
  const json = backup(state)
  assert.deepEqual(parseBackup(json), state)
  assert.deepEqual(
    parseBackup(json.replace('"settings":{', '"settings":{"__proto__":{"poison":1},')),
    state,
  )
  assert.throws(
    () => parseBackup(json.replace('"inventory":{', '"inventory":{"__proto__":1,')),
    /Invalid room/,
  )
  assert.throws(() => parseBackup(json.replace('"rates":{', '"rates":{"Family":123,')), /Invalid room/)
  for (const bad of ['null', '[]', '{}', 'not JSON']) assert.throws(() => parseBackup(bad))
  const b = state.bookings[0]!
  for (const patch of [
    { id: 'bogus' },
    { name: '  ' },
    { status: 'bogus' },
    { notes: 'a'.repeat(2001) },
    { plan: '__proto__' },
    { room: 'constructor' },
    { createdAt: 'today' },
    { extraBed: 'no' },
    { quote: { ...b.quote, total: 1 } },
    { quote: { ...b.quote, freeChildren: 2 } },
  ]) {
    const raw = JSON.parse(json)
    raw.bookings[0] = { ...b, ...patch }
    assert.throws(() => parseBackup(JSON.stringify(raw)))
  }
  assert.throws(() => parseBackup(backup({ ...state, bookings: [b, b] })), /duplicate/)
  state.settings.inventory.Superior = 0
  assert.throws(() => parseBackup(backup(state)), /at least 1/)
  state.settings.rates.Superior.BB.child = -20
  assert.throws(() => parseBackup(backup(state)), /child rate/)
})

// Use a fresh browser context and serve only in-memory files. This exercises
// real IndexedDB transactions without touching the front desk's storage.
const chromiumPath =
  process.env.CHROMIUM_PATH ||
  (existsSync('/usr/bin/chromium') ? '/usr/bin/chromium' : chromium.executablePath())

test(
  'IndexedDB persists changes, preserves historical quotes, prevents conflicting writes and restores atomically',
  { skip: !existsSync(chromiumPath) && 'Install Chromium to exercise IndexedDB' },
  async () => {
    const browser = await chromium.launch({ executablePath: chromiumPath })
    try {
      const page = await browser.newPage()
      const source = stripTypeScriptTypes(readFileSync(new URL('../src/model.ts', import.meta.url), 'utf8'))
      await page.route('**/*', (route) =>
        route.fulfill(
          route.request().url().endsWith('/model.js')
            ? { contentType: 'text/javascript', body: source }
            : { contentType: 'text/html', body: '<!doctype html><title>Storage test</title>' },
        ),
      )
      await page.goto('http://localhost/')
      const results = await page.evaluate(async (input) => {
        const url = '/model.js'
        const m: typeof import('../src/model.ts') = await import(url)
        const s = await m.load()
        s.settings.inventory.Superior = 1
        const ready = await m.saveSettings(s, s.settings)
        const writes = await Promise.allSettled([m.saveBooking(ready, input), m.saveBooking(ready, input)])
        let current = await m.load()
        const saved = current.bookings[0]!
        const full = await m.saveBooking(current, input).then(
          () => false,
          () => true,
        )
        current.settings.inventory.Superior = 0
        const refused = await m.saveSettings(current, current.settings).then(
          () => false,
          () => true,
        )
        current.settings.inventory.Superior = 1
        current.settings.rates.Superior.BB.double = 8000
        current = await m.saveSettings(current, current.settings)
        current = await m.saveBooking(
          current,
          { ...saved, notes: 'Keep price', status: 'checked-in' },
          saved.id,
        )
        const kept = current.bookings[0]!.quote.total
        current = await m.saveBooking(current, { ...saved, checkOut: '2028-03-02' }, saved.id)
        const changed = current.bookings[0]!.quote.total
        const json = m.backup(current)
        current = await m.deleteBooking(current, saved.id)
        const removed = current.bookings.length === 0
        current = await m.restore(current, json)
        const invalid = await m.restore(current, '{}').then(
          () => false,
          () => true,
        )
        return {
          conflicts: writes.filter((w) => w.status === 'rejected' && w.reason instanceof m.ConflictError)
            .length,
          full,
          refused,
          kept,
          changed,
          removed,
          invalid,
          revision: current.revision,
        }
      }, guest)
      assert.deepEqual(results, {
        conflicts: 1,
        full: true,
        refused: true,
        kept: 38000,
        changed: 24000,
        removed: true,
        invalid: true,
        revision: 7,
      })
      await page.reload()
      const result = await page.evaluate(async () => {
        const url = '/model.js'
        const m: typeof import('../src/model.ts') = await import(url)
        return m.load()
      })
      assert.equal(result.revision, 7)
      assert.equal(result.bookings.length, 1)
      assert.equal(result.bookings[0]!.quote.total, 24000)
    } finally {
      await browser.close()
    }
  },
)
