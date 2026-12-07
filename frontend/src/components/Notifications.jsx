import {useCallback, useEffect, useRef, useState} from 'react';
import {Bell, BellOff, CheckCheck, Trash2} from 'lucide-react';
import {api} from '../api/client';

export default function Notifications() {
  const menu = useRef(null);
  const [open, setOpen] = useState(false);
  const [data, setData] = useState({items: [], unread: 0});
  const [error, setError] = useState('');
  const [busyId, setBusyId] = useState(null);
  const load = useCallback(async () => {
    try { setData((await api.get('/notifications')).data); setError(''); }
    catch { setError('Could not load notifications.'); }
  }, []);
  useEffect(() => { load(); const timer = setInterval(load, 60000); return () => clearInterval(timer); }, [load]);
  useEffect(() => {
    if (!open) return;
    const outside = e => { if (!menu.current?.contains(e.target)) setOpen(false); };
    const escape = e => { if (e.key === 'Escape') setOpen(false); };
    document.addEventListener('pointerdown', outside); document.addEventListener('keydown', escape);
    return () => { document.removeEventListener('pointerdown', outside); document.removeEventListener('keydown', escape); };
  }, [open]);
  async function read(id) {
    try { await api.put('/notifications/' + id + '/read'); await load(); }
    catch { setError('Could not mark this notification as read.'); }
  }
  async function remove(id) {
    setBusyId(id);
    try { await api.delete('/notifications/' + id); await load(); }
    catch { setError('Could not delete this notification. Please try again.'); }
    finally { setBusyId(null); }
  }
  async function readAll() {
    try { await api.put('/notifications/read-all'); await load(); }
    catch { setError('Could not mark notifications as read.'); }
  }
  return <div className="notification-menu" ref={menu}>
    <button className="icon-btn" aria-label={'Notifications' + (data.unread ? ' (' + data.unread + ' unread)' : '')} aria-expanded={open} onClick={() => setOpen(!open)}><Bell size={18}/>{data.unread > 0 && <span className="notification-badge">{data.unread}</span>}</button>
    {open && <section className="account-menu notification-list" aria-label="Notifications">
      <header className="notification-header"><div><h2>Notifications</h2><p>{data.unread ? `${data.unread} unread` : 'You’re all caught up'}</p></div>{data.unread > 0 && <button className="notification-read-all" onClick={readAll}><CheckCheck size={16}/> Mark all read</button>}</header>
      {error && <p className="notification-error" role="alert">{error}</p>}
      <div className="notification-items">{data.items.length ? data.items.map(n => <article className={'notification-item' + (n.read ? '' : ' is-unread')} key={n.id}>
        <span className="notification-indicator" aria-hidden="true"/>
        <div className="notification-content"><p>{n.message}</p><time dateTime={n.createdAt}>{new Date(n.createdAt).toLocaleString()}</time>{!n.read && <button className="notification-read" onClick={() => read(n.id)}>Mark as read</button>}</div>
        <button className="notification-delete" aria-label={'Delete notification: ' + n.message} title="Delete notification" disabled={busyId === n.id} onClick={() => remove(n.id)}><Trash2 size={17}/></button>
      </article>) : <div className="notification-empty"><BellOff size={22}/><p>No notifications yet.</p></div>}</div>
    </section>}
  </div>;
}
