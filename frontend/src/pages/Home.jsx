import { useEffect, useState } from 'react'
import { api } from '../api'
import { Link } from 'react-router'

export default function Home() {
  const [cities, setCities] = useState([])
  const [cityId, setCityId] = useState(localStorage.getItem('cityId') ?? '')
  const [movies, setMovies] = useState(null)
  const [error, setError] = useState('')

  useEffect(() => {
    api('/api/cities').then(setCities).catch(e => setError(e.message))
  }, [])

  useEffect(() => {
    if (!cityId) return
    let ignore = false   // drops a slow reply for a city the user already left
    api(`/api/cities/${cityId}/movies`)
      .then(list => { if (!ignore) setMovies(list) })
      .catch(e => { if (!ignore) setError(e.message) })
    return () => { ignore = true }
  }, [cityId])

  function chooseCity(e) {
    setError('')
    setMovies(null)
    setCityId(e.target.value)
    localStorage.setItem('cityId', e.target.value)
  }

  return (
    <>
      <label>
        City{' '}
        <select value={cityId} onChange={chooseCity}>
          <option value="" disabled>Select</option>
          {cities.map(c => <option key={c.id} value={c.id}>{c.name}</option>)}
        </select>
      </label>

      {error && <p className="error">{error}</p>}
      {movies?.length === 0 && <p>No upcoming shows in this city.</p>}

      <ul className="list">
        {movies?.map(m => (
          <li key={m.id}>
            <Link to={`/movies/${m.id}?city=${cityId}`}>{m.title}</Link>
            <div className="muted">
              {m.language}, {m.genre}, {m.certificate}, {m.durationMinutes} min
            </div>
          </li>
        ))}
      </ul>
    </>
  )
}