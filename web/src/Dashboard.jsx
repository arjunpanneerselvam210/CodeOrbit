import { useEffect, useState } from 'react'
import { request } from './request.js'

function useDashboardData(path, revision, retry) {
  const [result, setResult] = useState(null)
  useEffect(() => {
    let active = true
    request(path)
      .then((data) => {
        if (active) setResult({ path, revision, retry, data })
      })
      .catch(() => {
        if (active) setResult({ path, revision, retry, error: true })
      })
    return () => {
      active = false
    }
  }, [path, revision, retry])
  return result?.path === path &&
    result.revision === revision &&
    result.retry === retry
    ? result
    : null
}
function Counts({ heading, items, total }) {
  return (
    <section>
      <h4>{heading}</h4>
      {items.length ? (
        <dl className="breakdown">
          {items.map((item) => (
            <div key={item.label}>
              <dt>{item.label}</dt>
              <dd>
                {total > 0 && (
                  <meter
                    aria-label={
                      item.label + ' out of ' + total + ' accepted submissions'
                    }
                    min="0"
                    max={total}
                    value={item.count}
                  />
                )}{' '}
                {item.count}
              </dd>
            </div>
          ))}
        </dl>
      ) : (
        <p>No recorded breakdown.</p>
      )}
    </section>
  )
}
function PlatformCard({ card, summary, zone }) {
  const rows = (key) =>
    summary[key].filter((item) => item.platform === card.slug)
  const stale =
    card.lastSync && Date.now() - Date.parse(card.lastSync) > 86400000
  return (
    <article className="practice-card">
      <h3>{card.name}</h3>
      <p>{card.handle ? '@' + card.handle : 'No active connection'}</p>
      <strong>
        {card.solved} identified {card.solved === 1 ? 'solve' : 'solves'}
      </strong>
      <p>{card.submissions} accepted submissions across saved handles</p>
      {card.availability !== 'AVAILABLE' && <p>Practice import unsupported</p>}
      {card.handle && card.availability === 'AVAILABLE' && !card.lastSync && (
        <p>No successful import yet.</p>
      )}
      {card.syncFailed && <p>Last refresh failed.</p>}
      {card.lastSync && (
        <p>
          {stale ? 'Stale · ' : ''}Last synced{' '}
          {new Date(card.lastSync).toLocaleString(undefined, {
            timeZone: zone,
          })}
        </p>
      )}
      {card.rating != null && <p>Account rating {card.rating}</p>}
      {card.coverage && <p>{card.coverage}</p>}
      {card.oldest && (
        <p>
          Recorded activity · {card.oldest} to {card.newest}
        </p>
      )}
      <details>
        <summary>Breakdown for {card.name}</summary>
        <Counts
          heading={
            card.slug === 'codeforces'
              ? 'Problem ratings · distinct solves'
              : 'Difficulty · distinct solves'
          }
          items={rows('difficulties')}
        />
        <Counts heading="Topics · distinct solves" items={rows('topics')} />
        <Counts
          heading="Languages · accepted submissions"
          items={rows('languages')}
          total={card.submissions}
        />
        {card.catalogSize ? (
          <p>
            Current handle catalog completion ·{' '}
            {Math.round((100 * card.catalogSolved) / card.catalogSize)}% (
            {card.catalogSolved} of {card.catalogSize} problems)
          </p>
        ) : (
          <p>
            Catalog completion unavailable. A current, compatible catalog size
            is unknown.
          </p>
        )}
      </details>
    </article>
  )
}
export default function Dashboard({ links, zone }) {
  const [page, setPage] = useState(0)
  const [retry, setRetry] = useState(0)
  const summary = useDashboardData('account/dashboard', links, retry)
  const activity = useDashboardData(
    'account/dashboard/activity?page=' + page,
    links,
    retry,
  )
  const reload = (
    <button type="button" onClick={() => setRetry((n) => n + 1)}>
      Retry dashboard
    </button>
  )
  return (
    <section className="practice mb-10" aria-label="Practice overview">
      {!summary ? (
        <p role="status">Loading practice summary…</p>
      ) : summary.error ? (
        <div role="alert">Practice summary unavailable. {reload}</div>
      ) : (
        <>
          <div className="totals">
            <div>
              <strong>{summary.data.solved}</strong>
              <span>Distinct platform problems</span>
            </div>
            <div>
              <strong>{summary.data.submissions}</strong>
              <span>Accepted submissions</span>
            </div>
          </div>
          <p>
            Overall solves are the sum of distinct problems on each platform.
          </p>
          <h2>Platforms</h2>
          <div className="platform-grid">
            {summary.data.platforms.map((card) => (
              <PlatformCard
                key={card.slug}
                card={card}
                summary={summary.data}
                zone={zone}
              />
            ))}
          </div>
        </>
      )}
      <h2>Practice history</h2>
      <p>Recorded accepted submissions · newest first · {zone}</p>
      {!activity ? (
        <p role="status">Loading practice history…</p>
      ) : activity.error ? (
        <div role="alert">Practice history unavailable. {reload}</div>
      ) : (
        <>
          {activity.data.entries.length ? (
            <ol className="practice-history">
              {activity.data.entries.map((row) => (
                <li key={row.linkId + '/' + row.submissionId}>
                  <strong>{row.title}</strong>
                  <span>
                    {row.name} · @{row.handle} · {row.language}
                  </span>
                  <time dateTime={row.instant || row.day}>
                    {row.instant
                      ? new Date(row.instant).toLocaleString(undefined, {
                          timeZone: zone,
                        })
                      : row.day}
                  </time>
                </li>
              ))}
            </ol>
          ) : (
            <p>No accepted submissions recorded on this page.</p>
          )}
          {(page > 0 || activity.data.hasNext) && (
            <nav aria-label="History pages">
              <button
                disabled={page === 0}
                onClick={() => setPage((n) => n - 1)}
              >
                Previous
              </button>
              <span aria-live="polite">Page {page + 1}</span>
              <button
                disabled={!activity.data.hasNext}
                onClick={() => setPage((n) => n + 1)}
              >
                Next
              </button>
            </nav>
          )}
        </>
      )}
    </section>
  )
}
