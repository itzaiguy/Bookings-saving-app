// Domain prices are whole LKR. All dates are local hotel calendar dates, with an
// inclusive check-in and exclusive check-out, independent of browser timezone.
export const rooms = ['Superior', 'Deluxe', 'Super Deluxe'] as const
export const plans = ['BB', 'HB', 'FB'] as const
export const statuses = ['confirmed', 'checked-in', 'checked-out', 'cancelled'] as const
export type Room = (typeof rooms)[number]
export type Plan = (typeof plans)[number]
export type Status = (typeof statuses)[number]
export interface Rate {
  single: number
  double: number
  triple: number
  child: number
  bed: number
}
export interface Settings {
  hotel: string
  sampleRates: boolean
  freeUnder: number
  adultFrom: number
  inventory: Record<Room, number>
  rates: Record<Room, Record<Plan, Rate>>
}
export interface Stay {
  room: Room
  plan: Plan
  checkIn: string
  checkOut: string
  adults: number
  ages: number[]
  extraBed: boolean
}
export interface Quote {
  nights: number
  adults: number
  freeChildren: number
  paidChildren: number
  room: number
  children: number
  bed: number
  nightly: number
  total: number
}
export interface BookingInput extends Stay {
  name: string
  phone: string
  notes: string
  status: Status
}
export interface Booking extends BookingInput {
  id: string
  createdAt: string
  updatedAt: string
  quote: Quote
}
export interface State {
  revision: number
  settings: Settings
  bookings: Booking[]
}

function byKey<T extends string, U>(keys: readonly T[], make: (key: T) => U): Record<T, U> {
  return Object.fromEntries(keys.map((key) => [key, make(key)])) as Record<T, U>
}

export function initialState(): State {
  const bb = { Superior: 19000, Deluxe: 15000, 'Super Deluxe': 20000 }
  return {
    revision: 0,
    bookings: [],
    settings: {
      hotel: 'Palmstay',
      sampleRates: true,
      freeUnder: 5,
      adultFrom: 12,
      inventory: byKey(rooms, () => 5),
      rates: byKey(rooms, (room) =>
        byKey(plans, (plan) => {
          const meal = { BB: 0, HB: 2000, FB: 3500 }[plan]
          return {
            single: bb[room] - 2000 + meal,
            double: bb[room] + 2 * meal,
            triple: bb[room] + 5000 + 3 * meal,
            child: 2000 + meal / 2,
            bed: 2500,
          }
        }),
      ),
    },
  }
}

function check(ok: unknown, reason: string): asserts ok {
  if (!ok) throw new Error(reason)
}

function integer(value: number, min: number, max: number, label: string) {
  check(
    Number.isInteger(value) && value >= min && value <= max,
    `${label} must be a whole number from ${min} to ${max}.`,
  )
  return value
}

function field(value: string, label: string, max: number, required = false) {
  check(
    typeof value === 'string' && (!required || value.trim()) && value.length <= max,
    `Enter ${label} up to ${max} characters.`,
  )
  return value.trim()
}

function exactKeys(value: unknown, keys: readonly string[]) {
  check(
    value &&
      typeof value === 'object' &&
      !Array.isArray(value) &&
      Object.keys(value).length === keys.length &&
      keys.every((k) => Object.hasOwn(value, k)),
    'Invalid room, meal plan or rate keys.',
  )
}

const rateKeys = ['single', 'double', 'triple', 'child', 'bed'] as const
const maxRate = 10_000_000
function cleanSettings(s: Settings): Settings {
  check(typeof s?.sampleRates === 'boolean', 'Invalid rate verification setting.')
  exactKeys(s.inventory, rooms)
  exactKeys(s.rates, rooms)
  for (const room of rooms) {
    exactKeys(s.rates[room], plans)
    for (const plan of plans) exactKeys(s.rates[room][plan], rateKeys)
  }
  return {
    hotel: field(s.hotel, 'a hotel name', 100, true),
    sampleRates: s.sampleRates,
    freeUnder: integer(s.freeUnder, 0, 17, 'Free age limit'),
    adultFrom: integer(s.adultFrom, s.freeUnder + 1, 18, 'Adult age limit'),
    inventory: byKey(rooms, (room) => integer(s.inventory?.[room], 0, 999, room + ' inventory')),
    rates: byKey(rooms, (room) =>
      byKey(plans, (plan) =>
        byKey(rateKeys, (key) =>
          integer(s.rates?.[room]?.[plan]?.[key], 0, maxRate, `${room} ${plan} ${key} rate`),
        ),
      ),
    ),
  }
}

function dateValue(day: string) {
  const error = 'Enter valid check-in and check-out dates.'
  check(typeof day === 'string' && !day.startsWith('0000') && /^\d{4}-\d{2}-\d{2}$/.test(day), error)
  const time = Date.parse(day)
  check(Number.isFinite(time) && new Date(time).toISOString().slice(0, 10) === day, error)
  return time
}

type DateRange = Pick<Stay, 'checkIn' | 'checkOut'>
function countNights(stay: DateRange) {
  const nights = (dateValue(stay.checkOut) - dateValue(stay.checkIn)) / 86_400_000
  check(nights > 0, 'Check-out must be after check-in.')
  check(nights <= 365, 'A booking can cover up to 365 nights.')
  return nights
}

