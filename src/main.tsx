import { device, phoneStore } from './device'
import { useEffect, useState, useRef } from 'react'
import { createRoot } from 'react-dom/client'
import { Settings as Gear, Check } from 'lucide-react'
import {
  load,
  usePhoneStore,
  recoverPhone,
  restore,
  saveSettings,
  type Booking,
  type State,
  type Stay,
  type Settings as Hotel,
  type Room,
  type Plan,
} from './model'
import { newStay } from './common'
import Calculator from './Calculator'
import Bookings from './Bookings'
import { RateChart, Settings } from './Rates'
import './styles.css'
import './calendar.css'

if (device) usePhoneStore(phoneStore)
const nav = ['Home', 'Bookings', 'Rate chart', 'Settings'] as const
type Page = (typeof nav)[number]
function App() {
  const [state, setState] = useState<State>(),
    [failure, fail] = useState('')
  const [page, change] = useState<Page>('Home'),
    [dirty, setDirty] = useState(false)
  const [stay, setStay] = useState<Stay>(newStay),
    [editing, edit] = useState<Booking>(),
    [focus, select] = useState<string>()
  const [toast, tell] = useState(''),
    timer = useRef<number>(0)
  function notify(msg: string) {
    tell(msg)
    clearTimeout(timer.current)
    timer.current = window.setTimeout(() => tell(''), 2700)
  }
  const channel = useRef<BroadcastChannel | null>(null)
  const [latest, mark] = useState(0)
  function set(next: State) {
    setState(next)
    channel.current?.postMessage(next.revision)
  }
  useEffect(() => {
    if ('BroadcastChannel' in window) {
      const c = new BroadcastChannel('palmstay-revisions')
      channel.current = c
      c.onmessage = ({ data }) => {
        if (Number.isSafeInteger(data)) mark((n) => Math.max(n, data))
      }
    }
    load()
      .then(setState)
      .catch((e) => fail(e.message))
    return () => channel.current?.close()
  }, [])
  useEffect(() => {
    if (!dirty && !editing) return
    function warn(e: BeforeUnloadEvent) {
      e.preventDefault()
      e.returnValue = true
    }
    window.addEventListener('beforeunload', warn)
    return () => window.removeEventListener('beforeunload', warn)
  }, [dirty, editing])
  useEffect(() => {
    document.title = page + ' · Palmstay'
    window.scrollTo(0, 0)
  }, [page])
  if (failure)
    return (
      <main>
        <h1>Storage unavailable</h1>
        <p>{failure}</p>
        <button className="btn" onClick={() => location.reload()}>
          Retry
        </button>
        {device && (
          <label className="btn">
            Restore backup
            <input
              hidden
              type="file"
              accept=".json,application/json"
              onChange={async (e) => {
                const f = e.target.files?.[0]
                e.target.value = ''
                if (!f || !confirm('Replace local data with this backup?')) return
                try {
                  if (f.size > 32 * 1024 * 1024) throw new Error('Select a backup up to 32 MB.')
                  setState(await recoverPhone(await f.text()))
                  fail('')
                } catch (error) {
                  fail((error as Error).message)
                }
              }}
            />
          </label>
        )}
      </main>
    )
  if (!state) return <main>Opening Palmstay…</main>
  const go = (next: Page) => {
    if (next === page) return
    if ((dirty || editing) && !confirm('Discard unsaved changes?')) return
    if (editing) {
      edit(undefined)
      setStay(newStay())
    }
    select(undefined)
    setDirty(false)
    change(next)
  }
  function open(b?: Booking, preset?: Stay) {
    edit(b)
    setStay(b ?? preset ?? newStay())
    change('Home')
  }
  const props = {
    state,
    setDirty,
    onQuote: (room: Room, plan: Plan, adults = 2) => {
      setStay({ ...newStay(), room, plan, adults })
      change('Home')
    },
    onSave: async (s: Hotel) => {
      set(await saveSettings(state, s))
      notify('Changes saved locally')
    },
    onRestore: async (json: string) => {
      set(await restore(state, json))
      setStay(newStay())
      notify('Backup restored')
    },
  }
  return (
    <>
      <header className="top">
        <div className="top-inner">
          <button className="brand" onClick={() => go('Home')} aria-label="Palmstay home">
            Palmstay
          </button>
          <nav aria-label="Main">
            {nav.slice(0, 3).map((p) => (
              <button key={p} aria-current={page === p ? 'page' : undefined} onClick={() => go(p)}>
                {p}
              </button>
            ))}
          </nav>
          <div className="device">
            <button
              className="icon-btn"
              aria-current={page === 'Settings' ? 'page' : undefined}
              aria-label="Settings"
              title="Settings and backup"
              onClick={() => go('Settings')}
            >
              <Gear />
            </button>
          </div>
        </div>
      </header>
      <main key={page} className={page === 'Home' ? 'calculator-page' : 'inner-page'}>
        {latest > state.revision && (
          <div role="alert" className="stale">
            Bookings or rates changed in another tab.{' '}
            <button onClick={() => location.reload()}>Reload to get the latest data</button>
          </div>
        )}
        {page === 'Home' ? (
          <Calculator
            state={state}
            stay={stay}
            setStay={setStay}
            editing={editing}
            notify={notify}
            stopEdit={() => go('Bookings')}
            ratePage={() => go('Rate chart')}
            complete={(next) => {
              set(next)
              select(editing?.id ?? next.bookings[0].id)
              notify(editing ? 'Booking updated' : 'Booking confirmed')
              edit(undefined)
              setStay(newStay())
              change('Bookings')
            }}
          />
        ) : page === 'Bookings' ? (
          <Bookings state={state} open={open} update={set} notify={notify} focus={focus} />
        ) : page === 'Rate chart' ? (
          <RateChart {...props} />
        ) : (
          <Settings {...props} />
        )}
      </main>
      <div role="status" className="toast">
        {toast && (
          <>
            <Check />
            {toast}
          </>
        )}
      </div>
    </>
  )
}
createRoot(document.getElementById('root')!).render(<App />)
if (!device && import.meta.env.PROD && 'serviceWorker' in navigator)
  navigator.serviceWorker.register('/sw.js').catch(() => console.warn('Offline cache unavailable'))
