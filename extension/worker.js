const dashboard = 'http://127.0.0.1:8080/'
const origin = 'https://codeforces.com/*'
const scriptId = 'codeforces-submission'
async function call(route, body, token) {
  const res = await fetch(dashboard + 'api/extension/' + route, {
    method: body ? 'POST' : 'GET',
    credentials: 'omit',
    redirect: 'error',
    signal: AbortSignal.timeout(18000),
    headers: {
      'Content-Type': 'application/json',
      'X-CodeOrbit-Request': '1',
      ...(token && { Authorization: 'Bearer ' + token }),
    },
    body: body && JSON.stringify(body),
  })
  if (!res.ok) {
    if (res.status === 403)
      throw new Error(
        'Account or connection changed. Review pairing in Account settings.',
      )
    if (res.status === 503 || res.status === 429)
      throw new Error('Provider busy. Reload the submission later to retry.')
    throw new Error('Authorization unavailable. Check approval or pair again.')
  }
  return res.json()
}
async function popup(action) {
  if (action === 'dashboard') {
    await chrome.tabs.create({ url: dashboard })
    return
  }
  if (action === 'enable') {
    if (!(await chrome.permissions.contains({ origins: [origin] })))
      return 'Codeforces permission is required.'
    if (
      !(await chrome.scripting.getRegisteredContentScripts({ ids: [scriptId] }))
        .length
    )
      await chrome.scripting.registerContentScripts([
        {
          id: scriptId,
          matches: [
            'https://codeforces.com/contest/*/submission/*',
            'https://codeforces.com/gym/*/submission/*',
            'https://codeforces.com/problemset/submission/*',
          ],
          js: ['codeforces.js'],
          runAt: 'document_idle',
        },
      ])
    return 'Enabled. Open or reload your Codeforces submission detail page.'
  }
  if (action === 'disable') {
    await chrome.permissions.remove({ origins: [origin] })
    return 'Codeforces observation disabled.'
  }
  if (action === 'pair') {
    await chrome.storage.session.clear()
    const { secret, code } = await call('pair', {})
    await chrome.storage.session.set({
      secret,
      code,
      expires: Date.now() + 180000,
    })
    return 'Enter this code in Account settings: ' + code
  }
  const { secret, code, token, epoch, last, expires } =
    await chrome.storage.session.get([
      'secret',
      'code',
      'token',
      'epoch',
      'last',
      'expires',
    ])
  if (expires && expires <= Date.now()) {
    await chrome.storage.session.clear()
    return 'Pairing expired. Start pairing again.'
  }
  if (action === 'finish' && secret) {
    const result = await call('exchange', { secret })
    await chrome.storage.session.set({
      token: result.token,
      expires: Date.now() + 600000,
      epoch: crypto.randomUUID(),
      secret: null,
      code: null,
    })
    return 'Connected'
  }
  if (action === 'status' && token)
    return 'Connected as ' + (await call('status', null, token)).username
  if (action === 'stats' && token) {
    const view = await call('overview', null, token)
    if (!view.link)
      return 'Status only. Pair again and approve a linked Codeforces handle to record submissions.'
    const feedback =
      last?.epoch === epoch
        ? last.message
        : 'No submission recorded by this pairing yet.'
    return (
      view.solves +
      ' distinct solves · ' +
      view.submissions +
      ' accepted submissions. ' +
      'Paired for @' +
      view.handle +
      '. ' +
      feedback
    )
  }
  return action === 'stats'
    ? ''
    : code
      ? 'Pairing code: ' + code
      : 'Ready to pair'
}
chrome.permissions.onRemoved.addListener(async (permissions) => {
  if (
    permissions.origins?.includes(origin) &&
    (await chrome.scripting.getRegisteredContentScripts({ ids: [scriptId] }))
      .length
  )
    await chrome.scripting.unregisterContentScripts({ ids: [scriptId] })
})
function submissionRoute(url) {
  if (!url) return null
  const u = new URL(url)
  if (u.origin !== 'https://codeforces.com') return null
  return (
    /^\/(?:contest|gym)\/(\d+)\/submission\/(\d+)\/?$/.exec(u.pathname) ||
    /^\/problemset\/submission\/(\d+)\/(\d+)\/?$/.exec(u.pathname)
  )
}
async function observation(msg, sender) {
  const route = submissionRoute(sender.url)
  if (
    !route ||
    sender.frameId !== 0 ||
    !sender.documentId ||
    !Number.isInteger(sender.tab?.id) ||
    !(await chrome.permissions.contains({ origins: [origin] }))
  )
    return null
  const { token, epoch, expires } = await chrome.storage.session.get([
    'token',
    'epoch',
    'expires',
  ])
  if (!token || !epoch || expires <= Date.now()) return null
  if (msg.type === 'open' && Object.keys(msg).length === 1) return epoch
  if (
    msg.type === 'unknownIdentity' &&
    msg.epoch === epoch &&
    Object.keys(msg).length === 2
  ) {
    await chrome.storage.session.set({
      last: {
        epoch,
        message:
          'Unable to identify the signed-in Codeforces account. Sign in and reload the submission.',
      },
    })
    return null
  }
  if (
    msg.type !== 'accepted' ||
    msg.epoch !== epoch ||
    Object.keys(msg).length !== 5 ||
    typeof msg.handle !== 'string' ||
    !/^[A-Za-z0-9_.-]{1,100}$/.test(msg.handle) ||
    !Number.isSafeInteger(msg.contest) ||
    !Number.isSafeInteger(msg.submission) ||
    String(msg.contest) !== route[1] ||
    String(msg.submission) !== route[2]
  )
    return null
  let message
  try {
    const view = await call('overview', null, token)
    if (!view.link || view.handle.toLowerCase() !== msg.handle.toLowerCase())
      throw new Error(
        'Active Codeforces account does not match the approved handle.',
      )
    const tab = await chrome.tabs.get(sender.tab.id)
    if (tab.url !== sender.url) return null
    const current = await chrome.tabs.sendMessage(
      tab.id,
      'confirmObservation',
      { documentId: sender.documentId },
    )
    if (
      current?.submission !== msg.submission ||
      current.contest !== msg.contest ||
      current.handle !== msg.handle
    )
      return null
    if (
      !(await chrome.permissions.contains({ origins: [origin] })) ||
      (await chrome.storage.session.get('epoch')).epoch !== epoch
    )
      return null
    const result = await call(
      'observations',
      {
        link: view.link,
        handle: msg.handle,
        contest: msg.contest,
        submission: msg.submission,
      },
      token,
    )
    message =
      result.status === 'recorded'
        ? 'Accepted submission recorded.'
        : 'Acceptance could not be verified. Reload the submission later.'
  } catch (error) {
    message = error.message
  }
  await chrome.storage.session.set({ last: { epoch, message } })
  return null
}
chrome.runtime.onMessage.addListener((msg, sender, reply) => {
  if (sender.id !== chrome.runtime.id) return
  const trusted = sender.url === chrome.runtime.getURL('popup.html')
  if (trusted && msg && typeof msg === 'object') {
    if (!['options', 'preview', 'save'].includes(msg.archive)) return
    if (
      msg.archive !== 'options' &&
      (!msg.input ||
        typeof msg.input.approach !== 'string' ||
        msg.input.approach.length > 80 ||
        JSON.stringify(msg.input).length > 1500)
    )
      return
    chrome.storage.session
      .get('token')
      .then(({ token }) =>
        token
          ? call(
              'archive/' + msg.archive,
              msg.archive === 'options' ? null : msg.input,
              token,
            )
          : null,
      )
      .then(reply)
      .catch(() => reply(null))
    return true
  }
  if (
    trusted &&
    ![
      'dashboard',
      'enable',
      'disable',
      'pair',
      'finish',
      'status',
      'stats',
    ].includes(msg)
  )
    return
  if (!trusted && (!msg || typeof msg !== 'object')) return
  ;(trusted ? popup(msg) : observation(msg, sender))
    .then(reply)
    .catch((e) => reply(trusted ? e.message : null))
  return true
})