function validateStay(stay: Stay) {
  check(rooms.includes(stay.room) && plans.includes(stay.plan), 'Select a room and meal plan.')
  check(typeof stay.extraBed === 'boolean', 'Select whether an extra bed is needed.')
  integer(stay.adults, 1, 3, 'Adults')
  check(Array.isArray(stay.ages) && stay.ages.length <= 3, 'Select up to 3 children.')
  for (const age of stay.ages) integer(age, 0, 17, 'Each child’s age')
  return countNights(stay)
}

export function quote(stay: Stay, settings: Settings): Quote {
  const nights = validateStay(stay)
  const freeChildren = stay.ages.filter((age) => age < settings.freeUnder).length
  const older = stay.ages.filter((age) => age >= settings.adultFrom).length
  const paidChildren = stay.ages.length - freeChildren - older
  const adults = stay.adults + older
  check(adults <= 3, `Guests aged ${settings.adultFrom}+ count as adults. One room allows up to 3 adults.`)
  const rate = settings.rates[stay.room][stay.plan]
  const room = adults === 1 ? rate.single : adults === 2 ? rate.double : rate.triple
  const children = paidChildren * rate.child
  const bed = stay.extraBed ? rate.bed : 0
  const nightly = room + children + bed
  return {
    nights,
    adults,
    freeChildren,
    paidChildren,
    room,
    children,
    bed,
    nightly,
    total: nightly * nights,
  }
}

function cleanBooking(input: BookingInput): BookingInput {
  validateStay(input)
  check(statuses.includes(input.status), 'Invalid booking status.')
  return {
    name: field(input.name, 'a guest name', 120, true),
    phone: field(input.phone, 'a phone number', 50),
    notes: field(input.notes, 'notes', 2000),
    status: input.status,
    room: input.room,
    plan: input.plan,
    checkIn: input.checkIn,
    checkOut: input.checkOut,
    adults: input.adults,
    ages: [...input.ages],
    extraBed: input.extraBed,
  }
}

// Count the peak simultaneous bookings, not the number of reservations that
// touch the requested period. A departure frees the room that same day.
function peak(bookings: Booking[], room: Room, range?: DateRange, excludeId?: string) {
  const events = new Map<string, number>()
  for (const b of bookings) {
    if (b.room !== room || b.id === excludeId || b.status === 'cancelled' || b.status === 'checked-out')
      continue
    if (range && (b.checkOut <= range.checkIn || b.checkIn >= range.checkOut)) continue
    events.set(b.checkIn, (events.get(b.checkIn) ?? 0) + 1)
    events.set(b.checkOut, (events.get(b.checkOut) ?? 0) - 1)
  }
  let used = 0
  let maximum = 0
  for (const day of [...events.keys()].sort()) {
    used += events.get(day)!
    maximum = Math.max(used, maximum)
  }
  return maximum
}

export function available(state: State, stay: DateRange & { room: Room }, excludeId?: string): number {
  countNights(stay)
  check(rooms.includes(stay.room), 'Select a room type.')
  return state.settings.inventory[stay.room] - peak(state.bookings, stay.room, stay, excludeId)
}

function checkCapacity(settings: Settings, bookings: Booking[]) {
  for (const room of rooms) {
    const required = peak(bookings, room)
    check(
      required <= settings.inventory[room],
      `Existing bookings require at least ${required} ${room} rooms.`,
    )
  }
}

export function sameStay(a: Stay, b: Stay) {
  return (
    a.room === b.room &&
    a.plan === b.plan &&
    a.adults === b.adults &&
    a.extraBed === b.extraBed &&
    a.checkIn === b.checkIn &&
    a.checkOut === b.checkOut &&
    a.ages.join(',') === b.ages.join(',')
  )
}

export class ConflictError extends Error {
  constructor() {
    super('The data changed in another tab. Reload and review your changes before saving.')
  }
}

const storeName = 'hotel'
const dataKey = 'current'
function connect(): Promise<IDBDatabase> {
  return new Promise((resolve, reject) => {
    const request = indexedDB.open('palmstay', 1)
    request.onupgradeneeded = () => request.result.createObjectStore(storeName)
    request.onsuccess = () => resolve(request.result)
    request.onerror = () => reject(new Error('Cannot open local storage. Allow site data in this browser.'))
  })
}

// Read and conditionally replace one complete snapshot in a single transaction.
// The browser serializes overlapping readwrite transactions across tabs.
async function transact(expected?: number, update?: (current: State) => State): Promise<State> {
  const db = await connect()
  try {
    return await new Promise<State>((resolve, reject) => {
      const tx = db.transaction(storeName, update ? 'readwrite' : 'readonly')
      const store = tx.objectStore(storeName)
      const request = store.get(dataKey)
      let result: State
      tx.oncomplete = () => resolve(result)
      tx.onabort = () =>
        reject(new Error('Local storage failed. Check available browser space and try again.'))
      request.onsuccess = () => {
        try {
          result = request.result ?? initialState()
          if (!update) return
          if (result.revision !== expected) throw new ConflictError()
          result = { ...update(result), revision: result.revision + 1 }
          if (result.bookings.length >= 2000) backup(result) // Keep every saved state exportable.
          store.put(result, dataKey)
        } catch (error) {
          tx.abort()
          reject(error)
        }
      }
    })
  } finally {
    db.close()
  }
}

