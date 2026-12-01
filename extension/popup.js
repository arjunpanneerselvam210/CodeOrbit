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
  resetPreview()
  status.textContent = await chrome.runtime.sendMessage(action)
  document.querySelector('#stats').textContent =
    await chrome.runtime.sendMessage('stats')
  const options = await chrome.runtime.sendMessage({ archive: 'options' })
  form.hidden = !options?.submissions?.length
  selection = options
  submission.replaceChildren(
    ...(options?.submissions || []).map((id) => new Option(id, id)),
  )
}
for (const button of document.querySelectorAll('body > button'))
  button.onclick = () => show(button.id)
const form = document.querySelector('#archive'),
  submission = document.querySelector('#submission'),
  approach = document.querySelector('#approach')
const destination = document.querySelector('#destination'),
  save = document.querySelector('#save')
let selection, preview
function resetPreview() {
  preview = null
  save.disabled = true
  destination.textContent = ''
}
form.oninput = resetPreview
form.onsubmit = async (e) => {
  e.preventDefault()
  resetPreview()
  const input = {
    link: selection.link,
    binding: selection.binding,
    submission: submission.value,
    approach: approach.value,
    path: null,
  }
  const result = await chrome.runtime.sendMessage({ archive: 'preview', input })
  if (!result?.path) {
    destination.textContent =
      'Preview unavailable. Check the name, language and repository connection.'
    return
  }
  if (
    input.approach !== approach.value ||
    input.submission !== submission.value
  )
    return
  preview = { ...input, path: result.path }
  destination.textContent =
    result.repository +
    ' (' +
    result.visibility +
    ') · ' +
    result.branch +
    ' · ' +
    result.path
  save.disabled = false
}
save.onclick = async () => {
  if (!preview) return
  const input = preview
  resetPreview()
  const result = await chrome.runtime.sendMessage({ archive: 'save', input })
  destination.textContent = result?.job
    ? 'Archive request recorded. Open dashboard for status.'
    : 'Save failed. Review the destination again.'
}
document.querySelector('#skip').onclick = () => {
  resetPreview()
  form.hidden = true
  approach.value = ''
}
show('status')
