/** GET by default; POST as JSON when a body is given. */
export async function api(path, body) {
  const isAuth = path.startsWith('/api/auth/')
  const token = isAuth ? null : localStorage.getItem('token')

  const headers = {}
  if (token) headers.Authorization = `Bearer ${token}`
  if (body) headers['Content-Type'] = 'application/json'

  const res = await fetch(path, body
    ? { method: 'POST', headers, body: JSON.stringify(body) }
    : { headers })
  const data = await res.json().catch(() => null)
  if (res.ok) return data

  if (res.status === 401 && !isAuth) {
    if (token) {                          // expired: forget it and try without
      localStorage.removeItem('token')
      return api(path, body)
    }
    window.location.href = '/login'       // this request really needs a login
  }

  const fields = Object.entries(data?.errors ?? {}).map(([name, text]) => `${name} ${text}`)
  throw new Error(fields.join(', ') || data?.detail || 'Could not reach the server')
}

/** CUSTOMER, STAFF or ADMIN. Only decides which links to show: the backend does the real check. */
export function currentRole() {
  try {
    const payload = localStorage.getItem('token').split('.')[1]
    return JSON.parse(atob(payload.replace(/-/g, '+').replace(/_/g, '/'))).role
  } catch {
    return null
  }
}