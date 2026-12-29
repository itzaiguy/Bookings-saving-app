import { printQuote } from './device'
import { useState } from 'react'
import { ChevronRight, Search } from 'lucide-react'
import {
  available,
  deleteBooking,
  rooms,
  saveBooking,
  statuses,
  type Booking,
  type Status,
  type State,
} from './model'
import { Modal, newStay, price, shortDate, statusNames, today } from './common'
import { Breakdown, CopyQuote, quoteText } from './Calculator'

type Props = {
  state: State
  open: (b?: Booking) => void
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
  const [selected, select] = useState(focus)
  const [busy, setBusy] = useState(false),
    [error, setError] = useState('')
  const [limit, more] = useState(25)
  const { bookings, settings } = state
  const booking = bookings.find((b) => b.id === selected)
  const list = bookings.filter(
    (b) =>
      (!status || b.status === status) &&
      (!date || (b.checkIn <= date && date <= b.checkOut)) &&
      (!search ||
        [b.name, b.phone, b.room, ref(b)].join(' ').toLowerCase().includes(search.trim().toLowerCase())),
  )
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
  const stay = newStay()
  const active = booking && (booking.status === 'confirmed' || booking.status === 'checked-in')
  const text = booking ? quoteText(settings.hotel, booking, booking.quote) : ''
  return (
    <>
      <div className="spread page-heading">
        <h1>Bookings</h1>
        <button className="btn primary" onClick={() => open()}>
          New booking
        </button>
      </div>
      <div className="card booking-list">
        <div className="availability">
          <strong>Available tonight</strong>
          {rooms.map((room) => (
            <span key={room}>
              {room}{' '}
              <b>
                {available(state, { ...stay, room })} / {settings.inventory[room]}
              </b>
            </span>
          ))}
        </div>
        <div className="filters">
          <label>
            <Search />
            <input
              aria-label="Search bookings"
              placeholder="Search guest, phone or reference"
              type="search"
              value={search}
              onChange={(e) => query(e.target.value)}
            />
          </label>
          <select aria-label="Filter by status" value={status} onChange={(e) => filter(e.target.value)}>
            <option value="">All statuses</option>
            {statuses.map((x) => (
              <option key={x} value={x}>
                {statusNames[x]}
              </option>
            ))}
          </select>
          <input
            title="Stays including this date, including departures"
            aria-label="Stay date"
            type="date"
            min="0001-01-01"
            max="9999-12-31"
            value={date}
            onChange={(e) => selectDate(e.target.value)}
          />
          <button
            className="btn"
            onClick={() => {
              selectDate(today())
              filter('')
              query('')
            }}
          >
            Today
          </button>
          {(search || status || date) && (
            <button
              className="reset"
              onClick={() => {
                query('')
                filter('')
                selectDate('')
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
                  <small>{b.plan}</small>
                </span>
                <strong>{price(b.quote.total)}</strong>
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
            <p>
              {bookings.length
                ? 'Try a different date, status or search.'
                : 'Create a booking from the rate calculator.'}
            </p>
          </div>
        )}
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
