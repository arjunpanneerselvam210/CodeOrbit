async function show(action) {
  const status = document.querySelector('#status')
  if (
    action === 'enable' &&
    !(await chrome.permissions.request({
      origins: ['https://codeforces.com/*'],
    }))
  ) {
    status.textContent = 'Permission declined. Observation is off.'
    return
  }
  status.textContent = await chrome.runtime.sendMessage(action)
  document.querySelector('#stats').textContent =
    await chrome.runtime.sendMessage('stats')
}
for (const button of document.querySelectorAll('button'))
  button.onclick = () => show(button.id)
show('status')
