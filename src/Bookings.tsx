import { BookingCalendar } from './BookingCalendar'
import { printQuote } from './device'
import { useState } from 'react'
import { ChevronRight, Search } from 'lucide-react'
import {
  available,
  type Room,
  type Stay,
  deleteBooking,
  rooms,
  saveBooking,
  statuses,
  type Booking,
  type Status,
  type State,
} from './model'
import { advance, Modal, newStay, price, shortDate, statusNames, today } from './common'
import { Breakdown, CopyQuote, quoteText } from './Calculator'

type Props = {
  state: State
  open: (b?: Booking, preset?: Stay) => void
  update: (state: State) => void
  notify: (msg: string) => void
  focus?: string
}
const ref = (b: Booking) => b.id.slice(0, 8).toUpperCase()
function Badge({ status }: { status: Status }) {
  return <span className={'badge ' + status}>{statusNames[status]}</span>
}
export default function Bookings({ state, open, notify, update, focus }: Props) {
  const [search, query] = useState(''),
    [status, filter] = useState(''),
    [date, selectDate] = useState('')
  const [month, showMonth] = useState(today().slice(0, 7) + '-01')
  const [room, filterRoom] = useState<Room>()
  function choose(day: string) {
    if (day) showMonth(day.slice(0, 7) + '-01')
    selectDate(day)
    filterRoom(undefined)
    filter('')
    query('')
    more(25)
  }
  const [selected, select] = useState(focus)
  const [busy, setBusy] = useState(false),
    [error, setError] = useState('')
  const [limit, more] = useState(25)
  const { bookings, settings } = state
  const booking = bookings.find((b) => b.id === selected)
  const term = search.trim().toLowerCase()
  const list = bookings.filter((b) => {
    if (room && b.room !== room) return false
    if (term && ![b.name, b.phone, b.room, b.roomNumber, ref(b)].join(' ').toLowerCase().includes(term))
      return false
    if (status === 'arrivals') return b.checkIn === date && b.status !== 'cancelled'
    if (status === 'departures') return b.checkOut === date && b.status !== 'cancelled'
    if (status && b.status !== status) return false
    if (!date) return true
    return (
      b.checkIn <= date &&
      date < b.checkOut &&
      (status !== '' || b.status === 'confirmed' || b.status === 'checked-in')
    )
  })
  const close = () => {
    if (!busy) {
      select(undefined)
      setError('')
    }
  }
  async function change(b: Booking, status?: Status) {
    if (busy) return
    if (!status && !confirm('Permanently delete this booking and its guest details?')) return
    if (status === 'cancelled' && !confirm('Cancel this booking and release the room?')) return
    if (status === 'checked-out' && !confirm('Check this guest out and release the room?')) return
    setBusy(true)
    try {
      update(status ? await saveBooking(state, { ...b, status }, b.id) : await deleteBooking(state, b.id))
      notify(status ? 'Booking updated' : 'Booking deleted')
      if (!status) select(undefined)
      setError('')
    } catch (e) {
      setError((e as Error).message)
    } finally {
      setBusy(false)
    }
  }
  function start() {
    const checkIn = date > today() ? date : today()
    const range = { checkIn, checkOut: advance(checkIn, 1) }
    const category = room ?? rooms.find((r) => available(state, { ...range, room: r }) > 0) ?? rooms[0]
    open(undefined, { ...newStay(), ...range, room: category })
  }
  const active = booking && (booking.status === 'confirmed' || booking.status === 'checked-in')
  const text = booking ? quoteText(settings.hotel, booking, booking.quote) : ''
  return (
    <>
      <div className="spread page-heading">
        <h1>Bookings</h1>
        <button className="btn primary" onClick={start}>
          {date && date < today() ? 'Book today' : 'New booking'}
        </button>
      </div>
      <div className="book-desk">
        <BookingCalendar
          state={state}
          date={date}
          month={month}
          room={room}
          onDate={choose}
          onRoom={filterRoom}
          onMonth={choose}
        />
        <div className="card booking-list">
          <div className="filters">
            <label>
              <Search />
              <input
                aria-label="Search bookings"
                placeholder="Search"
                type="search"
                value={search}
                onChange={(e) => query(e.target.value)}
              />
            </label>
            <select aria-label="Filter by status" value={status} onChange={(e) => filter(e.target.value)}>
              <option value="">{date ? 'Staying' : 'All statuses'}</option>
              {date && (
                <>
                  <option value="arrivals">Arrivals</option>
                  <option value="departures">Departures</option>
                </>
              )}
              {statuses.map((x) => (
                <option key={x} value={x}>
                  {statusNames[x]}
                </option>
              ))}
            </select>
            {(search || status) && (
              <button
                className="reset"
                onClick={() => {
                  filter('')
                  query('')
                }}
              >
                Clear
              </button>
            )}
          </div>
          {list.length > 0 ? (
            <>
              <div className="row header-row">
                <span>Guest</span>
                <span>Stay</span>
                <span>Room</span>
                <span>Total</span>
                <span>Status</span>
              </div>
              {list.slice(0, limit).map((b) => (
                <button className="row entry" key={b.id} onClick={() => select(b.id)}>
                  <span>
                    <strong>{b.name}</strong>
                    <small>#{ref(b)}</small>
                  </span>
                  <span>
                    {shortDate(b.checkIn)}
                    <small>to {shortDate(b.checkOut)}</small>
                  </span>
                  <span>
                    {b.room}
                    <small>
                      {b.roomNumber && '#' + b.roomNumber + ' · '}
                      {b.plan}
                    </small>
                  </span>
                  <strong>{price(b.quote.total, b.quote.currency)}</strong>
                  <Badge status={b.status} />
                  <ChevronRight />
                </button>
              ))}
              {limit < list.length && (
                <button className="btn show-more" onClick={() => more(limit + 25)}>
                  Show more
                </button>
              )}
            </>
          ) : (
            <div className="empty">
              <h2>{bookings.length ? 'No matching bookings' : 'No bookings yet'}</h2>
            </div>
          )}
        </div>
      </div>
      {booking && (
        <>
          <Modal title={'Booking #' + ref(booking)} close={close}>
            <div className="booking-info">
              <div className="spread">
                <strong>{booking.name}</strong>
                <Badge status={booking.status} />
              </div>
              {booking.phone && <p>{booking.phone}</p>}
              <p>
                {shortDate(booking.checkIn)} – {shortDate(booking.checkOut)}
              </p>
              {booking.notes && <p className="notes">{booking.notes}</p>}
            </div>
            <Breakdown s={booking} q={booking.quote} />
            {error && (
              <p role="alert" className="error">
                {error}
              </p>
            )}
            <div className="dialog-actions">
              {active && (
                <>
                  <button
                    disabled={busy}
                    className="btn primary"
                    onClick={() =>
                      change(booking, booking.status === 'confirmed' ? 'checked-in' : 'checked-out')
                    }
                  >
                    {booking.status === 'confirmed' ? 'Check in' : 'Check out'}
                  </button>
                  <button className="btn" disabled={busy} onClick={() => open(booking)}>
                    Edit booking
                  </button>
                </>
              )}
              {booking.status === 'cancelled' && (
                <button className="btn" disabled={busy} onClick={() => change(booking, 'confirmed')}>
                  Reinstate booking
                </button>
              )}
              <CopyQuote text={text} notify={notify} />
              <button className="btn" onClick={printQuote}>
                Print
              </button>
            </div>
            <div className="danger-actions">
              {booking.status === 'confirmed' && (
                <button disabled={busy} onClick={() => change(booking, 'cancelled')}>
                  Cancel booking
                </button>
              )}
              <button disabled={busy} onClick={() => change(booking)}>
                Delete
              </button>
            </div>
          </Modal>
          <div className="print-only">
            <h1>Booking #{ref(booking)}</h1>
            {statusNames[booking.status]}
            {' · '}
            {booking.name}
            {'\n'}
            {text}
          </div>
        </>
      )}
    </>
  )
}
