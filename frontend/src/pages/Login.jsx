import { useState } from 'react'
import { Link, useLocation, useNavigate } from 'react-router'
import { api } from '../api'

export default function Login({ register = false }) {
  const navigate = useNavigate()
  const { state } = useLocation()          // where to go back to afterwards
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  async function submit(e) {
    e.preventDefault()
    const { name, email, password } = Object.fromEntries(new FormData(e.currentTarget))
    setError('')
    setBusy(true)
    try {
      if (register) await api('/api/auth/register', { name, email, password })
      const { accessToken } = await api('/api/auth/login', { email, password })
      localStorage.setItem('token', accessToken)
      navigate(state?.back ?? '/', { replace: true })
    } catch (err) {
      setError(err.message)
      setBusy(false)
    }
  }

  return (
    <form onSubmit={submit}>
      <h1>{register ? 'Create account' : 'Log in'}</h1>
      {register && <label>Name <input name="name" required maxLength={100} autoComplete="name" /></label>}
      <label>Email <input name="email" type="email" required autoComplete="email" /></label>
      <label>
        Password
        <input name="password" type="password" required minLength={register ? 8 : undefined}
          autoComplete={register ? 'new-password' : 'current-password'} />
      </label>
      {error && <p className="error">{error}</p>}
      <button className="primary" disabled={busy}>{register ? 'Create account' : 'Log in'}</button>
      <p>
        {register
          ? <Link to="/login" state={state}>I already have an account</Link>
          : <Link to="/register" state={state}>Create an account</Link>}
      </p>
    </form>
  )
}