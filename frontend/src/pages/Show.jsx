import { useEffect, useState } from 'react'
import { useParams } from 'react-router'
import { api } from '../api'

const MAX_SEATS = 10   // same limit as the backend
const when = iso => new Date(iso).toLocaleString('en-IN',
  { timeZone: 'Asia/Kolkata', dateStyle: 'medium', timeStyle: 'short' })

export default function Show() {
  const { showId } = useParams()
  const [show, setShow] = useState(null)
  const [seats, setSeats] = useState([])
  const [selected, setSelected] = useState([])   // showSeatIds
  const [error, setError] = useState('')

  useEffect(() => {
    api(`/api/shows/${showId}`).then(setShow).catch(e => setError(e.message))
    api(`/api/shows/${showId}/seats`).then(setSeats).catch(e => setError(e.message))
  }, [showId])

  function toggle(id) {
    if (selected.includes(id)) setSelected(selected.filter(s => s !== id))
    else if (selected.length < MAX_SEATS) setSelected([...selected, id])
  }

  if (error) return <p className="error">{error}</p>
  if (!show) return <p>Loading...</p>

  const rows = Object.entries(Object.groupBy(seats, s => s.rowLabel))
  const chosen = seats.filter(s => selected.includes(s.showSeatId))
  const total = chosen.reduce((sum, s) => sum + s.price, 0)

  return (
    <>
      <h1>{show.movieTitle}</h1>
      <p className="muted">{show.venueName}, {show.screenName}, {when(show.startTime)}</p>

      <div className="seatmap">
        <div className="screen">Screen</div>
        {rows.map(([label, rowSeats]) => (
          <div className="row" key={label}>
            <span className="row-label">{label}</span>
            {rowSeats.map(s => (
              <button
                key={s.showSeatId}
                className="seat"
                title={`${label}${s.seatNumber}, ${s.seatType.toLowerCase()}, ₹${s.price}`}
                aria-pressed={selected.includes(s.showSeatId)}
                disabled={s.status !== 'AVAILABLE'}
                onClick={() => toggle(s.showSeatId)}
              >
                {s.seatNumber}
              </button>
            ))}
            <span className="muted">{rowSeats[0].seatType.toLowerCase()} ₹{rowSeats[0].price}</span>
          </div>
        ))}
      </div>

      <p>
        {chosen.length === 0
          ? 'Select up to 10 seats.'
          : `${chosen.map(s => s.rowLabel + s.seatNumber).join(', ')}. Total ₹${total}`}
      </p>
    </>
  )
}