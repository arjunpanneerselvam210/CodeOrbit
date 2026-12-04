import {useEffect,useState} from 'react';
import {Link} from 'react-router-dom';
import {api} from '../api/client';
const imageBase=(import.meta.env.VITE_API_URL||'http://localhost:8080/api').replace(/\/api\/?$/,'');
export default function UserSearch(){const [query,setQuery]=useState(''),[rows,setRows]=useState(null),[loading,setLoading]=useState(false),[error,setError]=useState(false);
 useEffect(()=>{let active=true;if(query.trim().length<2){setRows(null);setLoading(false);setError(false);return}setLoading(true);const timer=setTimeout(()=>api.get('/users/search',{params:{q:query}}).then(r=>{if(active){setRows(r.data);setError(false)}}).catch(()=>{if(active)setError(true)}).finally(()=>{if(active)setLoading(false)}),300);return()=>{active=false;clearTimeout(timer)}},[query]);
 return <div className="user-search"><input aria-label="Search users" placeholder="Search users…" value={query} onChange={e=>setQuery(e.target.value)}/>{query.trim().length>=2&&<div className="search-results">{loading?<p>Searching…</p>:error?<p>Search unavailable.</p>:rows?.length?rows.map(u=><Link key={u.username} to={'/u/'+encodeURIComponent(u.username)} onClick={()=>setQuery('')}>{u.avatarUrl&&<img src={imageBase+u.avatarUrl} alt="" style={{width:28,height:28,borderRadius:'50%',verticalAlign:'middle',marginRight:8}}/>}{u.fullName} · @{u.username}</Link>):<p>No users found.</p>}</div>}</div>
}
