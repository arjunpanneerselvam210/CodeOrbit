import {useEffect,useState} from 'react';
import ActivityHeatmap from '../components/ActivityHeatmap';
import YearSelect from '../components/YearSelect';
import {PlatformMark, platforms as platformInfo} from '../components/PlatformCard';
import {difficultyColor} from '../components/chartColors';
import {useNavigate,useSearchParams} from 'react-router-dom';
import {ResponsiveContainer,PieChart,Pie,Cell,Tooltip,LineChart,Line,XAxis,YAxis,BarChart,Bar} from 'recharts';
import {api,errorMessage} from '../api/client';
import {useAuth} from '../context/AuthContext';
const platforms=['ALL','LEETCODE','GFG','CODECHEF','CODEFORCES','HACKERRANK'];
const colors=['#39bd8b','#f6bd43','#f06069','#8675ec','#457de5','#b977e4'];
function useData(paths,params){
  const [state,setState]=useState({key:null,data:null,error:''});
  const paramsKey=JSON.stringify(params), pathsKey=JSON.stringify(paths), key=pathsKey+paramsKey;
  useEffect(()=>{
    let active=true,request=0;
    const controller=new AbortController();
    async function load(){
      const current=++request;
      try{
        const result=await Promise.all(JSON.parse(pathsKey).map(path=>api.get(path,{params:JSON.parse(paramsKey),signal:controller.signal})));
        if(active&&current===request)setState({key,data:result.map(r=>r.data),error:''});
      }catch(e){
        if(active&&current===request)setState(previous=>({key,data:previous.key===key?previous.data:null,error:errorMessage(e)}));
      }
    }
    load();const id=setInterval(load,60000);window.addEventListener('focus',load);
    return()=>{active=false;controller.abort();clearInterval(id);window.removeEventListener('focus',load)};
  },[key,paramsKey,pathsKey]);
  return state.key===key?state:{data:null,error:''};
}
function Filter({value,onChange}){return <select aria-label="Platform" value={value} onChange={e=>onChange(e.target.value)}>{platforms.map(p=><option key={p} value={p}>{p==='ALL'?'All platforms':p}</option>)}</select>}
function Donut({values, difficulty=false}){const known=Object.entries(values).filter(([name])=>name.toUpperCase()!=='UNKNOWN').reduce((sum,[,value])=>sum+value,0);if(difficulty&&!known){const total=Object.values(values).reduce((sum,value)=>sum+value,0);return <p className="subtitle">{total} tracked problems · Difficulty not available</p>}const entries=Object.entries(values).filter(([,v])=>v>0).map(([name,value])=>({name,value}));const color=(name,i)=>difficulty?difficultyColor(name,colors[i%colors.length]):colors[i%colors.length];return entries.length?<div className="chart"><ResponsiveContainer><PieChart><Pie data={entries} dataKey="value" nameKey="name" innerRadius="55%" outerRadius="80%">{entries.map((e,i)=><Cell key={e.name} fill={color(e.name,i)}/>)}</Pie><Tooltip contentStyle={tooltipStyle} itemStyle={{color:"var(--text)"}} cursor={false}/></PieChart></ResponsiveContainer><ul>{entries.map((e,i)=><li key={e.name}><span style={{color:color(e.name,i)}}>●</span> {e.name}: {e.value}</li>)}</ul></div>:<p className="subtitle">No data yet.</p>}
const names={LEETCODE:'LeetCode',GFG:'GeeksforGeeks',CODEFORCES:'Codeforces',HACKERRANK:'HackerRank',CODECHEF:'CodeChef'};
function PlatformDifficulty({platforms}) {
 const available=platforms.filter(p=>[p.importedEasy,p.importedMedium,p.importedHard].every(Number.isInteger));
 if(!available.length)return <p className="subtitle">No connected platform has provided a difficulty breakdown.</p>;
 const totals={EASY:0,MEDIUM:0,HARD:0};
 available.forEach(p=>{totals.EASY+=p.importedEasy;totals.MEDIUM+=p.importedMedium;totals.HARD+=p.importedHard});
 return <><p className="subtitle">Reported by {available.map(p=>names[p.platform]||p.platform).join(', ')}. Totals are all-time and may include the same problem on different platforms.</p><Donut values={totals} difficulty/></>;
}
const tooltipStyle={background:'var(--surface)',border:'1px solid var(--border)',borderRadius:10,color:'var(--text)'};
function Card({label,value}){return <section className="panel metric"><span>{label}</span><strong>{value}</strong></section>}
export function Dashboard(){
 const {user}=useAuth(),[platform,setPlatform]=useState('ALL');const {data,error}=useData(['/analytics/dashboard'],{platform});const navigate=useNavigate();const d=data?.[0];
 return <><header className="analytics-head"><div><h1>👋 Welcome back, {user.fullName.split(' ')[0]}!</h1><p className="subtitle">Your tracked coding activity at a glance.</p></div><Filter value={platform} onChange={setPlatform}/></header>{error&&<p role="alert">{error}</p>}{!d?<p>Loading dashboard…</p>:<><div className="metric-grid">{[['🧩 Tracked problems solved',d.totalProblems],['✅ Accepted submissions',d.acceptedSubmissions],['📦 GitHub solutions',d.githubSolutions],['🔥 Current streak',d.currentStreak+' days'],['🏆 Longest streak',d.longestStreak+' days'],['📅 Active days',d.activeDays],['🔗 Connected platforms',d.connectedPlatforms]].map(([label,value])=><Card key={label} label={label} value={value}/>)}</div><p className="subtitle">Tracked problems count unique solves; accepted submissions count every accepted event; GitHub solutions count successful syncs. Imported platform counts are shown separately.</p><div className="analytics-grid"><section className="panel"><h2>🎯 Platform difficulty breakdown</h2><PlatformDifficulty platforms={d.platforms}/></section><section className="panel"><h2>📈 Problems solved this month</h2>{Object.keys(d.solvedThisMonth).length?<div className="chart-area"><ResponsiveContainer><LineChart data={Object.entries(d.solvedThisMonth).map(([date,value])=>({date:date.slice(8),value}))}><XAxis dataKey="date"/><YAxis allowDecimals={false}/><Tooltip contentStyle={tooltipStyle} itemStyle={{color:"var(--text)"}} cursor={false}/><Line dataKey="value" stroke="#8065f4"/></LineChart></ResponsiveContainer></div>:<p className="subtitle">No tracked solves this month.</p>}</section></div><section className="panel"><h2>🌐 Platform overview</h2><div className="metric-grid">{d.platforms.length?d.platforms.map(p=><button className="panel platform-summary" key={p.platform} onClick={()=>navigate('/analytics?platform='+p.platform)}><div className="platform-summary-heading">{platformInfo[p.platform]&&<PlatformMark platform={p.platform}/>}<strong>{platformInfo[p.platform]?.[0] || p.platform}</strong></div><span>{p.profileSolvedTotal!=null?'Profile total: '+p.profileSolvedTotal:'Platform total: '+(p.importedTotal??'Not available')}</span><span>Tracked: {p.trackedTotal}</span><small>{p.lastSyncedAt?'Synced '+new Date(p.lastSyncedAt).toLocaleDateString():'Not synced'}</small></button>):<p className="subtitle">No connected platforms yet.</p>}</div></section></>}</>
}
function RefreshMetadata(){
 const [busy,setBusy]=useState(false),[message,setMessage]=useState('');
 async function refresh(){setBusy(true);setMessage('Refreshing tracked problem details…');let attempted=0,updated=0;try{for(const path of ['/analytics/refresh-leetcode-metadata','/analytics/refresh-platform-difficulty']){let after=0,result;do{result=(await api.post(path,null,{params:{after}})).data;attempted+=result.attempted;updated+=result.updated;after=result.nextAfter}while(result.hasMore)}setMessage(`Updated ${updated} of ${attempted} tracked problems. Some details may be unavailable.`);window.dispatchEvent(new Event('focus'))}catch(e){setMessage(errorMessage(e))}finally{setBusy(false)}}
 return <div className="github-buttons"><button className="secondary" disabled={busy} onClick={refresh}>{busy?'Refreshing…':'Refresh problem details'}</button>{message&&<span role="status">{message}</span>}</div>
}
export function Analytics(){
 const [params,setParams]=useSearchParams();const platform=params.get('platform')||'ALL';const [tab,setTab]=useState('Overview');const [months,setMonths]=useState(0);const [year,setYear]=useState(new Date().getFullYear());
 const {data,error}=useData(['/analytics/dashboard','/analytics/topics','/analytics/languages','/analytics/monthly'],{platform,year,months});
 if(!data)return <><h1>📊 DSA Analytics</h1><p>{error||'Loading analytics…'}</p></>;const [dash,topics,languages,monthly]=data;
 const topicCounts=Object.fromEntries(['Strong','Moderate','Weak','Not practiced'].map(k=>[k,topics.topics.filter(t=>t.status===k).length]));
 const topicRows=topics.topics.slice().sort((a,b)=>b.count-a.count);const values=Object.fromEntries(languages.languages.map(l=>[l.language,l.count]));
 return <><header className="analytics-head"><div><h1>📊 DSA Analytics</h1><p className="subtitle">Based on problems and submissions tracked by CodeOrbit.</p></div><div><select aria-label="Date range" value={months} onChange={e=>setMonths(Number(e.target.value))}><option value={0}>All time</option><option value={6}>Last 6 months</option><option value={12}>Last 12 months</option></select><Filter value={platform} onChange={v=>setParams(v==='ALL'?{}:{platform:v})}/></div></header><RefreshMetadata/><nav className="analytics-tabs">{['Overview','Topics','Languages','Difficulty'].map(t=><button key={t} aria-pressed={t===tab} onClick={()=>setTab(t)}>{t}</button>)}</nav>{tab==='Overview'&&<div className="metric-grid"><Card label="Total unique problems" value={dash.totalProblems}/><Card label="Topic coverage" value={topics.topics.filter(t=>t.count>0).length+" / "+topics.topics.length}/></div>}<div className="analytics-grid">{(tab==='Overview'||tab==='Difficulty')&&<section className="panel"><h2>Platform difficulty breakdown</h2><PlatformDifficulty platforms={dash.platforms}/></section>}{(tab==='Overview'||tab==='Topics')&&<section className="panel"><h2>{tab==='Overview'?'Top topics':'Topic progress'}</h2>{tab==='Topics'&&<Donut values={topicCounts}/>}<p className="subtitle">Strong ≥20 · Moderate 8–19 · Weak 1–7</p><div className="topic-list">{!topicRows.some(t=>t.count>0)&&<p className="subtitle">No topic tags are available for tracked problems yet.</p>}{topicRows.filter(t=>t.count>0).slice(0,tab==='Overview'?5:undefined).map(t=><div key={t.topic}><span>{t.topic}</span><strong>{t.count} · {t.status}</strong><progress max={Math.max(20,t.count)} value={t.count}/></div>)}</div></section>}{tab==='Languages'&&<section className="panel"><h2>Language usage</h2><p className="subtitle">Based on accepted submissions</p><Donut values={values}/></section>}<section className="panel"><div className="analytics-head"><h2>Monthly progress</h2><YearSelect value={year} onChange={setYear}/></div><p className="subtitle">Unique problems first solved per month</p><div className="chart-area"><ResponsiveContainer><BarChart data={monthly}><XAxis dataKey="month"/><YAxis allowDecimals={false}/><Tooltip contentStyle={tooltipStyle} itemStyle={{color:"var(--text)"}} cursor={false}/><Bar dataKey="solved" fill="#7659e8"/></BarChart></ResponsiveContainer></div></section></div></>
}
export function Activity(){
 const [platform,setPlatform]=useState('ALL'),[year,setYear]=useState(new Date().getFullYear()),[month,setMonth]=useState(0);const {data,error}=useData(['/activity/heatmap','/analytics/monthly'],{platform,year});

 if(!data)return <><h1>🗓️ Activity heatmap</h1><p role={error?"alert":undefined}>{error||"Loading activity…"}</p></>;
 const active=(data?.[0]||[]).filter(d=>!month||Number(d.date.slice(5,7))===month);const total=active.reduce((n,d)=>n+d.total,0);const breakdown={};active.forEach(day=>Object.entries(day.perPlatform).forEach(([p,n])=>breakdown[p]=(breakdown[p]||0)+n));const unique=(data?.[1]||[]).filter(m=>!month||m.month===month).reduce((n,m)=>n+m.solved,0);
 return <><header className="analytics-head"><div><h1>🗓️ Activity heatmap</h1><p className="subtitle">Accepted submissions tracked by CodeOrbit, not unique problems.</p></div><div><Filter value={platform} onChange={setPlatform}/><select aria-label="Month" value={month} onChange={e=>setMonth(Number(e.target.value))}><option value={0}>Full year</option>{Array.from({length:12},(_,i)=><option value={i+1} key={i}>{new Date(Date.UTC(year,i,1)).toLocaleString("en",{month:"long",timeZone:"UTC"})}</option>)}</select><YearSelect value={year} onChange={setYear}/></div></header>{error&&<p role="alert">{error}</p>}{!data&&<p className="subtitle">Loading activity…</p>}<section className="panel"><h2>Coding activity {year}</h2><ActivityHeatmap year={year} month={month} activity={data[0]||[]}/><div className="heatmap-legend"><span>Less</span>{[0,1,2,3,4].map(level=><span key={level} className={'heatmap-day level-'+level} />)}<span>More</span></div></section><div className="metric-grid"><Card label="Total activity" value={total}/><Card label="Active days" value={active.length}/><Card label="Accepted submissions" value={total}/><Card label="Problems first solved" value={unique}/></div><section className="panel"><h2>Platform breakdown</h2><div className="topic-list">{Object.entries(breakdown).map(([p,n])=><div key={p}><span>{p}</span><strong>{n}</strong><progress max={total||1} value={n}/></div>)}</div>{!total&&<p className="subtitle">No activity yet.</p>}</section></>
}
