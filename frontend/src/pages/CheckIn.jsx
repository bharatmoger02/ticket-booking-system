import { useState } from 'react'
import { api } from '../api'
import { when } from '../format'

export default function CheckIn() {
  const [code, setCode] = useState('')
  const [result, setResult] = useState(null)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  async function submit(e) {
    e.preventDefault()
    setResult(null)
    setError('')
    setBusy(true)
    try {
      setResult(await api('/api/check-ins', { code }))
    } catch (err) {
      setError(err.message)
    }
    setCode('')          // ready for the next ticket
    setBusy(false)
  }

  return (
    <>
      <form onSubmit={submit}>
        <h1>Check in</h1>
        <label>
          Ticket code
          <input value={code} onChange={e => setCode(e.target.value)} required autoFocus autoComplete="off" />
        </label>
        <button className="primary" disabled={busy}>Check in</button>
      </form>

      {error && <p className="error"><strong>Do not admit.</strong> {error}</p>}
      {result && (
        <>
          <p><strong>Admit: {result.seats.join(', ')}</strong></p>
          <p className="muted">{result.movieTitle}, {result.screenName}, {when(result.startTime)}</p>
        </>
      )}
    </>
  )
}