import { finishGitHub } from './githubCallback.js'
import Account from './Account.jsx'
import { StrictMode, useEffect, useState } from 'react'
import { createRoot } from 'react-dom/client'
import { loadPlatforms } from './platforms.js'
import './styles.css'

function App() {
  const [signedIn,setSignedIn] = useState(false)
  const [platforms, setPlatforms] = useState(null)
  const [error, setError] = useState(false)
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    const controller = new AbortController()
    loadPlatforms(controller.signal).then(setPlatforms).catch(() => {
      if (!controller.signal.aborted) setError(true)
    })

    return () => controller.abort()
  }, [attempt])

  return (
    <main className="mx-auto max-w-5xl px-6 py-14 sm:py-20">
      <header className="mb-10 border-b border-slate-700 pb-8">
        <p className="mb-4 font-mono font-semibold text-cyan-300">CodeOrbit</p>
        <h1 className="text-4xl font-semibold tracking-tight sm:text-5xl">{signedIn ? 'Practice dashboard' : 'Platform availability'}</h1>
        <p className="mt-4 max-w-xl text-base text-slate-300">
          {signedIn ? 'Review your recorded solves and accepted submissions.' : 'Check which coding platforms have a supported source for practice data.'}
        </p>
      </header>
      <Account platforms={platforms} onSignedIn={setSignedIn} />
      {error ? (
        <div role="alert">
          <p>Platform availability could not be loaded.</p>
          <button
            className="mt-4 rounded bg-cyan-300 px-4 py-2 font-semibold text-slate-950"
            onClick={() => {
              setError(false)
              setAttempt(attempt + 1)
            }}
          >
            Try again
          </button>
        </div>
      ) : platforms === null ? (
        <p role="status">Loading platforms…</p>
      ) : (
        <ul className="grid gap-4 sm:grid-cols-2">
          {platforms.map((platform) => (
            <li key={platform.slug} className="rounded-xl border border-slate-700 bg-slate-900 p-5">
              <h2 className="text-lg font-semibold">{platform.name}</h2>
              <p className="my-2 text-sm font-medium text-cyan-300">
                {platform.availability === 'AVAILABLE' ? 'Sync available' : platform.availability === 'PLANNED' ? 'Planned' : 'Sync unavailable'}
              </p>
              <p className="text-sm leading-relaxed text-slate-300">{platform.detail}</p>
            </li>
          ))}
        </ul>
      )}
    </main>
  )
}

if (location.pathname === '/github/callback') finishGitHub()
else createRoot(document.getElementById('root')).render(
  <StrictMode><App /></StrictMode>,
)
