import {useCallback,useEffect,useState} from "react";
import {Github,RefreshCw,ExternalLink} from "lucide-react";
import {api,errorMessage} from "../api/client";
import {notify} from "../components/UI";
import {useSearchParams} from "react-router-dom";

export default function GithubSync() {
  const [params,setParams]=useSearchParams();
  const oauthError=params.get('error');
  const [status,setStatus]=useState(null);
  const [history,setHistory]=useState(null);
  const [summary,setSummary]=useState(null);
  const [repositories,setRepositories]=useState(null);
  const [error,setError]=useState("");
  const [busy,setBusy]=useState(false);
  const [page,setPage]=useState(0);
  const [confirm,setConfirm]=useState(false);
  const [create,setCreate]=useState(false);
  const [name,setName]=useState("CodeOrbit");
  const [privateRepo,setPrivateRepo]=useState(true);
  const [privateAccess,setPrivateAccess]=useState(false);
  const load=useCallback(async()=>{
    setError("");
    try {
      const [account,records,totals]=await Promise.all([api.get("/github/status"),api.get("/github/sync-history",{params:{page,size:10}}),api.get("/github/summary")]);
      setStatus(account.data);setHistory(records.data);setSummary(totals.data);
    } catch(e){setError(errorMessage(e));}
  },[page]);
  useEffect(()=>{load();},[load]);
  async function action(task) {
    setBusy(true);setError("");
    try {await task();}catch(e){const message=errorMessage(e);setError(message);notify(message,true);}
    finally{setBusy(false);}
  }
  function connect(){action(async()=>{const {data}=await api.get("/github/connect",{params:{privateRepositories:privateAccess}});window.location.assign(data.url);});}
  function choose(repo){action(async()=>{
    await api.post("/github/repository",{owner:repo.owner,name:repo.name,create:false,privateRepo:true});
    setRepositories(null);await load();notify("Repository selected.");
  });}
  function createRepo(e){e.preventDefault();action(async()=>{
    await api.post("/github/repository",{name,create:true,privateRepo});
    setCreate(false);setRepositories(null);await load();notify("Repository created.");
  });}
  return <><header className="platform-heading"><div><h1>🔄 GitHub Sync</h1><p className="subtitle">Keep accepted solutions together in your repository.</p></div></header>
    {oauthError && <div className="github-error" role="alert">{oauthError==='authorization'?'GitHub authorization was cancelled or incomplete.':'Could not connect to GitHub. Please try again.'}<button className="secondary" onClick={()=>setParams({})}>Dismiss</button></div>}
    {error && <div className="github-error" role="alert">{error}<button className="secondary" onClick={load}>Try again</button></div>}
    {!status?<div className="empty">Loading GitHub settings…</div>:<>
      <section className="panel github-account"><Github size={34}/><div><h2>{status.connected?status.username:"Connect GitHub"}</h2>
      <p className="subtitle">{status.connected?"GitHub account connected":"Connect to sync accepted solutions and notes."}</p>
      {!status.connected && <><p className="subtitle">CodeOrbit requests access to public repositories. Enable private access only if you need it.</p><label><input type="checkbox" checked={privateAccess} onChange={e=>setPrivateAccess(e.target.checked)}/> Allow private repositories</label></>}</div>
      {status.connected?<button className="secondary" disabled={busy} onClick={()=>setConfirm(true)}>Disconnect</button>:
        <button className="primary" disabled={busy} onClick={connect}>Connect GitHub</button>}</section>
      {status.connected && <div className="github-settings">
      <section className="panel"><h2>Sync settings</h2><label className="github-setting">Auto Sync
        <input type="checkbox" role="switch" checked={status.autoSync} disabled={busy} onChange={e=>action(async()=>{
          const {data}=await api.put("/github/settings",{autoSync:e.target.checked});setStatus(data);
        })}/></label>
        <div className="github-setting"><span>Only accepted submissions<small>Enabled for all syncs</small></span><input type="checkbox" checked disabled aria-label="Only accepted submissions"/></div>
      </section>
      <section className="panel"><h2>Repository</h2><p>{status.repository?status.repository.owner+" / "+status.repository.name:"No repository selected"}</p>
        <div className="github-buttons"><button className="secondary" disabled={busy} onClick={()=>action(async()=>setRepositories((await api.get("/github/repositories")).data))}>Change</button>
        <button className="secondary" disabled={busy} onClick={()=>setCreate(true)}>Create repository</button></div>
        {repositories && <div className="github-repos">{repositories.length?repositories.map(r=><button key={r.owner+"/"+r.name} disabled={busy} onClick={()=>choose(r)}>{r.owner} / {r.name}</button>):<p>No writable repositories found.</p>}</div>}
      </section></div>}
      {summary && <section className="panel github-summary"><h2>Sync summary</h2><div><span>Solutions synced <strong>{summary.totalSynced}</strong></span><span>Successful <strong>{summary.successful}</strong></span><span>Failed <strong>{summary.failed}</strong></span><span>Last sync <strong>{summary.lastSync?new Date(summary.lastSync).toLocaleString():"Never"}</strong></span></div></section>}
      <section className="panel github-history"><h2>Sync history</h2>
        {history?.items.length?<div className="history-scroll"><table className="history-table github-history-table"><thead><tr><th>Problem</th><th>Language</th><th>File</th><th>Status</th><th>Commit</th><th>Time</th><th></th></tr></thead>
        <tbody>{history.items.map(r=><tr key={r.id}><td>{r.problem}</td><td>{r.language}</td><td>{r.filePath||"—"}</td><td>{r.status}<small className="github-history-error">{r.error}</small></td>
          <td>{r.commitUrl?<a href={r.commitUrl} target="_blank" rel="noreferrer">View <ExternalLink size={12}/></a>:"—"}</td><td>{r.syncedAt?new Date(r.syncedAt).toLocaleString():"—"}</td>
          <td>{r.status==="FAILED"&&<button disabled={busy} onClick={()=>action(async()=>{const result=await api.post("/github/sync/"+r.id+"/retry");notify(result.data.message,result.data.status==="FAILED");await load();})}><RefreshCw size={16}/> Retry</button>}
          {r.status==="CONFLICT" && <div className="github-buttons">{[["KEEP_BOTH","Keep both"],["REPLACE","Replace"],["SKIP","Skip"]].map(([choice,label])=><button key={choice} disabled={busy} onClick={()=>{if(choice==="REPLACE"&&!window.confirm("Replace the existing GitHub solution?"))return;action(async()=>{const result=await api.post("/github/sync/"+r.submissionId,{conflictAction:choice});notify(result.data.message,result.data.status==="FAILED");await load();});}}>{label}</button>)}</div>}</td></tr>)}</tbody></table></div>:<p className="subtitle">No sync history yet.</p>}
        {history?.totalPages>1 && <div className="history-pager"><button disabled={!page} onClick={()=>setPage(p=>p-1)}>Previous</button><span>Page {page+1} of {history.totalPages}</span><button disabled={page+1>=history.totalPages} onClick={()=>setPage(p=>p+1)}>Next</button></div>}
      </section></>}
    {confirm && <div className="github-modal-backdrop"><section role="dialog" aria-modal="true" aria-labelledby="disconnect-title" className="panel github-modal"><h2 id="disconnect-title">Disconnect GitHub?</h2><p>Sync history will remain available.</p><div className="github-buttons"><button className="secondary" onClick={()=>setConfirm(false)}>Cancel</button><button className="primary" disabled={busy} onClick={()=>action(async()=>{await api.delete("/github/disconnect");setConfirm(false);await load();notify("GitHub disconnected.");})}>Disconnect</button></div></section></div>}
    {create && <div className="github-modal-backdrop"><form role="dialog" aria-modal="true" className="panel github-modal" onSubmit={createRepo}><h2>Create repository</h2><label className="field">Repository name<input value={name} required onChange={e=>setName(e.target.value)}/></label><label><input type="checkbox" checked={privateRepo} onChange={e=>setPrivateRepo(e.target.checked)}/> Private repository</label><div className="github-buttons"><button type="button" className="secondary" onClick={()=>setCreate(false)}>Cancel</button><button className="primary" disabled={busy}>Create</button></div></form></div>}
  </>;
}
