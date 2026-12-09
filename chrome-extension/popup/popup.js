const byId=id=>document.getElementById(id);
const loading=byId("loading"),loginView=byId("login"),connected=byId("connected"),settings=byId("settings");
let current=null;
async function send(type,fields={}) {
  const response=await chrome.runtime.sendMessage({type,...fields});
  if (!response?.ok) throw new Error(response?.error || "CodeOrbit could not respond.");
  return response;
}
function show(view) {
  for (const element of [loading,loginView,connected,settings]) element.hidden=element!==view;
  byId("settings-toggle").hidden=view===loginView || view===loading;
}
function setText(id,text){byId(id).textContent=text;}
async function refresh() {
  try {
    const data=await send("STATUS");current=data;
    if (!data.loggedIn) {show(loginView);return;}
    setText("username",data.user.fullName);setText("avatar",data.user.fullName.trim().charAt(0).toUpperCase());
    byId("ask").checked=data.askBeforePushing!==false;
    byId("sync-state").dataset.state=data.github?.connected?"connected":"disconnected";
    setText("sync-state",data.github?.connected?(data.github.autoSync?"Enabled":"Auto sync off"):"Not connected");
    setText("sync-result",data.lastResult?.text || "No syncs yet.");
    byId("conflict-actions").hidden=data.lastResult?.kind!=="conflict";
    const activity=byId("activity");activity.replaceChildren();
    if (data.activity) {
      const title=document.createElement("strong");title.textContent=data.activity.title;
      const detail=document.createElement("p");detail.textContent=data.activity.platform+" · "+data.activity.language+" · Accepted";
      activity.append(title,detail);
    } else activity.textContent="No submission captured yet.";
    byId("status-error").hidden=!data.error;setText("status-error",data.error || "");
    byId("sync-now").disabled=!data.lastSubmission;
    show(connected);
  } catch(e) {show(loginView);byId("login-error").hidden=false;setText("login-error",e.message);}
}
byId("login-form").addEventListener("submit",async event=>{
  event.preventDefault();const button=byId("login-button"),error=byId("login-error");button.disabled=true;error.hidden=true;
  const loginForm=event.currentTarget;
  const form=new FormData(loginForm);
  try {await send("LOGIN",{email:form.get("email"),password:form.get("password")});loginForm.reset();await refresh();}
  catch(e){error.hidden=false;error.textContent=e.message;}finally{button.disabled=false;}
});
for(const id of ["settings-toggle","open-settings"]) byId(id).addEventListener("click",()=>show(settings));
byId("back").addEventListener("click",()=>show(connected));
byId("logout").addEventListener("click",async()=>{await send("LOGOUT");current=null;show(loginView);});
byId("ask").addEventListener("change",event=>send("SET_ASK",{value:event.target.checked}));
for(const id of ["dashboard","view-dashboard"]) byId(id).addEventListener("click",()=>send("OPEN_DASHBOARD"));
byId("sync-now").addEventListener("click",async()=>{
  const button=byId("sync-now");button.disabled=true;
  try {const result=await send("RETRY");setText("sync-result",result.text);}
  catch(e){setText("sync-result",e.message);}finally{await refresh();}
});
for (const button of document.querySelectorAll("[data-action]")) button.addEventListener("click",async()=>{
  if (button.dataset.action==="REPLACE" && !confirm("Replace the existing GitHub solution?")) return;
  button.disabled=true;
  try {await send("RESOLVE_CONFLICT",{action:button.dataset.action});await refresh();}
  catch(e){setText("sync-result",e.message);}finally{button.disabled=false;}
});
refresh();
