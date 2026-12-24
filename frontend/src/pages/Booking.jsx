import { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router'
import { api } from '../api'

const when = iso => new Date(iso).toLocaleString('en-IN',
  { timeZone: 'Asia/Kolkata', dateStyle: 'medium', timeStyle: 'short' })

const STATUS = {
  PENDING: 'Waiting for payment',
  CONFIRMED: 'Confirmed',
  EXPIRED: 'Expired',
  CANCELLED: 'Cancelled',
}

export default function Booking() {
  const { bookingId } = useParams()
  const [data, setData] = useState(null)
  const [error, setError] = useState('')
  const [now, setNow] = useState(() => Date.now())

  useEffect(() => {
    api(`/api/bookings/${bookingId}`).then(setData).catch(e => setError(e.message))
  }, [bookingId])

  useEffect(() => {
    const timer = setInterval(() => setNow(Date.now()), 1000)
    return () => clearInterval(timer)
  }, [])

  async function cancel() {
    if (!window.confirm('Cancel this booking?')) return
    setError('')
    try {
      setData(await api(`/api/bookings/${bookingId}/cancel`, {}))
    } catch (e) {
      setError(e.message)
    }
  }

  if (!data) return error ? <p className="error">{error}</p> : <p>Loading...</p>

  const { booking, seats } = data
  const secondsLeft = Math.max(0, Math.floor((new Date(booking.expiresAt) - now) / 1000))
  const timeLeft = `${Math.floor(secondsLeft / 60)}:${String(secondsLeft % 60).padStart(2, '0')}`
  // The server marks it EXPIRED up to 30 seconds late, so the page also checks the time itself
  const status = booking.status === 'PENDING' && secondsLeft === 0 ? 'EXPIRED' : booking.status

  return (
    <>
      <h1>{booking.movieTitle}</h1>
      <p className="muted">{booking.venueName}, {when(booking.showStartTime)}</p>

      <p><strong>{STATUS[status]}</strong></p>
      {status === 'PENDING' && <p>Your seats are held for {timeLeft}.</p>}
      {status === 'EXPIRED' &&
        <p>Your seats were released. <Link to={`/shows/${booking.showId}`}>Choose seats again</Link></p>}

      <ul className="list">
        {seats.map(s => (
          <li key={s.rowLabel + s.seatNumber} className="line">
            <span>{s.rowLabel}{s.seatNumber} <span className="muted">{s.seatType.toLowerCase()}</span></span>
            <span>₹{s.pricePaid}</span>
          </li>
        ))}
        <li className="line"><strong>Total</strong><strong>₹{booking.totalAmount}</strong></li>
      </ul>

      {error && <p className="error">{error}</p>}
      {(status === 'PENDING' || status === 'CONFIRMED') &&
        <button onClick={cancel}>Cancel booking</button>}
    </>
  )
}