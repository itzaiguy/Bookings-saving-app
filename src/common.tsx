import { useEffect, useRef, useState, type ReactNode } from 'react'
import { ChevronDown, ChevronLeft, ChevronRight, X } from 'lucide-react'
import type { Stay } from './model'

export const planNames = { BB: 'Bed & breakfast', HB: 'Half board', FB: 'Full board' }
export const meals = { BB: 'Breakfast', HB: 'Breakfast and dinner', FB: 'Breakfast, lunch and dinner' }
export const statusNames = {
  confirmed: 'Confirmed',
  'checked-in': 'Checked in',
  'checked-out': 'Checked out',
  cancelled: 'Cancelled',
}
export const price = (n: number, currency?: 'USD') =>
  currency === 'USD'
    ? 'USD ' + (n / 100).toLocaleString('en-US', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
    : 'LKR ' + n.toLocaleString('en-US')
export const count = (n: number, thing: string) =>
  n + ' ' + (n === 1 ? thing : thing === 'child' ? 'children' : thing + 's')
export const guests = (s: Stay) =>
  count(s.adults, 'adult') + (s.ages.length ? ', ' + count(s.ages.length, 'child') : '')
export const shortDate = (iso: string, year = true) =>
  new Date(iso + 'T12:00:00').toLocaleDateString('en-GB', {
    day: 'numeric',
    month: 'short',
    year: year ? 'numeric' : undefined,
  })
const iso = (date: Date) =>
  [
    String(date.getFullYear()).padStart(4, '0'),
    String(date.getMonth() + 1).padStart(2, '0'),
    String(date.getDate()).padStart(2, '0'),
  ].join('-')
export const today = () => iso(new Date())
export function advance(day: string, delta: number) {
  const d = new Date(day + 'T12:00:00')
  d.setDate(d.getDate() + delta)
  return iso(d)
}
export const newStay = (): Stay => ({
  checkIn: today(),
  checkOut: advance(today(), 1),
  room: 'Superior',
  plan: 'BB',
  adults: 2,
  ages: [],
  extraBed: false,
})
export function Modal({
  title,
  children,
  close,
}: {
  title: string
  children: ReactNode
  close: () => void
}) {
  const ref = useRef<HTMLDialogElement>(null)
  useEffect(() => {
    const el = ref.current!
    el.showModal()
    return () => el.close()
  }, [])
  return (
    <dialog
      ref={ref}
      aria-label={title}
      onCancel={(e) => {
        e.preventDefault()
        close()
      }}
      onClick={(e) => {
        if (e.target === ref.current) close()
      }}
    >
      <div className="dialog-body">
        <div className="spread">
          <h2>{title}</h2>
          <button aria-label="Close" className="icon-btn" onClick={close}>
            <X />
          </button>
        </div>
        {children}
      </div>
    </dialog>
  )
}
export function DateField({
  label,
  value,
  min,
  max,
  change,
}: {
  label: string
  value: string
  min?: string
  max?: string
  change: (v: string) => void
}) {
  const [open, set] = useState(false)
  const [month, show] = useState(value.slice(0, 7) + '-01')
  const frame = useRef<HTMLDivElement>(null)
  const button = useRef<HTMLButtonElement>(null)
  const d = new Date(month + 'T12:00:00')
  const first = advance(month, -((d.getDay() + 6) % 7))
  const last = iso(new Date(d.getFullYear(), d.getMonth() + 1, 0, 12))
  const pick = (day: string) => {
    change(day)
    set(false)
    button.current?.focus()
  }
  useEffect(() => {
    if (!open) return
    const picker = frame.current?.querySelector('.calendar')
    if (picker && picker.getBoundingClientRect().bottom > window.innerHeight - 8) {
      picker.scrollIntoView({ block: 'center' })
    }
    const click = (e: Event) => {
      if (!frame.current?.contains(e.target as Node)) set(false)
    }
    document.addEventListener('pointerdown', click)
    document.addEventListener('focusin', click)
    return () => {
      document.removeEventListener('pointerdown', click)
      document.removeEventListener('focusin', click)
    }
  }, [open])
  return (
    <div
      ref={frame}
      className="date-wrap"
      onKeyDown={(e) => {
        if (e.key === 'Escape') {
          set(false)
          button.current?.focus()
        }
      }}
    >
      <button
        ref={button}
        className="date-button"
        aria-expanded={open}
        onClick={() => {
          show(value.slice(0, 7) + '-01')
          set(!open)
        }}
      >
        <span>
          <small>{label}</small> <strong key={value}>{shortDate(value)}</strong>
        </span>
        <ChevronDown />
      </button>
      {open && (
        <div className="calendar card" role="group" aria-label={label + ' calendar'}>
          <div className="spread">
            <button
              className="icon-btn"
              aria-label="Previous month"
              disabled={!!min && month <= min}
              onClick={() => show(advance(month, -1).slice(0, 7) + '-01')}
            >
              <ChevronLeft />
            </button>
            <b>{d.toLocaleDateString('en-GB', { month: 'long', year: 'numeric' })}</b>
            <button
              className="icon-btn"
              aria-label="Next month"
              disabled={!!max && last >= max}
              onClick={() => show(advance(last, 1))}
            >
              <ChevronRight />
            </button>
          </div>
          <div className="cal-grid" key={month}>
            {['Mo', 'Tu', 'We', 'Th', 'Fr', 'Sa', 'Su'].map((day) => (
              <span key={day}>{day}</span>
            ))}
            {Array.from(
              { length: Math.ceil((Date.parse(last) - Date.parse(first) + 86400000) / 604800000) * 7 },
              (_, i) => {
                const day = advance(first, i)
                return day < month || day > last ? (
                  <span key={i} />
                ) : (
                  <button
                    key={i}
                    aria-label={shortDate(day)}
                    aria-pressed={day === value}
                    disabled={(!!min && day < min) || (!!max && day > max)}
                    onClick={() => pick(day)}
                  >
                    {+day.slice(-2)}
                  </button>
                )
              },
            )}
          </div>
          <input
            type="date"
            aria-label={'Enter ' + label + ' date'}
            defaultValue={value}
            key={value}
            min={min}
            max={max}
            onKeyDown={(e) => {
              if (e.key === 'Enter' && e.currentTarget.value && e.currentTarget.reportValidity())
                pick(e.currentTarget.value)
            }}
          />
          <button
            className="btn"
            onClick={(e) => {
              const el = e.currentTarget.previousElementSibling as HTMLInputElement
              if (el.value && el.reportValidity()) pick(el.value)
            }}
          >
            Set
          </button>
        </div>
      )}
    </div>
  )
}
