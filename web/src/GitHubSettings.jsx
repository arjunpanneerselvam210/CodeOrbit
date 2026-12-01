import { useEffect, useState } from 'react'
import { request } from './request.js'

export default function GitHubSettings({ onBinding }) {
  const [state, setState] = useState(null),
    [choices, setChoices] = useState([]),
    [selected, setSelected] = useState(''),
    [branch, setBranch] = useState('')
  const [message, setMessage] = useState(''),
    [busy, setBusy] = useState(false)
  const repo = choices.find((r) => r.installation + '/' + r.id === selected)
  async function load() {
    const value = await request('account/github')
    setState(value)
    onBinding(
      value.connection?.repository && value.sourcePlatforms.length
        ? value.connection
        : null,
    )
  }
  useEffect(() => {
    let mounted = true
    request('account/github')
      .then((value) => {
        if (mounted) {
          setState(value)
          onBinding(
            value.connection?.repository && value.sourcePlatforms.length
              ? value.connection
              : null,
          )
        }
      })
      .catch(() => {
        if (mounted) setMessage('GitHub settings could not be loaded.')
      })
    return () => {
      mounted = false
      onBinding(null)
    }
  }, [onBinding])
  async function run(action) {
    setBusy(true)
    setMessage('')
    try {
      await action()
    } catch (e) {
      setMessage(e.message)
    } finally {
      setBusy(false)
    }
  }
  return (
    <section aria-label="GitHub archives">
      <h3>GitHub archives</h3>
      {state && !state.configured && (
        <p>GitHub App setup is required on this server.</p>
      )}
      {state?.configured && (
        <fieldset disabled={busy}>
          <button
            type="button"
            onClick={() =>
              run(async () => {
                const { url } = await request('account/github/start', 'POST')
                window.location.assign(url)
              })
            }
          >
            {state.connection ? 'Reconnect GitHub' : 'Connect GitHub'}
          </button>
          {state.connection && (
            <>
              <p>Connected as {state.connection.login}</p>
              <p>
                <a
                  href="https://github.com/new"
                  target="_blank"
                  rel="noreferrer"
                >
                  Create a repository on GitHub
                </a>{' '}
                ·{' '}
                <a href={state.installUrl} target="_blank" rel="noreferrer">
                  Manage app installation
                </a>
              </p>
              {state.connection.repository && (
                <p>
                  Archive destination · {state.connection.repository} ·{' '}
                  {state.connection.visibility} · {state.connection.branch}
                </p>
              )}
              <button
                type="button"
                onClick={() =>
                  run(async () => {
                    setChoices(await request('account/github/repositories'))
                    setSelected('')
                    setMessage(
                      'Choose an installed repository with write access.',
                    )
                  })
                }
              >
                List installed repositories
              </button>
              {choices.length > 0 && (
                <form
                  onSubmit={(e) => {
                    e.preventDefault()
                    run(async () => {
                      await request('account/github/bind', 'POST', {
                        version: state.connection.version,
                        installation: repo.installation,
                        repository: repo.id,
                        name: repo.name,
                        visibility: repo.visibility,
                        branch,
                        consent: true,
                      })
                      setChoices([])
                      await load()
                    })
                  }}
                >
                  <label>
                    Repository
                    <select
                      required
                      value={selected}
                      onChange={(e) => {
                        setSelected(e.target.value)
                        setBranch(
                          choices.find(
                            (r) =>
                              r.installation + '/' + r.id === e.target.value,
                          )?.branch || '',
                        )
                      }}
                    >
                      <option value="">Choose repository</option>
                      {choices.map((r) => (
                        <option
                          key={r.installation + '/' + r.id}
                          value={r.installation + '/' + r.id}
                        >
                          {r.name} ({r.visibility})
                        </option>
                      ))}
                    </select>
                  </label>
                  <label>
                    Existing branch
                    <input
                      required
                      value={branch}
                      onChange={(e) => setBranch(e.target.value)}
                    />
                  </label>
                  {repo && (
                    <label key={selected + branch}>
                      <input type="checkbox" required />
                      Allow solution uploads to {repo.name} ({repo.visibility})
                      on {branch}
                    </label>
                  )}
                  <button disabled={!repo}>Enable uploads</button>
                </form>
              )}
              {!state.sourcePlatforms.length && (
                <p>
                  Verified accepted source is unavailable for the current coding
                  adapters.
                </p>
              )}
              <button
                type="button"
                onClick={() =>
                  run(async () => {
                    await request('account/github', 'DELETE')
                    setChoices([])
                    await load()
                  })
                }
              >
                Disconnect GitHub
              </button>
            </>
          )}
        </fieldset>
      )}
      {state?.jobs.length > 0 && (
        <>
          <h4>Recent archive requests</h4>
          <ul>
            {state.jobs.map((j) => (
              <li key={j.id}>
                {j.path} · {j.branch} · {j.state} {j.commit || j.detail}
              </li>
            ))}
          </ul>
        </>
      )}
      {state?.connection && !state.configured && (
        <button
          disabled={busy}
          onClick={() =>
            run(async () => {
              await request('account/github', 'DELETE')
              await load()
            })
          }
        >
          Disconnect GitHub
        </button>
      )}
      {(state?.connection || state?.jobs.length > 0 || message) && (
        <button type="button" onClick={() => run(load)}>
          Refresh archive status
        </button>
      )}
      <p aria-live="polite">{message}</p>
    </section>
  )
}
