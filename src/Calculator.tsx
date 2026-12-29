import { device, printQuote } from './device'
import { useState, useRef, useMemo, type FormEvent } from 'react'
import { ChevronRight, ChevronLeft, Minus, ChevronUp, Plus } from 'lucide-react'
import {
  available,
  plans,
  rooms,
  quote,
  sameStay,
  saveBooking,
  type Booking,
  type BookingInput,
  type Quote,
  type Stay,
  type State,
} from './model'
import {
  DateField,
  Modal,
  advance,
  count,
  guests,
  meals,
  newStay,
  planNames,
  price,
  shortDate,
  today,
  statusNames,
} from './common'

type Props = {
  state: State
  stay: Stay
  setStay: (s: Stay) => void
  editing?: Booking
  stopEdit: () => void
  ratePage: () => void
  notify: (msg: string) => void
  complete: (state: State) => void
}

function Stepper({
  label,
  value,
  min,
  update,
}: {
  label: string
  value: number
  min: number
  update: (v: number) => void
}) {
  return (
    <div className="step">
      <span>{label}</span>
      <button disabled={value <= min} aria-label={'Decrease ' + label} onClick={() => update(value - 1)}>
        <Minus />
      </button>
      <b key={value}>{value}</b>
      <button disabled={value >= 3} aria-label={'Increase ' + label} onClick={() => update(value + 1)}>
        <Plus />
      </button>
    </div>
  )
}
function RateLines({ q, s }: { q: Quote; s: Stay }) {
  const nights = count(q.nights, 'night')
  return (
    <div className="cost">
      <div>
        <span>Room rate × {nights}</span>
        <strong>{price(q.room * q.nights, q.currency)}</strong>
      </div>
      {!!q.paidChildren && (
        <div>
          <span>
            {count(q.paidChildren, 'child')} × {nights}
          </span>
          <strong>{price(q.children * q.nights, q.currency)}</strong>
        </div>
      )}
      {!!q.freeChildren && (
        <div>
          <span>{count(q.freeChildren, 'child')}</span>
          <strong>Free</strong>
        </div>
      )}
      {q.adults > s.adults && <small>{count(q.adults - s.adults, 'child')} billed at adult rate</small>}
      {s.extraBed && (
        <div>
          <span>Extra bed × {nights}</span>
          <strong>{price(q.bed * q.nights, q.currency)}</strong>
        </div>
      )}
    </div>
  )
}
export function Breakdown({ s, q }: { s: Stay; q: Quote }) {
  return (
    <>
      <div className="details">
        <div>
          <span>Room type</span>
          <strong>
            {s.room}
            {'roomNumber' in s && s.roomNumber ? ' #' + s.roomNumber : ''}
          </strong>
        </div>
        <div>
          <span>Meal plan</span>
          <strong>{planNames[s.plan]}</strong>
        </div>
        <div>
          <span>Guests</span>
          <strong>{guests(s)}</strong>
        </div>
        {s.ages.length > 0 && (
          <div>
            <span>Child ages</span>
            <strong>{s.ages.join(', ')}</strong>
          </div>
        )}
        <div>
          <span>Extra bed</span>
          <strong>{s.extraBed ? 'Yes' : 'No'}</strong>
        </div>
      </div>
      <RateLines q={q} s={s} />
      <div className="spread total" aria-live="polite">
        <strong>Total</strong>
        <span>{price(q.total, q.currency)}</span>
      </div>
    </>
  )
}
export function quoteText(hotel: string, s: Stay, q: Quote) {
  return [
    hotel,
    shortDate(s.checkIn) + ' – ' + shortDate(s.checkOut) + ' · ' + count(q.nights, 'night'),
    s.room +
      ('roomNumber' in s && s.roomNumber ? ' #' + s.roomNumber : '') +
      ' · ' +
      planNames[s.plan] +
      ' (' +
      meals[s.plan] +
      ')',
    guests(s) + (s.ages.length ? ' · Ages ' + s.ages.join(', ') : ''),
    'Room for ' +
      count(q.adults, 'adult') +
      ' × ' +
      count(q.nights, 'night') +
      ' — ' +
      price(q.room * q.nights, q.currency),
    q.paidChildren && count(q.paidChildren, 'child') + ' — ' + price(q.children * q.nights, q.currency),
    q.freeChildren && count(q.freeChildren, 'child') + ' — Free',
    s.extraBed && 'Extra bed — ' + price(q.bed * q.nights, q.currency),
    'Total — ' + price(q.total, q.currency),
  ]
    .filter(Boolean)
    .join('\n')
}
export function CopyQuote({ text, notify }: { text: string; notify: Props['notify'] }) {
  const [fallback, setFallback] = useState(false)
  return (
    <>
      <button
        className="btn"
        title="Copy quote"
        aria-label="Copy quote"
        onClick={async () => {
          try {
            if (device) device.copyQuote(text)
            else await navigator.clipboard.writeText(text)
            notify('Quote copied')
          } catch {
            setFallback(true)
          }
        }}
      >
        Copy quote
      </button>
      {fallback && (
        <Modal title="Copy quote" close={() => setFallback(false)}>
          <textarea
            className="copy-text"
            rows={10}
            readOnly
            onFocus={(e) => e.target.select()}
            value={text}
          />
        </Modal>
      )}
    </>
  )
}
function Book({
  s,
  q,
  editing,
  close,
  state,
  complete,
}: Pick<Props, 'editing' | 'state' | 'complete'> & { s: Stay; q: Quote; close: () => void }) {
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const [changed, setChanged] = useState(false)
  const cancel = () => {
    if (!busy && (!changed || confirm('Discard guest details?'))) close()
  }
  async function save(e: FormEvent<HTMLFormElement>) {
    e.preventDefault()
    const data = new FormData(e.currentTarget)
    if (busy) return
    setBusy(true)
    const input: BookingInput = {
      ...s,
      name: String(data.get('name')),
      phone: String(data.get('phone')),
      roomNumber: String(data.get('roomNumber')),
      notes: String(data.get('notes')),
      status: editing?.status ?? 'confirmed',
    }
    try {
      complete(await saveBooking(state, input, editing?.id))
    } catch (e) {
      setError((e as Error).message)
      setBusy(false)
    }
  }
  return (
    <Modal title={editing ? 'Edit booking' : 'Create booking'} close={cancel}>
      <p className="modal-sub">
        {s.room} · {planNames[s.plan]} · {guests(s)}
        <br />
        {shortDate(s.checkIn)} – {shortDate(s.checkOut)}
      </p>
      <form className="book-form" onSubmit={save} onChange={() => setChanged(true)}>
        <label>
          Guest name
          <input
            name="name"
            required
            maxLength={120}
            autoComplete="off"
            defaultValue={editing?.name}
            placeholder="Full name"
          />
        </label>
        <div className="guest-fields">
          <label>
            Phone number <small>(optional)</small>
            <input
              name="phone"
              type="tel"
              maxLength={50}
              autoComplete="off"
              defaultValue={editing?.phone}
            />
          </label>
          <label>
            Room no. <small>(optional)</small>
            <input name="roomNumber" maxLength={24} autoComplete="off" defaultValue={editing?.roomNumber} />
          </label>
        </div>
        <label>
          Notes <small>(optional)</small>
          <textarea name="notes" rows={2} maxLength={2000} defaultValue={editing?.notes} />
        </label>
        <div className="spread">
          <strong>{editing ? statusNames[editing.status] : 'Booking total'}</strong>
          <b>{price(q.total, q.currency)}</b>
        </div>
        {state.settings.sampleRates && !q.currency && <small>Sample rates</small>}
        {editing?.quote.currency && !q.currency && (
          <small>This change replaces the original USD quote with current LKR rates.</small>
        )}
        {error && (
          <p className="error" role="alert">
            {error}
          </p>
        )}
        <button className="btn primary" disabled={busy}>
          {editing ? 'Save changes' : 'Confirm booking'}
        </button>
      </form>
    </Modal>
  )
}
export default function Calculator({
  state,
  stay: s,
  setStay,
  editing,
  stopEdit,
  ratePage,
  notify,
  complete,
}: Props) {
  const [modal, show] = useState(false)
  const [detail, showDetail] = useState(false)
  const swipe = useRef<[number, number] | null>(null)
  const [cover, setCover] = useState(!editing && s.room === 'Superior')
  const roomIndex = rooms.indexOf(s.room)
  const remainingRooms = useMemo(
    () =>
      rooms.map((room) =>
        available(state, { room, checkIn: s.checkIn, checkOut: s.checkOut }, editing?.id),
      ),
    [state, s.checkIn, s.checkOut, editing?.id],
  )
  function chooseRoom(room: Stay['room']) {
    setCover(false)
    update({ room })
  }
  function move(by: number) {
    chooseRoom(rooms[(roomIndex + by + rooms.length) % rooms.length])
  }
  const update = (patch: Partial<Stay>) => setStay({ ...s, ...patch })
  const { settings } = state
  const locked = editing && sameStay(s, editing)
  let q: Quote | undefined,
    error = ''
  const left = remainingRooms[roomIndex]
  try {
    if (s.ages.includes(-1)) throw new Error('Select each child’s age to see the total.')
    q = locked ? editing.quote : quote(s, settings)
  } catch (e) {
    error = (e as Error).message
  }
  const soldOut = left < 1 && !!q
  const action = editing ? 'Review changes' : 'Create booking'
  const firstDate = editing && editing.checkIn < today() ? editing.checkIn : today()
  const text = q ? quoteText(settings.hotel, s, q) : ''

  const nights = (Date.parse(s.checkOut) - Date.parse(s.checkIn)) / 86400000
  const reset = () => {
    if (editing) return stopEdit()
    setCover(true)
    setStay(newStay())
  }
  const begin = () => {
    showDetail(false)
    show(true)
  }
  const resetUI = (
    <button className="reset" onClick={reset}>
      {editing ? 'Cancel edit' : 'Reset'}
    </button>
  )
  const bookButton = (
    <button className="btn primary book" disabled={!q || soldOut} onClick={begin}>
      {action}
    </button>
  )
  const preview = (patch: Partial<Stay>) => {
    try {
      if (locked && !editing.quote.currency && sameStay({ ...s, ...patch }, editing))
        return editing.quote.room
      return quote({ ...s, ...patch, extraBed: false, ages: s.ages.filter((a) => a !== -1) }, settings).room
    } catch {
      return null
    }
  }
  return (
    <>
      <div className="workspace">
        <section className="photograph" aria-label="Room type">
          <div
            className="room-picture"
            onTouchStart={(e) => {
              swipe.current = [e.touches[0].clientX, e.touches[0].clientY]
            }}
            onTouchEnd={(e) => {
              if (!swipe.current) return
              const dx = e.changedTouches[0].clientX - swipe.current[0],
                dy = e.changedTouches[0].clientY - swipe.current[1]
              if (Math.abs(dx) > 48 && Math.abs(dx) > Math.abs(dy) * 1.4) move(dx < 0 ? 1 : -1)
              swipe.current = null
            }}
          >
            <img
              className={cover ? 'active' : ''}
              src="/pool.webp"
              fetchPriority="high"
              alt=""
              draggable={false}
            />
            {rooms.map((room) => (
              <img
                key={room}
                className={!cover && room === s.room ? 'active' : ''}
                src={'/' + room.toLowerCase().replace(' ', '-') + '.webp'}
                alt=""
                draggable={false}
              />
            ))}
            <div className="picture-text">
              <div aria-live="polite">
                <span>{count(left, 'room')} available</span>
              </div>
              <div className="room-arrows">
                <button aria-label="Previous room type" onClick={() => move(-1)}>
                  <ChevronLeft />
                </button>
                <button aria-label="Next room type" onClick={() => move(1)}>
                  <ChevronRight />
                </button>
              </div>
            </div>
          </div>
          <div className="room-bar">
            <div className="room-name" key={s.room} aria-live="polite">
              <div className="display-room">{s.room}</div>
              <span>{q ? price(q.room, q.currency) + ' / night' : '—'}</span>
            </div>
            <div className="room-choices">
              {rooms.map((room, i) => {
                const remaining = remainingRooms[i]
                const nightly = preview({ room })
                return (
                  <button
                    key={room}
                    aria-pressed={s.room === room}
                    onClick={() => chooseRoom(room)}
                    title={[
                      room,
                      count(remaining, 'room') + ' available',
                      nightly !== null && price(nightly),
                    ]
                      .filter(Boolean)
                      .join(' · ')}
                  >
                    <img src={'/' + room.toLowerCase().replace(' ', '-') + '.webp'} alt="" />
                    <span className="sr-only">
                      {room}{' '}
                      <small>{remaining ? (nightly === null ? '—' : price(nightly)) : 'Sold out'}</small>
                    </span>
                  </button>
                )
              })}
            </div>
          </div>
        </section>
        <div className="desk">
          <section className="controls" aria-label="Stay details">
            <div className="spread desk-title">
              <h1>{editing ? 'Edit booking' : 'Stay details'}</h1>
              {resetUI}
            </div>
            <div className="date-pair">
              <DateField
                label="Check-in"
                value={s.checkIn}
                min={firstDate}
                max="9998-12-31"
                change={(checkIn) => {
                  const keep = s.checkOut > checkIn && s.checkOut <= advance(checkIn, 365)
                  update({ checkIn, checkOut: keep ? s.checkOut : advance(checkIn, 1) })
                }}
              />

              <DateField
                label="Check-out"
                value={s.checkOut}
                min={advance(s.checkIn, 1)}
                max={advance(s.checkIn, 365)}
                change={(checkOut) => update({ checkOut })}
              />
            </div>
            <div className="guests">
              <div className="pair">
                <Stepper label="Adults" min={1} value={s.adults} update={(adults) => update({ adults })} />
                <Stepper
                  label="Children"
                  min={0}
                  value={s.ages.length}
                  update={(n) => update({ ages: n > s.ages.length ? [...s.ages, -1] : s.ages.slice(0, n) })}
                />
              </div>
              {s.ages.length > 0 && (
                <div className="ages">
                  {s.ages.map((age, i) => (
                    <label key={i}>
                      Child {i + 1} age
                      <select
                        value={age}
                        onChange={(e) =>
                          update({ ages: s.ages.map((a, j) => (i === j ? +e.target.value : a)) })
                        }
                      >
                        <option value={-1} disabled>
                          Select age
                        </option>
                        {Array.from({ length: 18 }, (_, j) => (
                          <option key={j} value={j}>
                            {j}
                            {j < settings.freeUnder ? ' · Free' : j >= settings.adultFrom ? ' · Adult' : ''}
                          </option>
                        ))}
                      </select>
                    </label>
                  ))}
                </div>
              )}
            </div>

            <div className="meal-section">
              <div className="spread field-label">
                <span>Meal plan</span>
                <span>LKR / night</span>
              </div>
              <div className="plan-tray">
                {plans.map((plan) => {
                  const rate = preview({ plan })
                  return (
                    <button
                      key={plan}
                      aria-pressed={s.plan === plan}
                      className="meal"
                      title={meals[plan]}
                      onClick={() => update({ plan })}
                    >
                      <span>{plan === 'BB' ? 'Breakfast' : planNames[plan]}</span>
                      <strong>{rate !== null ? rate.toLocaleString('en-US') : '—'}</strong>
                    </button>
                  )
                })}
              </div>
            </div>
            <div className="bed-row">
              <strong>Extra bed</strong>
              <span>
                +{' '}
                {price(
                  locked && !editing.quote.currency && s.extraBed
                    ? editing.quote.bed
                    : settings.rates[s.room][s.plan].bed,
                )}{' '}
                / night
              </span>
              <button
                aria-label="Extra bed"
                role="switch"
                aria-checked={s.extraBed}
                onClick={() => update({ extraBed: !s.extraBed })}
              >
                <span />
              </button>
            </div>
            {editing && (
              <small>
                {locked
                  ? q?.currency
                    ? 'Original USD total kept. Stay changes use LKR.'
                    : 'Original booking price'
                  : 'Current LKR rates applied'}
              </small>
            )}
          </section>
          <section className="summary" aria-label="Quote summary">
            {error && (
              <p className="error" role="alert">
                {error}
              </p>
            )}
            {soldOut && (
              <p className="error" role="alert">
                No {s.room} rooms available for this stay.
              </p>
            )}
            <div className="checkout">
              <div className="sr-only">
                {s.room}, {planNames[s.plan]}, {guests(s)}{' '}
                {q?.freeChildren ? count(q.freeChildren, 'child') + ' Free' : ''}
              </div>
              <button
                className="total"
                title="View price breakdown"
                aria-haspopup="dialog"
                disabled={!q}
                onClick={() => showDetail(true)}
              >
                <span className="sr-only">View quote </span>
                <small>
                  Total for {count(nights, 'night')} <ChevronUp />
                </small>
                <strong aria-live="polite">
                  <span key={q?.total}>{q ? price(q.total, q.currency) : '—'}</span>
                </strong>
              </button>
              {bookButton}
            </div>
          </section>
        </div>
      </div>
      {detail && q && (
        <Modal title="Quote summary" close={() => showDetail(false)}>
          <p className="modal-sub">
            {shortDate(s.checkIn)} – {shortDate(s.checkOut)} · {count(nights, 'night')}
          </p>
          {settings.sampleRates && !editing && (
            <button className="sample" onClick={ratePage}>
              Sample rates
            </button>
          )}
          <Breakdown s={s} q={q} />
          <div className="quote-actions">
            {bookButton}
            {!soldOut && (
              <div className="dialog-actions">
                <CopyQuote text={text} notify={notify} />
                <button className="btn" onClick={printQuote}>
                  Print
                </button>
              </div>
            )}
          </div>
        </Modal>
      )}
      {modal && q && (
        <Book s={s} q={q} state={state} editing={editing} close={() => show(false)} complete={complete} />
      )}
      <div className="print-only">
        <h1>Room quote</h1>
        {text}
      </div>
    </>
  )
}
