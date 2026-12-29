import { device, phoneStore, saveBackup } from './device'
import { useEffect, useRef, useState, type FormEvent } from 'react'
import {
  backup,
  earlierBrowserData,
  parseBackup,
  plans,
  rooms,
  type Plan,
  type Rate,
  type Room,
  type Settings as HotelSettings,
  type State,
} from './model'
import { count, meals, Modal, planNames as names, today } from './common'
import './rates.css'

type Props = {
  state: State
  onSave: (settings: HotelSettings) => Promise<void>
  onRestore: (json: string) => Promise<void>
  onQuote: (room: Room, plan: Plan, adults?: 1 | 2 | 3) => void
  setDirty: (dirty: boolean) => void
}

const options = [
  { field: 'single', title: '1 adult', adults: 1 },
  { field: 'double', title: '2 adults', adults: 2 },
  { field: 'triple', title: '3 adults', adults: 3 },
  { field: 'child', title: 'Child' },
  { field: 'bed', title: 'Extra bed' },
] as const
const number = new Intl.NumberFormat('en-US')

function RoomPhoto({ room }: { room: Room }) {
  return <img className="rs-photo" alt="" src={`/${room.toLowerCase().replace(' ', '-')}.webp`} />
}

function errorText(e: unknown) {
  return e instanceof Error ? e.message : 'Something went wrong. Please try again.'
}

// Hold the form's original settings until save or discard. Never overwrite newer edits from another tab.
function useSettingsForm({ state, onSave, setDirty }: Props) {
  const [base, setBase] = useState<State>()
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const dirty = !!base
  useEffect(() => {
    setDirty(dirty)
    return () => setDirty(false)
  }, [dirty, setDirty])

  function reset() {
    setError('')
    setBase(undefined)
  }

  async function save(next: HotelSettings) {
    if (busy) return false
    if (base && JSON.stringify(base.settings) !== JSON.stringify(state.settings)) {
      setError('The hotel settings changed in another tab. Discard your changes and try again.')
      return false
    }
    setBusy(true)
    try {
      await onSave(next)
      reset()
      return true
    } catch (e) {
      setError(errorText(e))
      return false
    } finally {
      setBusy(false)
    }
  }

  return {
    settings: base?.settings ?? state.settings,
    revision: base?.revision ?? state.revision,
    dirty,
    error,
    busy,
    reset,
    save,
    change: () => {
      setBase(base ?? state)
      setError('')
    },
  }
}

