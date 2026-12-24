import { useEffect, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import { api } from '../api'
import { statusOf } from '../format'

const MAX_SEATS = 10   // same limit as the backend
const when = iso => new Date(iso).toLocaleString('en-IN',
  { timeZone: 'Asia/Kolkata', dateStyle: 'medium', timeStyle: 'short' })

export default function Show() {
  const { showId } = useParams()
  const [show, setShow] = useState(null)
  const [seats, setSeats] = useState([])
  const [selected, setSelected] = useState([])   // showSeatIds
  const [error, setError] = useState('')
  const navigate = useNavigate()
  const [holdError, setHoldError] = useState('')
  const [busy, setBusy] = useState(false)
  const loggedIn = localStorage.getItem('token') !== null
  const [myHolds, setMyHolds] = useState([])

  useEffect(() => {
    if (!loggedIn) return
    api('/api/bookings')
      .then(list => setMyHolds(list.filter(b =>
        b.showId === Number(showId) && statusOf(b, Date.now()) === 'PENDING')))
      .catch(() => {})   // only a hint: the seat map works without it
  }, [showId, loggedIn])

  useEffect(() => {
    api(`/api/shows/${showId}`).then(setShow).catch(e => setError(e.message))
    api(`/api/shows/${showId}/seats`).then(setSeats).catch(e => setError(e.message))
  }, [showId])

  function toggle(id) {
    if (selected.includes(id)) setSelected(selected.filter(s => s !== id))
    else if (selected.length < MAX_SEATS) setSelected([...selected, id])
  }

  async function hold() {
    setHoldError('')
    setBusy(true)
    try {
      const { bookingId } = await api(`/api/shows/${showId}/holds`, { showSeatIds: selected })
      navigate(`/bookings/${bookingId}`)
    } catch (e) {
      // Someone may have been faster: show the seats as they are now
      setHoldError(e.message)
      setSelected([])
      setBusy(false)
      api(`/api/shows/${showId}/seats`).then(setSeats).catch(() => {})
    }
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
       {myHolds.map(b => (
        <p key={b.bookingId}>
          You are holding seats for this show. <Link to={`/bookings/${b.bookingId}`}>Pay or cancel</Link>
        </p>
      ))}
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

      {holdError && <p className="error">{holdError}</p>}
      {loggedIn
        ? <button className="primary" disabled={busy || chosen.length === 0} onClick={hold}>Hold seats</button>
        : <p><Link to="/login" state={{ back: `/shows/${showId}` }}>Log in</Link> to book seats.</p>}
    </>
  )
}