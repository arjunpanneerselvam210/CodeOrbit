let refreshInFlight

export async function request(path, method = 'GET', body, retry = true) {
  const response = await fetch('/api/' + path, {
    method,
    headers: { 'Content-Type': 'application/json', 'X-CodeOrbit-Request': '1' },
    body: body && JSON.stringify(body),
  })
  if (response.status === 403 && retry && path.startsWith('account')) {
    refreshInFlight ??= request('auth/refresh', 'POST').finally(() => {
      refreshInFlight = null
    })
    await refreshInFlight
    return request(path, method, body, false)
  }
  if (!response.ok) {
    const messages = {
      400: 'Check the entered values.',
      401: 'Please sign in again.',
      403: 'Access denied.',
      404: 'Connection no longer available.',
      409: path.startsWith('account/github') ? 'Repository selection changed. Refresh and review it again.' : 'Username already in use.',
      422: 'GitHub could not authorize this destination. Review the app installation and your write access.',
      429: 'Too many attempts. Try again later.',
    }
    throw Object.assign(
      new Error(messages[response.status] || 'Request failed. Try again.'),
      { status: response.status },
    )
  }
  const text = await response.text()
  return text ? JSON.parse(text) : null
}
