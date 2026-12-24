export async function api(path) {
  const res = await fetch(path)
  const body = await res.json().catch(() => null)
  if (!res.ok) throw new Error(body?.detail ?? 'Could not reach the server')
  return body
}