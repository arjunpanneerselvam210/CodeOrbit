import { useEffect, useState } from 'react';
import { api, errorMessage } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { notify } from '../components/UI';
import FriendCard from '../components/FriendCard';

export default function Friends() {
  const { user } = useAuth();
  const [tab, setTab] = useState('following'), [page, setPage] = useState(0), [sort, setSort] = useState('name');
  const [rows, setRows] = useState(null), [error, setError] = useState('');
  async function load() {
    setRows(null);
    try {
      const result = await api.get(tab === 'requests' ? '/follows/requests' : '/users/' + encodeURIComponent(user.username) + '/' + tab, { params: { page, size: 20, sort } });
      setRows(result.data); setError('');
    } catch (e) { setError(errorMessage(e)); }
  }
  useEffect(() => { load(); }, [tab, page, sort]);
  async function act(id, action) {
    try { await api.post('/follows/requests/' + id + '/' + action); await load(); }
    catch (e) { notify(errorMessage(e), true); }
  }
  async function remove(username) {
    if (!window.confirm('Remove this follower?')) return;
    try { await api.delete('/users/me/followers/' + encodeURIComponent(username)); await load(); }
    catch (e) { notify(errorMessage(e), true); }
  }
  return <>
    <h1>🤝 Friends</h1><p className="subtitle">Connect with other developers.</p>
    <div className="analytics-tabs">{['following', 'followers', 'requests'].map(t => <button key={t} aria-pressed={tab === t} onClick={() => { setPage(0); setTab(t); }}>{t[0].toUpperCase() + t.slice(1)}</button>)}</div>
    {tab !== 'requests' && <label className="friends-sort">Sort by <select value={sort} onChange={e => { setPage(0); setSort(e.target.value); }}><option value="name">Name</option><option value="recent">Recently active</option></select></label>}
    {error ? <p role="alert">{error}</p> : rows === null ? <p>Loading…</p> : rows.length === 0 ? <section className="panel">Nothing here yet.</section> : <div className="friend-list">{rows.map(row => {
      const person = row.user || row;
      return <FriendCard key={person.username} person={person}>{row.user ? <><button className="primary" onClick={() => act(row.id, 'accept')}>Accept</button><button className="secondary" onClick={() => act(row.id, 'decline')}>Decline</button></> : tab === 'followers' ? <button className="secondary friend-remove" onClick={() => remove(person.username)}>Remove follower</button> : null}</FriendCard>;
    })}</div>}
    {tab !== 'requests' && rows && <nav className="friends-pagination" aria-label="Friends pages"><button className="secondary" disabled={page === 0} onClick={() => setPage(page - 1)}>Previous</button><span>Page {page + 1}</span><button className="secondary" disabled={rows.length < 20} onClick={() => setPage(page + 1)}>Next</button></nav>}
  </>;
}