export function RateChart(props: Props) {
  const [editing, setEditing] = useState(false)
  const [field, setField] = useState<keyof Rate>('double')
  const form = useSettingsForm(props)
  const { settings } = form
  const selected = options.find((option) => option.field === field)!
  const adults = 'adults' in selected ? selected.adults : undefined

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const data = new FormData(event.currentTarget)
    const rates = structuredClone(settings.rates)
    for (const room of rooms)
      for (const plan of plans)
        for (const opt of options) {
          rates[room][plan][opt.field] = Number(data.get(`${room}-${plan}-${opt.field}`))
        }
    if (await form.save({ ...settings, rates, sampleRates: false })) {
      setEditing(false)
      window.scrollTo(0, 0)
    }
  }

  return (
    <div className="rs">
      <div className="rs-top">
        <h1>Rate chart</h1>
        {!editing && (
          <button className="btn primary" onClick={() => setEditing(true)}>
            Edit rates
          </button>
        )}
      </div>

      {editing ? (
        <form key={form.revision} onSubmit={submit} onChange={form.change}>
          <div className="rs-info">
            <p>
              Enter whole LKR amounts per night. Adult rates cover the entire room. Child and extra bed
              charges are added separately.
            </p>
            {settings.sampleRates && (
              <p>These are sample prices. Saving will make them your active rates for new quotes.</p>
            )}
          </div>
          <fieldset disabled={form.busy} className="rs-group">
            {rooms.map((room) => (
              <section className="card rs-editor" key={room}>
                <div className="rs-editor-title">
                  <RoomPhoto room={room} />
                  <h2>{room}</h2>
                </div>
                <div className="rs-grid rs-col-labels" aria-hidden="true">
                  <span>Meal plan</span>
                  {options.map((opt) => (
                    <span key={opt.field}>{opt.title}</span>
                  ))}
                </div>
                {plans.map((plan) => (
                  <div className="rs-grid rs-edit-row" key={plan}>
                    <strong>{names[plan]}</strong>
                    {options.map((opt) => (
                      <label key={opt.field}>
                        <span>{opt.title}</span>
                        <input
                          className="rs-input"
                          type="number"
                          inputMode="numeric"
                          min={0}
                          max={10000000}
                          required
                          name={`${room}-${plan}-${opt.field}`}
                          aria-label={`${room} ${plan} ${opt.title} in LKR`}
                          defaultValue={settings.rates[room][plan][opt.field]}
                        />
                      </label>
                    ))}
                  </div>
                ))}
              </section>
            ))}
          </fieldset>
          <div className="card rs-save">
            {form.error && <p role="alert">{form.error}</p>}
            <button
              className="btn"
              type="button"
              disabled={form.busy}
              onClick={() => {
                form.reset()
                setEditing(false)
                window.scrollTo(0, 0)
              }}
            >
              Cancel
            </button>
            <button className="btn primary" type="submit" disabled={form.busy}>
              Save rates
            </button>
          </div>
        </form>
      ) : (
        <>
          <section className="card rs-chart">
            <div className="rs-chart-head">
              <h2>
                Nightly rates <span> LKR</span>
              </h2>
              <div className="rs-pick" role="group" aria-label="Rate type">
                {options.map((opt) => (
                  <button
                    key={opt.field}
                    aria-pressed={field === opt.field}
                    onClick={() => setField(opt.field)}
                  >
                    {opt.title}
                  </button>
                ))}
              </div>
            </div>
            <table>
              <thead>
                <tr>
                  <th scope="col">Room type</th>
                  {plans.map((plan) => (
                    <th key={plan} scope="col">
                      <span>{names[plan]} </span>
                      <abbr title={names[plan]}>{plan}</abbr>
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {rooms.map((room) => (
                  <tr key={room}>
                    <th scope="row">
                      <div>
                        <RoomPhoto room={room} />
                        {room}
                      </div>
                    </th>
                    {plans.map((plan) => {
                      const amount = number.format(settings.rates[room][plan][field])
                      return (
                        <td key={plan}>
                          {adults ? (
                            <button
                              onClick={() => props.onQuote(room, plan, adults)}
                              aria-label={`Quote ${room} ${plan}, ${selected.title}, LKR ${amount}`}
                            >
                              {amount}
                            </button>
                          ) : (
                            `+ ${amount}`
                          )}
                        </td>
                      )
                    })}
                  </tr>
                ))}
              </tbody>
            </table>
            <div className="rs-caption">
              <span>
                {adults
                  ? 'Select a price to start a quote.'
                  : field === 'child'
                    ? `Added for each child aged ${settings.freeUnder}–${settings.adultFrom - 1} per night.`
                    : 'Added per extra bed per night.'}
              </span>
              {settings.sampleRates && <strong>Sample rates</strong>}
            </div>
          </section>
          <div className="card rs-meals">
            {plans.map((plan) => (
              <div key={plan}>
                <span>{plan}</span>
                <div>
                  <strong>{names[plan]}</strong>
                  <p>{meals[plan]}</p>
                </div>
              </div>
            ))}
          </div>
        </>
      )}
    </div>
  )
}

function Backups({
  state,
  onRestore,
  disabled,
}: Pick<Props, 'state' | 'onRestore'> & { disabled: boolean }) {
  const upload = useRef<HTMLInputElement>(null)
  const [file, setFile] = useState<{ json: string; hotel: string; count: number; revision: number }>()
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  function download() {
    setError('')
    try {
      saveBackup(backup(state), `palmstay-${today()}.json`)
    } catch (e) {
      setError(errorText(e))
    }
  }

  async function preview(f: File | Promise<string | null>) {
    setError('')
    setBusy(true)
    try {
      if (f instanceof File && f.size > 32 * 1024 * 1024)
        throw new Error('Choose a backup of 32 MB or less.')
      const json = await (f instanceof File ? f.text() : f)
      if (!json) throw new Error('No earlier copy found.')
      const next = parseBackup(json)
      setFile({ json, hotel: next.settings.hotel, count: next.bookings.length, revision: state.revision })
    } catch (e) {
      setError(errorText(e))
    } finally {
      setBusy(false)
    }
  }

  async function restoreFile() {
    if (!file || busy) return
    setBusy(true)
    try {
      if (file.revision !== state.revision)
        throw new Error('Local data changed. Review your bookings before restoring.')
      await onRestore(file.json)
    } catch (e) {
      setError(errorText(e))
    } finally {
      setFile(undefined)
      setBusy(false)
    }
  }

  return (
    <section className="card rs-panel rs-backups">
      <h2>Data & backups</h2>
      <div className="rs-local">
        <div>
          <strong>Stored in this {device ? 'app' : 'browser'}</strong>
          <p>
            {device
              ? 'JSON and recovery copies stay on this phone. Export before uninstalling.'
              : 'Clearing site data removes your bookings and rates. Download a backup before switching devices or browsers.'}
          </p>
        </div>
      </div>
      <p>Backups include guest details in plain text. Keep them in a private, secure location.</p>
      <button className="btn" disabled={disabled || busy} onClick={download}>
        Download backup
      </button>
      <button className="btn" disabled={disabled || busy} onClick={() => upload.current?.click()}>
        Restore backup
      </button>
      {device && (
        <details>
          <summary>Recovery options</summary>
          <button
            className="btn"
            disabled={disabled || busy}
            onClick={() => preview(phoneStore.read(true))}
          >
            Previous save
          </button>
          <button className="btn" disabled={disabled || busy} onClick={() => preview(earlierBrowserData())}>
            Original app data
          </button>
        </details>
      )}
      <input
        ref={upload}
        hidden
        type="file"
        accept="application/json,.json"
        aria-label="Choose backup file"
        onChange={(e) => {
          const f = e.target.files?.[0]
          e.target.value = ''
          if (f) void preview(f)
        }}
      />
      {disabled && <p>Save or discard your edits to manage backups.</p>}
      {error && <p role="alert">{error}</p>}
      {file && (
        <Modal
          title="Restore backup?"
          close={() => {
            if (!busy) setFile(undefined)
          }}
        >
          <p>
            This backup from <strong>{file.hotel}</strong> contains {count(file.count, 'booking')}.
            Restoring it replaces the local settings, rates and {count(state.bookings.length, 'booking')}.
            This cannot be undone.
          </p>
          <div className="rs-actions">
            <button className="btn" disabled={busy} onClick={() => setFile(undefined)}>
              Cancel
            </button>
            <button className="btn rs-danger" disabled={busy} onClick={restoreFile}>
              Replace local data
            </button>
          </div>
        </Modal>
      )}
    </section>
  )
}

export function Settings(props: Props) {
  const form = useSettingsForm(props)
  const { settings } = form
  const [key, setKey] = useState(0)
  const [policyError, setPolicyError] = useState('')
  function reset() {
    form.reset()
    setPolicyError('')
    setKey((prev) => prev + 1)
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const data = new FormData(event.currentTarget)
    const freeUnder = Number(data.get('freeUnder'))
    const adultFrom = Number(data.get('adultFrom'))
    if (freeUnder >= adultFrom) {
      setPolicyError('The adult rate must start after the child rate begins.')
      return
    }
    const inventory = { ...settings.inventory }
    for (const room of rooms) inventory[room] = Number(data.get(room))
    if (
      await form.save({
        ...settings,
        hotel: String(data.get('hotel')).trim(),
        inventory,
        freeUnder,
        adultFrom,
      })
    )
      reset()
  }

  return (
    <div className="rs">
      <div className="rs-top">
        <h1>Settings</h1>
      </div>
      <div className="rs-settings">
        <form
          key={form.revision + '-' + key}
          onSubmit={submit}
          onChange={() => {
            form.change()
            setPolicyError('')
          }}
        >
          <fieldset disabled={form.busy} className="card rs-panel rs-group">
            <h2>Property details</h2>
            <label className="rs-label">
              Hotel name
              <input
                className="rs-input"
                name="hotel"
                required
                maxLength={100}
                pattern=".*\S.*"
                defaultValue={settings.hotel}
              />
            </label>
            <section>
              <h2>Room inventory</h2>
              <p>Set the number of rooms available for bookings in each category.</p>
              {rooms.map((room) => (
                <label key={room} className="rs-inventory">
                  <RoomPhoto room={room} />
                  {room}
                  <input
                    type="number"
                    inputMode="numeric"
                    min={0}
                    max={999}
                    required
                    className="rs-input"
                    name={room}
                    defaultValue={settings.inventory[room]}
                    aria-label={`${room} room count`}
                  />
                </label>
              ))}
            </section>
            <section>
              <h2>Child pricing</h2>
              <p>Children below the first age stay free. From the second age, they count as adults.</p>
              <div className="rs-ages">
                <label className="rs-label">
                  Child rate starts at age
                  <input
                    type="number"
                    inputMode="numeric"
                    min={0}
                    max={17}
                    name="freeUnder"
                    required
                    className="rs-input"
                    defaultValue={settings.freeUnder}
                  />
                </label>
                <label className="rs-label">
                  Adult rate starts at age
                  <input
                    type="number"
                    inputMode="numeric"
                    min={1}
                    max={18}
                    name="adultFrom"
                    required
                    className="rs-input"
                    defaultValue={settings.adultFrom}
                  />
                </label>
              </div>
            </section>
            {(policyError || form.error) && <p role="alert">{policyError || form.error}</p>}
            <div className="rs-actions">
              {form.dirty && (
                <button type="button" className="btn" onClick={reset}>
                  Discard
                </button>
              )}
              <button className="btn primary" type="submit" disabled={!form.dirty}>
                Save settings
              </button>
            </div>
          </fieldset>
        </form>
        <Backups state={props.state} disabled={form.dirty || form.busy} onRestore={props.onRestore} />
      </div>
    </div>
  )
}
