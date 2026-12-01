// Only the top-level, current submission detail page can supply an observation.
;(() => {
  const initial = location.href
  const route =
    /^\/(?:contest|gym)\/(\d+)\/submission\/(\d+)\/?$/.exec(
      location.pathname,
    ) || /^\/problemset\/submission\/(\d+)\/(\d+)\/?$/.exec(location.pathname)
  if (!route) return
  function evidence() {
    if (location.href !== initial) return null
    const header = document.querySelector('#header .lang-chooser')
    const account = header?.querySelector('a[href^="/profile/"]')
    if (!header?.querySelector('a[href^="/logout"]') || !account) return null
    const handle = account.getAttribute('href').slice(9)
    if (
      !/^[A-Za-z0-9_.-]{1,100}$/.test(handle) ||
      account.textContent.trim().toLowerCase() !== handle.toLowerCase()
    )
      return null
    const verdicts = document.querySelectorAll('.verdict-accepted')
    if (verdicts.length !== 1) return null
    const row = verdicts[0].closest('tr')
    const rowId =
      row?.getAttribute('data-submission-id') ??
      row?.getAttribute('submissionid')
    if (rowId && rowId !== route[2]) return null
    return { handle, contest: Number(route[1]), submission: Number(route[2]) }
  }
  chrome.runtime.onMessage.addListener((msg, sender, respond) => {
    if (sender.id === chrome.runtime.id && msg === 'confirmObservation')
      respond(evidence())
  })
  async function start() {
    const epoch = await chrome.runtime.sendMessage({ type: 'open' })
    if (typeof epoch !== 'string') return
    let reportedUnknown = false
    let sent = false
    function check() {
      const value = evidence()
      if (
        !value &&
        !reportedUnknown &&
        document.querySelector('.verdict-accepted') &&
        !document.querySelector('#header .lang-chooser a[href^="/logout"]')
      ) {
        reportedUnknown = true
        chrome.runtime
          .sendMessage({ type: 'unknownIdentity', epoch })
          .catch(() => {})
      }
      if (sent || !value) return
      sent = true
      observer.disconnect()
      chrome.runtime
        .sendMessage({ type: 'accepted', epoch, ...value })
        .catch(() => {})
    }
    const observer = new MutationObserver(check)
    observer.observe(document.documentElement, {
      childList: true,
      subtree: true,
      characterData: true,
      attributes: true,
      attributeFilter: ['class'],
    })
    check()
  }
  start().catch(() => {})
})()
