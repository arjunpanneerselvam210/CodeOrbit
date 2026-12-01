import { useEffect, useState } from 'react'

import { request } from './request.js'
import GitHubSettings from './GitHubSettings.jsx'
import Dashboard from './Dashboard.jsx'

export default function Account({ platforms, onSignedIn }) {
  const [archiveBinding,setArchiveBinding]=useState(null)
  const [profile, setProfile] = useState(null)
  const [links, setLinks] = useState([])
  const [register, setRegister] = useState(false)
  const [message, setMessage] = useState('')
  const [busy, setBusy] = useState(false)
  async function load() {
    const user = await request('account')
    setProfile(user)
    setLinks(await request('account/links'))
  }
  useEffect(() => {
    load().catch((e) => {
      if (e.status !== 401) setMessage(e.message)
    })
  }, [])
  const signedIn = profile !== null
  useEffect(() => {
    onSignedIn(signedIn)
  }, [signedIn, onSignedIn])
  useEffect(() => {
    if (!signedIn) return
    let active = true
    async function checkSession() {
      try {
        const current = await request('account')
        if (active && current.username !== profile.username) {
          const currentLinks = await request('account/links')
          if (active) {
            setProfile(current)
            setLinks(currentLinks)
          }
        }
      } catch (error) {
        if (active && error.status === 401) {
          setProfile(null)
          setLinks([])
          setMessage('Session expired. Sign in again.')
        }
      }
    }
    const timer = window.setInterval(checkSession, 60000)
    window.addEventListener('focus', checkSession)
    return () => {
      active = false
      window.clearInterval(timer)
      window.removeEventListener('focus', checkSession)
    }
  }, [signedIn, profile?.username])
  function submit(action) {
    return async (event) => {
      event.preventDefault()
      const data = Object.fromEntries(new FormData(event.currentTarget))
      setBusy(true)
      setMessage('')
      try {
        await action(data)
      } catch (e) {
        if (e.status === 401) setProfile(null)
        setMessage(e.message)
      } finally {
        setBusy(false)
      }
    }
  }
  const fields = [
    ['username', 'Username', 'text'],
    ['displayName', 'Display name', 'text'],
    ['email', 'Email', 'email'],
    ['zone', 'IANA time zone', 'text'],
    ['age', 'Age (optional)', 'number'],
    ['contact', 'Private contact (optional)', 'text'],
  ]
  function inputs(items) {
    return items.map(([name, label, type]) => (
      <label key={name}>
        {label}
        <input
          name={name}
          type={type}
          required={!['contact', 'age'].includes(name)}
          defaultValue={
            profile?.[name] ??
            (name === 'zone'
              ? Intl.DateTimeFormat().resolvedOptions().timeZone
              : '')
          }
          minLength={name === 'password' && register ? 12 : undefined}
        />
      </label>
    ))
  }
  return (
    <>
      {profile && (
        <Dashboard key={profile.username} links={links} zone={profile.zone} />
      )}
      <section className="account mb-10">
        <h2>
          {profile
            ? 'Account settings'
            : register
              ? 'Create account'
              : 'Sign in'}
        </h2>
        <fieldset disabled={busy}>
          <form
            key={profile?.username ?? String(register)}
            onSubmit={submit(async (data) => {
              const { password, ...details } = data
              if (profile || register)
                details.age = details.age ? Number(details.age) : null
              if (profile) await request('account', 'PUT', details)
              else {
                if (register)
                  await request('auth/register', 'POST', {
                    profile: details,
                    password,
                  })
                await request('auth/login', 'POST', {
                  username: data.username,
                  password,
                })
              }
              await load()
              setMessage('Account saved.')
            })}
          >
            {inputs(profile || register ? fields : fields.slice(0, 1))}
            {!profile &&
              inputs([
                [
                  'password',
                  register ? 'Password (12 characters minimum)' : 'Password',
                  'password',
                ],
              ])}
            <button>
              {profile ? 'Save profile' : register ? 'Register' : 'Sign in'}
            </button>
          </form>
          {!profile && (
            <button
              onClick={() => {
                setRegister(!register)
                setMessage('')
              }}
            >
              {register ? 'Use existing account' : 'Create account'}
            </button>
          )}
          {profile && (
            <>
              <h3>Platform connections</h3>
              {links.map((l) => (
                <div key={l.id}>
                  <form
                    onSubmit={submit(async () => {
                      await request('account/links/' + l.id, 'DELETE')
                      await load()
                    })}
                  >
                    <span>
                      {l.platform} · {l.handle}
                    </span>
                    <button>Disconnect</button>
                  </form>
                  {l.availability === 'AVAILABLE' ? (
                    <>
                      {l.lastSuccess && (
                        <p>
                          {l.source} · Last synced{' '}
                          {new Date(l.lastSuccess).toLocaleString()}
                          <br />
                          {l.coverage}
                          <br />
                          Rating {l.rating ?? 'unknown'} · {l.identifiedSolves}{' '}
                          identified solves · {l.acceptedEvents} accepted
                          submissions
                          {l.reportedSolved != null && (
                            <>
                              {' '}
                              · Provider-reported lifetime solves{' '}
                              {l.reportedSolved} as of{' '}
                              {new Date(l.reportedAt).toLocaleString()}
                            </>
                          )}
                        </p>
                      )}
                      {l.syncFailed && (
                        <p role="alert">
                          Refresh failed.{' '}
                          {l.lastSuccess
                            ? 'Showing the last successful import.'
                            : 'No successful import yet.'}
                        </p>
                      )}
                      <form
                        onSubmit={submit(async () => {
                          try {
                            await request(
                              'account/links/' + l.id + '/sync',
                              'POST',
                            )
                          } finally {
                            await load()
                          }
                        })}
                      >
                        <button>Import public practice data</button>
                      </form>
                    </>
                  ) : (
                    <p>Practice import unavailable for this platform.</p>
                  )}
                </div>
              ))}
              <form
                onSubmit={submit(async (data) => {
                  await request('account/links', 'POST', data)
                  await load()
                })}
              >
                <label>
                  Platform
                  <select name="platform" aria-label="Platform">
                    {platforms?.map((p) => (
                      <option key={p.slug} value={p.slug}>
                        {p.name}
                      </option>
                    ))}
                  </select>
                </label>
                {inputs([['handle', 'Platform handle', 'text']])}
                <button>Add or replace handle</button>
              </form>
              <GitHubSettings key={profile.username} onBinding={setArchiveBinding}/>
              <h3>Chrome extension</h3>
              <form
                onSubmit={submit(async (data) => {
                  await request('account/extension', 'POST', {
                    code: data.code,
                    captureLink: data.captureLink || null,
                    archiveBinding: data.archiveBinding || null,
                  })
                  setMessage('Approved. Finish connecting in the extension.')
                })}
              >
                {inputs([['code', 'Pairing code from your extension', 'text']])}
                {links
                  .filter((link) => link.platform === 'codeforces')
                  .map((link) => (
                    <label key={link.id}>
                      <input
                        type="checkbox"
                        name="captureLink"
                        value={link.id}
                      />
                      Record accepted submissions for @{link.handle} on
                      Codeforces
                    </label>
                  ))}
                {archiveBinding && <label><input type="checkbox" name="archiveBinding" value={archiveBinding.version}/>Allow saving verified source to {archiveBinding.repository} on {archiveBinding.branch}</label>}
                  <button>Approve extension</button>
              </form>
              <form
                onSubmit={submit(async () => {
                  await request('account/extension', 'DELETE')
                  setMessage('Extension access revoked.')
                })}
              >
                <button>Revoke extension access</button>
              </form>
              <form
                onSubmit={submit(async () => {
                  await request('auth/logout', 'POST')
                  setProfile(null)
                  setLinks([])
                  setRegister(false)
                })}
              >
                <button>Sign out</button>
              </form>
            </>
          )}
        </fieldset>
        <p role="status">{message}</p>
      </section>
    </>
  )
}
