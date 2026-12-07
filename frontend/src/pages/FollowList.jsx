import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { api, errorMessage } from '../api/client';
import FriendCard from '../components/FriendCard';

export default function FollowList() {
  const { username, direction } = useParams();
  const [rows, setRows] = useState(null), [error, setError] = useState(''), [page, setPage] = useState(0);
  useEffect(() => { setPage(0); }, [username, direction]);
  useEffect(() => {
    setRows(null);
    api.get('/users/' + encodeURIComponent(username) + '/' + direction, { params: { page, size: 20 } })
      .then(r => { setRows(r.data); setError(''); })
      .catch(e => setError(e.response?.status === 403 ? 'This list is private.' : errorMessage(e)));
  }, [username, direction, page]);
  return <main className="public-page">
    <Link to={'/u/' + encodeURIComponent(username)}>← Back to profile</Link>
    <h1 className="follow-list-heading">{direction === 'followers' ? 'Followers' : 'Following'}</h1>
    {error ? <p role="alert">{error}</p> : rows === null ? <p>Loading…</p> : rows.length ? <div className="friend-list">{rows.map(person => <FriendCard key={person.username} person={person} />)}</div> : <section className="panel">No users yet.</section>}
    {rows && <nav className="friends-pagination" aria-label="Profile list pages"><button className="secondary" disabled={page === 0} onClick={() => setPage(page - 1)}>Previous</button><span>Page {page + 1}</span><button className="secondary" disabled={rows.length < 20} onClick={() => setPage(page + 1)}>Next</button></nav>}
  </main>;
}
