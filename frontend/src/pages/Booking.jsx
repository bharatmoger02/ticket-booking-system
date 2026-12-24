import { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router'
import { api } from '../api'
import { STATUS, when } from '../format'
import { QRCodeSVG } from 'qrcode.react'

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

  const [ticket, setTicket] = useState(null)
  const [paying, setPaying] = useState(false)
  const confirmed = data?.booking.status === 'CONFIRMED'

  useEffect(() => {
    if (!confirmed) return
    api(`/api/bookings/${bookingId}/ticket`).then(setTicket).catch(e => setError(e.message))
  }, [bookingId, confirmed])

  async function pay() {
    setError('')
    setPaying(true)
    try {
      const order = await api(`/api/bookings/${bookingId}/payments`, {})
      // Development only: a real payment company's checkout would open here
      await api('/api/dev/pay', { orderId: order.gatewayOrderId, amount: order.amount })
      setData(await api(`/api/bookings/${bookingId}`))
    } catch (e) {
      setError(e.message)
    }
    setPaying(false)
  }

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

      {confirmed && ticket && (
        <div className="ticket">
          <QRCodeSVG value={ticket.code} size={160} />
          <p className="muted">
            {ticket.status === 'USED'
              ? `Checked in at ${when(ticket.checkedInAt)}`
              : 'Show this code at the entrance.'}
          </p>
        </div>
      )}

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
      <div className="actions">
        {status === 'PENDING' &&
          <button className="primary" disabled={paying} onClick={pay}>Pay ₹{booking.totalAmount}</button>}
        {(status === 'PENDING' || (confirmed && ticket?.status !== 'USED')) &&
          <button disabled={paying} onClick={cancel}>Cancel booking</button>}
      </div>
    </>
  )
}