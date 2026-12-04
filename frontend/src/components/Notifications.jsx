import {useCallback,useEffect,useState} from 'react';
import {Bell} from 'lucide-react';
import {api} from '../api/client';
export default function Notifications(){
 const [open,setOpen]=useState(false),[data,setData]=useState({items:[],unread:0}),[error,setError]=useState('');
 const load=useCallback(async()=>{try{setData((await api.get('/notifications')).data);setError('')}catch{setError('Could not load notifications.')}},[]);
 useEffect(()=>{load();let timer=setInterval(load,60000);return()=>clearInterval(timer)},[load]);
 async function read(id){try{await api.put('/notifications/'+id+'/read');await load()}catch{setError('Could not update notification.')}}
 return <div className="notification-menu"><button className="icon-btn" aria-label={'Notifications'+(data.unread?' ('+data.unread+' unread)':'')} aria-expanded={open} onClick={()=>setOpen(!open)}><Bell size={18}/>{data.unread>0&&<span className="notification-badge">{data.unread}</span>}</button>{open&&<div className="account-menu notification-list"><strong>Notifications</strong>{error&&<p role="alert">{error}</p>}{data.items.length?data.items.map(n=><button key={n.id} onClick={()=>read(n.id)}><span>{n.read?'':'● '}{n.message}<small>{new Date(n.createdAt).toLocaleString()}</small></span></button>):<p>No notifications yet.</p>}{data.unread>0&&<button onClick={async()=>{try{await api.put('/notifications/read-all');await load()}catch{setError('Could not mark notifications read.')}}}>Mark all as read</button>}</div>}</div>
}
