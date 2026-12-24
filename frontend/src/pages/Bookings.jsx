import { useEffect, useState } from 'react'
import { Link } from 'react-router'
import { api } from '../api'
import { STATUS, statusOf, when } from '../format'

const PAGE_SIZE = 20   // same as the backend

export default function Bookings() {
  const [bookings, setBookings] = useState(null)
  const [page, setPage] = useState(0)
  const [hasMore, setHasMore] = useState(false)
  const [error, setError] = useState('')
  const [now] = useState(() => Date.now())

  useEffect(() => {
    let ignore = false
    api(`/api/bookings?page=${page}`)
      .then(list => {
        if (ignore) return
        setBookings(old => page === 0 ? list : [...old, ...list])
        setHasMore(list.length === PAGE_SIZE)
      })
      .catch(e => { if (!ignore) setError(e.message) })
    return () => { ignore = true }
  }, [page])

  return (
    <>
      <h1>My bookings</h1>
      {error && <p className="error">{error}</p>}
      {bookings?.length === 0 && <p>You have no bookings yet.</p>}

      <ul className="list">
        {bookings?.map(b => (
          <li key={b.bookingId} className="line">
            <div>
              <Link to={`/bookings/${b.bookingId}`}>{b.movieTitle}</Link>
              <div className="muted">{b.venueName}, {when(b.showStartTime)}</div>
            </div>
            <span>{STATUS[statusOf(b, now)]}</span>
          </li>
        ))}
      </ul>

      {hasMore && <button onClick={() => setPage(page + 1)}>Show older</button>}
    </>
  )
}