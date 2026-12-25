import { useEffect, useState } from 'react'
import { api } from '../api'

const SEAT_TYPES = ['SILVER', 'GOLD', 'RECLINER']
const NEW_GROUP = { rows: 5, seats: 10, type: 'SILVER' }

/** 0 = A, 25 = Z, 26 = AA, 27 = AB... */
const rowLabel = i => (i < 26 ? '' : 'A') + String.fromCharCode(65 + (i % 26))

export default function Cinemas() {
  const [cities, setCities] = useState([])
  const [venues, setVenues] = useState([])
  const [screens, setScreens] = useState([])
  const [error, setError] = useState('')
  const [version, setVersion] = useState(0)          // +1 = load the lists again
  const reload = () => setVersion(v => v + 1)

  useEffect(() => {
    const failed = e => setError(e.message)
    api('/api/cities').then(setCities).catch(failed)
    api('/api/admin/venues').then(setVenues).catch(failed)
    api('/api/admin/screens').then(setScreens).catch(failed)
  }, [version])

  async function addCity(values) {
    await api('/api/admin/cities', values)
    reload()
  }

  async function addVenue(values) {
    await api('/api/admin/venues', { ...values, cityId: Number(values.cityId) })
    reload()
  }

  async function addScreen(values) {
    await api('/api/admin/screens', { ...values, venueId: Number(values.venueId) })
    reload()
  }

  if (error) return <p className="error">{error}</p>

  return (
    <>
      <Form title="1. City" button="Add city" onSave={addCity}>
        <label>Name <input name="name" required maxLength={100} /></label>
        <label>State <input name="state" required maxLength={100} /></label>
      </Form>
      <hr />
      <Form title="2. Venue" button="Add venue" onSave={addVenue}>
        <Select label="City" name="cityId" items={cities.map(c => [c.id, c.name])} />
        <label>Name <input name="name" required maxLength={150} /></label>
        <label>Address <input name="address" required maxLength={500} /></label>
      </Form>
      <hr />
      <Form title="3. Screen" button="Add screen" onSave={addScreen}>
        <Select label="Venue" name="venueId" items={venues.map(v => [v.id, v.name])} />
        <label>Name <input name="name" required maxLength={50} /></label>
      </Form>
      <hr />
      <SeatsForm screens={screens.filter(s => s.seatTypes.length === 0)} onSaved={reload} />
    </>
  )
}

function SeatsForm({ screens, onSaved }) {
  const [groups, setGroups] = useState([NEW_GROUP])
  const change = (index, field, value) =>
    setGroups(groups.map((g, i) => i === index ? { ...g, [field]: value } : g))

  async function save({ screenId }) {
    const rows = groups
      .flatMap(g => Array.from({ length: Number(g.rows) },
        () => ({ seatCount: Number(g.seats), seatType: g.type })))
      .map((row, i) => ({ ...row, rowLabel: rowLabel(i) }))
    await api(`/api/admin/screens/${screenId}/seats`, { rows })
    setGroups([NEW_GROUP])
    onSaved()
  }

  return (
    <Form title="4. Seats" button="Save seats" onSave={save}>
      <p className="muted">Start with the rows nearest the screen. Seats cannot be changed after saving.</p>
      <Select label="Screen without seats" name="screenId"
        items={screens.map(s => [s.id, `${s.venueName}, ${s.name}`])} />

      {groups.map((g, i) => (
        <div className="group" key={i}>
          <label>Rows <input type="number" min="1" max="50" required value={g.rows}
            onChange={e => change(i, 'rows', e.target.value)} /></label>
          <label>Seats per row <input type="number" min="1" max="100" required value={g.seats}
            onChange={e => change(i, 'seats', e.target.value)} /></label>
          <label>Type
            <select value={g.type} onChange={e => change(i, 'type', e.target.value)}>
              {SEAT_TYPES.map(t => <option key={t} value={t}>{t.toLowerCase()}</option>)}
            </select>
          </label>
        </div>
      ))}
      <p>
        <button type="button" onClick={() => setGroups([...groups, NEW_GROUP])}>Add more rows</button>{' '}
        {groups.length > 1 &&
          <button type="button" onClick={() => setGroups(groups.slice(0, -1))}>Remove last</button>}
      </p>
    </Form>
  )
}

function Select({ label, name, items }) {
  return (
    <label>
      {label}
      <select name={name} required defaultValue="">
        <option value="" disabled>Select</option>
        {items.map(([id, text]) => <option key={id} value={id}>{text}</option>)}
      </select>
    </label>
  )
}

/** Shared by all four forms: sends, then shows "Saved" or the error. */
function Form({ title, button, onSave, children }) {
  const [message, setMessage] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  async function submit(e) {
    e.preventDefault()
    const form = e.currentTarget
    setMessage('')
    setError('')
    setBusy(true)
    try {
      await onSave(Object.fromEntries(new FormData(form)))
      form.reset()
      setMessage('Saved.')
    } catch (err) {
      setError(err.message)
    }
    setBusy(false)
  }

  return (
    <form onSubmit={submit}>
      <h1>{title}</h1>
      {children}
      {error && <p className="error">{error}</p>}
      {message && <p>{message}</p>}
      <button className="primary" disabled={busy}>{button}</button>
    </form>
  )
}