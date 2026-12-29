import { useMemo } from 'react'
import { ChevronLeft, ChevronRight } from 'lucide-react'
import { monthOccupancy, rooms, type State, type Room } from './model'
import { advance, shortDate, today } from './common'

export function BookingCalendar({
  state,
  month,
  date,
  room,
  onDate,
  onRoom,
  onMonth,
}: {
  state: State
  month: string
  date: string
  room?: Room
  onDate: (day: string) => void
  onRoom: (room?: Room) => void
  onMonth: (month: string) => void
}) {
  const first = new Date(month + 'T12:00:00')
  const days = new Date(first.setMonth(first.getMonth() + 1, 0)).getDate()
  const counts = useMemo(() => monthOccupancy(state.bookings, month, days), [month, days, state.bookings])
  const now = today()
  const active = date || (now.slice(0, 7) === month.slice(0, 7) ? now : month)
  const inventory = rooms.map((r) => state.settings.inventory[r])
  const capacity = inventory.reduce((a, b) => a + b)
  const offset = (new Date(month + 'T12:00:00').getDay() + 6) % 7
  const occupied = counts[Number(active.slice(-2)) - 1]
  return (
    <section className="card booking-calendar" aria-label="Booking calendar">
      <div className="cal-top">
        <h2 aria-live="polite">{first.toLocaleDateString('en-GB', { month: 'long', year: 'numeric' })}</h2>
        <button className="jump" onClick={() => onDate(now)}>
          Today
        </button>
        <button
          aria-label="Previous month"
          disabled={month === '0001-01-01'}
          onClick={() => onMonth(advance(month, -1).slice(0, 7) + '-01')}
        >
          <ChevronLeft />
        </button>
        <button
          aria-label="Next month"
          disabled={month === '9998-12-01'}
          onClick={() => onMonth(advance(month, days))}
        >
          <ChevronRight />
        </button>
      </div>
      <div className="month-days" key={month}>
        {['Mo', 'Tu', 'We', 'Th', 'Fr', 'Sa', 'Su'].map((d) => (
          <span key={d}>{d}</span>
        ))}
        {counts.map((used, i) => {
          const day = advance(month, i)
          const free = capacity - used.reduce((a, b) => a + b)
          const label =
            shortDate(day) +
            ', ' +
            free +
            ' available' +
            rooms.map((r, j) => (used[j] ? ', ' + used[j] + ' ' + r + ' booked' : '')).join('')
          return (
            <button
              key={day}
              style={i === 0 ? { gridColumnStart: offset + 1 } : undefined}
              aria-label={label}
              title={label}
              aria-current={day === now ? 'date' : undefined}
              aria-pressed={day === date}
              className={free === 0 ? 'full' : ''}
              onClick={() => onDate(day === date ? '' : day)}
            >
              {i + 1}
              <span className="marks">
                {used.map((n, j) => (n > 0 ? <i key={j} className={'dot d' + j} /> : null))}
              </span>
            </button>
          )
        })}
      </div>
      <div className="cal-summary spread">
        <strong>Available · {shortDate(active, false)}</strong>
        {date && <button onClick={() => onDate('')}>All dates</button>}
      </div>
      <div className="room-counts">
        {rooms.map((r, j) => (
          <button
            key={r}
            aria-pressed={room === r}
            aria-description="Filter bookings by room type"
            onClick={() => {
              if (!date) onDate(active)
              onRoom(room === r ? undefined : r)
            }}
          >
            <span>
              <i className={'dot d' + j} />
              {r}
            </span>
            <strong>{inventory[j] - occupied[j]}</strong> / {inventory[j]}
          </button>
        ))}
      </div>
    </section>
  )
}
