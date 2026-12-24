import { useEffect, useState } from 'react'
import { Link, useParams, useSearchParams } from 'react-router'
import { api } from '../api'

const ZONE = 'Asia/Kolkata'
const today = () => new Date().toLocaleDateString('en-CA', { timeZone: ZONE })   // 2026-12-24
const time = iso => new Date(iso).toLocaleTimeString('en-IN',
  { timeZone: ZONE, hour: 'numeric', minute: '2-digit' })

export default function Movie() {
  const { movieId } = useParams()
  const [search] = useSearchParams()
  const cityId = search.get('city')
  const [date, setDate] = useState(today())
  const [movie, setMovie] = useState(null)
  const [venues, setVenues] = useState(null)
  const [error, setError] = useState('')

  useEffect(() => {
    api(`/api/movies/${movieId}`).then(setMovie).catch(e => setError(e.message))
  }, [movieId])

  useEffect(() => {
    let ignore = false
    api(`/api/movies/${movieId}/shows?cityId=${cityId}&date=${date}`)
      .then(list => { if (!ignore) setVenues(list) })
      .catch(e => { if (!ignore) setError(e.message) })
    return () => { ignore = true }
  }, [movieId, cityId, date])

  function chooseDate(e) {
    setError('')
    setVenues(null)
    setDate(e.target.value || today())
  }

  return (
    <>
      <h1>{movie?.title}</h1>
      <label>
        Date <input type="date" value={date} min={today()} onChange={chooseDate} />
      </label>

      {error && <p className="error">{error}</p>}
      {venues?.length === 0 && <p>No shows on this date.</p>}

      <ul className="list">
        {venues?.map(v => (
          <li key={v.venueId}>
            <strong>{v.venueName}</strong>
            <div className="muted">{v.venueAddress}</div>
            <div className="times">
              {v.shows.map(s => (
                <Link key={s.showId} to={`/shows/${s.showId}`}>{time(s.startTime)}</Link>
              ))}
            </div>
          </li>
        ))}
      </ul>
    </>
  )
}