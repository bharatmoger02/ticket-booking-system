import { useEffect, useState } from 'react'
import { api } from '../api'
import { when } from '../format'
import { Link } from 'react-router'

const CERTIFICATES = ['U', 'UA', 'UA 7+', 'UA 13+', 'UA 16+', 'A', 'S']

export default function Admin() {
  const [movies, setMovies] = useState([])
  const [screens, setScreens] = useState([])
  const [error, setError] = useState('')

  useEffect(() => {
    api('/api/admin/movies').then(setMovies).catch(e => setError(e.message))
    api('/api/admin/screens').then(setScreens).catch(e => setError(e.message))
  }, [])

  if (error) return <p className="error">{error}</p>

  return (
    <>
      <p><Link to="/admin/cinemas">Add a city, venue or screen</Link></p>
      <ShowForm movies={movies} screens={screens} />
      <hr />
      <MovieForm onAdded={movie => setMovies(old => [...old, movie])} />
    </>
  )
}

function ShowForm({ movies, screens }) {
  const [screenId, setScreenId] = useState('')
  const [message, setMessage] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const seatTypes = screens.find(s => s.id === Number(screenId))?.seatTypes ?? []

  async function submit(e) {
    e.preventDefault()
    const values = Object.fromEntries(new FormData(e.currentTarget))
    setMessage('')
    setError('')
    setBusy(true)
    try {
      const show = await api('/api/admin/shows', {
        movieId: Number(values.movieId),
        screenId: Number(screenId),
        startTime: `${values.start}:00+05:30`,      // the admin types Indian time
        pricing: Object.fromEntries(seatTypes.map(type => [type, Number(values[type])])),
      })
      setMessage(`Show added for ${when(show.startTime)}, ${show.totalSeats} seats.`)
    } catch (err) {
      setError(err.message)
    }
    setBusy(false)
  }

  return (
    <form onSubmit={submit}>
      <h1>Schedule a show</h1>
      <label>
        Movie
        <select name="movieId" required defaultValue="">
          <option value="" disabled>Select</option>
          {movies.map(m => <option key={m.id} value={m.id}>{m.title} ({m.language})</option>)}
        </select>
      </label>
      <label>
        Screen
        <select required value={screenId} onChange={e => setScreenId(e.target.value)}>
          <option value="" disabled>Select</option>
          {screens.map(s => (
            <option key={s.id} value={s.id} disabled={s.seatTypes.length === 0}>
              {s.venueName}, {s.name}{s.seatTypes.length === 0 && ' (no seats yet)'}
            </option>
          ))}
        </select>
      </label>
      <label>Starts at <input name="start" type="datetime-local" required /></label>
      {seatTypes.map(type => (
        <label key={type}>
          Price, {type.toLowerCase()} (₹)
          <input name={type} type="number" min="0.01" step="0.01" required />
        </label>
      ))}
      {error && <p className="error">{error}</p>}
      {message && <p>{message}</p>}
      <button className="primary" disabled={busy}>Add show</button>
    </form>
  )
}

function MovieForm({ onAdded }) {
  const [message, setMessage] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  async function submit(e) {
    e.preventDefault()
    const form = e.currentTarget
    const values = Object.fromEntries(new FormData(form))
    setMessage('')
    setError('')
    setBusy(true)
    try {
      const movie = await api('/api/admin/movies',
        { ...values, durationMinutes: Number(values.durationMinutes) })
      onAdded(movie)
      setMessage(`${movie.title} added.`)
      form.reset()
    } catch (err) {
      setError(err.message)
    }
    setBusy(false)
  }

  return (
    <form onSubmit={submit}>
      <h1>Add a movie</h1>
      <label>Title <input name="title" required maxLength={255} /></label>
      <label>Language <input name="language" required maxLength={50} /></label>
      <label>Genre <input name="genre" required maxLength={50} /></label>
      <label>Length in minutes <input name="durationMinutes" type="number" min="1" max="600" required /></label>
      <label>
        Certificate
        <select name="certificate" required defaultValue="">
          <option value="" disabled>Select</option>
          {CERTIFICATES.map(c => <option key={c}>{c}</option>)}
        </select>
      </label>
      <label>Release date <input name="releaseDate" type="date" required /></label>
      {error && <p className="error">{error}</p>}
      {message && <p>{message}</p>}
      <button className="primary" disabled={busy}>Add movie</button>
    </form>
  )
}