export function load() {
  return transact()
}

export async function saveSettings(state: State, settings: Settings) {
  const clean = cleanSettings(settings)
  return transact(state.revision, (current) => {
    checkCapacity(clean, current.bookings)
    return { ...current, settings: clean }
  })
}

const maxBookings = 10000
export async function saveBooking(state: State, input: BookingInput, id?: string) {
  const clean = cleanBooking(input)
  return transact(state.revision, (current) => {
    const bookings = current.bookings
    const previous = id === undefined ? undefined : bookings.find((b) => b.id === id)
    check(id === undefined || previous, 'Booking was not found.')
    check(previous || bookings.length < maxBookings, 'Local limit of 10,000 bookings reached.')
    if (clean.status === 'confirmed' || clean.status === 'checked-in') {
      check(available(current, clean, id) > 0, 'No rooms of this type are available for those dates.')
    }
    const now = new Date().toISOString()
    const entry: Booking = {
      ...clean,
      id: previous?.id ?? crypto.randomUUID(),
      createdAt: previous?.createdAt ?? now,
      updatedAt: now,
      quote: previous && sameStay(previous, clean) ? previous.quote : quote(clean, current.settings),
    }
    if (previous) bookings[bookings.indexOf(previous)] = entry
    else bookings.unshift(entry)
    return current
  })
}

export async function deleteBooking(state: State, id: string) {
  return transact(state.revision, (current) => {
    const index = current.bookings.findIndex((b) => b.id === id)
    check(index >= 0, 'Booking was not found.')
    current.bookings.splice(index, 1)
    return current
  })
}

const maxBytes = 32 * 1024 * 1024
const format = 'palmstay-v1'
export function backup(state: State): string {
  const json = JSON.stringify({ format, settings: state.settings, bookings: state.bookings })
  check(new Blob([json]).size <= maxBytes, 'The local backup size limit of 32 MB was reached.')
  return json
}

// Historical rates may differ from the current settings. Check the recorded
// line items, guest counts and arithmetic without repricing an existing sale.
function cleanSnapshot(stay: Stay, q: Quote): Quote {
  const error = 'Invalid saved price breakdown.'
  const nights = countNights(stay)
  const adults = integer(q?.adults, stay.adults, 3, 'Billed adults')
  const paidChildren = integer(q.paidChildren, 0, stay.ages.length, 'Billed children')
  const freeChildren = integer(q.freeChildren, 0, stay.ages.length, 'Free children')
  check(adults + paidChildren + freeChildren === stay.adults + stay.ages.length, error)
  const room = integer(q.room, 0, maxRate, 'Room price')
  const children = integer(q.children, 0, paidChildren * maxRate, 'Child charge')
  check(!paidChildren || children % paidChildren === 0, error)
  const bed = integer(q.bed, 0, stay.extraBed ? maxRate : 0, 'Bed charge')
  const nightly = room + children + bed
  const total = nightly * nights
  check(q.nights === nights && q.nightly === nightly && q.total === total, error)
  return { nights, adults, paidChildren, freeChildren, room, children, bed, nightly, total }
}

function timestamp(value: string) {
  check(
    typeof value === 'string' &&
      value.length === 24 &&
      !value.startsWith('0000') &&
      Number.isFinite(Date.parse(value)) &&
      new Date(value).toISOString() === value,
    'Invalid booking timestamp.',
  )
  return value
}

export function parseBackup(json: string): State {
  check(
    typeof json === 'string' && json.length <= maxBytes && new Blob([json]).size <= maxBytes,
    'Select a backup up to 32 MB.',
  )
  let data
  try {
    data = JSON.parse(json)
  } catch {
    throw new Error('Select a valid Palmstay JSON backup.')
  }
  check(
    data?.format === format && Array.isArray(data.bookings) && data.bookings.length <= maxBookings,
    'Unrecognized backup format or too many bookings.',
  )
  const settings = cleanSettings(data.settings)
  const ids = new Set<string>()
  const bookings = data.bookings.map((booking: Booking) => {
    const id = booking?.id
    check(
      typeof id === 'string' && /^[a-f0-9]{8}-(?:[a-f0-9]{4}-){3}[a-f0-9]{12}$/.test(id) && !ids.has(id),
      'Invalid or duplicate booking ID.',
    )
    ids.add(id)
    const input = cleanBooking(booking)
    return {
      ...input,
      id,
      createdAt: timestamp(booking.createdAt),
      updatedAt: timestamp(booking.updatedAt),
      quote: cleanSnapshot(input, booking.quote),
    }
  })
  checkCapacity(settings, bookings)
  return { revision: 0, settings, bookings }
}

export async function restore(state: State, json: string) {
  const parsed = parseBackup(json)
  return transact(state.revision, () => parsed)
}
