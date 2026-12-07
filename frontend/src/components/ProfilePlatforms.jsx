const names = {LEETCODE:'LeetCode', CODEFORCES:'Codeforces', GFG:'GeeksforGeeks', HACKERRANK:'HackerRank', CODECHEF:'CodeChef'};
const nameFor = name => names[name] || name;

export function ProfileSocialLinks({links}) {
  const other = [['GitHub', links.github], ['LinkedIn', links.linkedin]].filter(([,url]) => url);
  const platforms = links.platforms || [];
  return <section className="panel profile-list-panel"><h2>Social links</h2>
    {other.length + platforms.length === 0 ? <p className="subtitle">No social links added yet.</p> : <ul className="profile-link-list">
      {other.map(([name,url]) => <li key={name}><a href={url} target="_blank" rel="noreferrer">{name} <span aria-hidden="true">↗</span></a></li>)}
      {platforms.map(item => <li key={item.platform}><div><strong>{nameFor(item.platform)}</strong><a href={item.profileUrl} target="_blank" rel="noreferrer">@{item.username} <span aria-hidden="true">↗</span></a></div><span className={'profile-verification '+(item.verified?'is-verified':'')}>{item.verified?'Verified':'Not verified'}</span></li>)}
    </ul>}
  </section>;
}

export function ProfilePlatformStats({platforms}) {
  return <section className="panel profile-list-panel"><h2>Platform statistics</h2>
    {platforms.length ? <ul className="profile-stat-list">{platforms.map(item => <li key={item.platform}>
      <div className="profile-stat-heading"><strong>{nameFor(item.platform)}</strong><span className={'profile-verification '+(item.verified?'is-verified':'')}>{item.verified?'Verified':'Not verified'}</span></div>
      <p className="profile-stat-total">{item.total == null ? 'Solved count unavailable' : `${item.total} solved`}</p>
      <div className="profile-stat-difficulties">{[item.easy,item.medium,item.hard].every(value=>value==null) ? <span>Difficulty not available</span> : [['Easy',item.easy],['Medium',item.medium],['Hard',item.hard]].map(([label,value]) => <span key={label}>{label} <strong>{value ?? '—'}</strong></span>)}</div>
      <small>Last synced {item.lastSynced ? new Date(item.lastSynced).toLocaleDateString() : 'not available'}</small>
    </li>)}</ul> : <p className="subtitle">No platforms connected.</p>}
  </section>;
}
