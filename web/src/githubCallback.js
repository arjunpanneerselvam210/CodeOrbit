import { request } from './request.js'
export async function finishGitHub() {
  const query = new URLSearchParams(location.search)
  history.replaceState(null, '', '/github/callback')
  const root = document.getElementById('root')
  root.textContent = 'Finishing GitHub authorization…'
  try {
    if (!query.get('code') || !query.get('state')) throw new Error()
    await request('account/github/callback', 'POST', {
      code: query.get('code'),
      state: query.get('state'),
    })
    location.replace('/')
  } catch {
    root.textContent = 'GitHub authorization expired or was declined. '
    const link = document.createElement('a')
    link.href = '/'
    link.textContent = 'Return to account settings'
    root.append(link)
  }
}
