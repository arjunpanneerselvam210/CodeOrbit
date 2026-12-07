import {request,login,postSubmission,getStatus,DASHBOARD_URL} from "../utils/api.js";
import {buildSubmissionId,resultMessage,createHandled} from "../utils/helpers.js";

const handled = createHandled();
const claimKey = key => "claim:" + key;
let activeSession = 0;
let refreshInFlight = null;
async function session() { return (await chrome.storage.local.get("session")).session; }
async function clearSession() {
  activeSession++;
  handled.clear();
  await chrome.storage.session.clear();
  await chrome.storage.local.remove(["session","lastSubmission","activity","lastResult"]);
}
async function tokenCall(fn) {
  let current=await session();
  if (!current) throw new Error("Sign in to CodeOrbit in the extension.");
  const generation=activeSession;
  try { return await fn(current.accessToken); }
  catch (error) {
    if (error.status!==401) throw error;
    try {
      let latest=await session();
      if (generation!==activeSession || latest?.user?.id!==current.user.id) throw new Error("The account changed. Sign in again.");
      if (latest.refreshToken===current.refreshToken) {
        if (!refreshInFlight || refreshInFlight.token!==current.refreshToken || refreshInFlight.generation!==generation) {
          const token=current.refreshToken;
          const promise=(async()=>{
            const refreshed=await request("/auth/refresh",{method:"POST",body:{refreshToken:token}});
            const saved=await session();
            if (generation!==activeSession || saved?.refreshToken!==token) throw new Error("The account changed. Sign in again.");
            await chrome.storage.local.set({session:refreshed});
            return refreshed;
          })();
          refreshInFlight={token,generation,promise};
          promise.finally(()=>{if(refreshInFlight?.promise===promise)refreshInFlight=null;}).catch(()=>{});
        }
        latest=await refreshInFlight.promise;
      }
      const refreshed=latest;
      return await fn(refreshed.accessToken);
    } catch (refreshError) {
      if (refreshError.status===401 && generation===activeSession) {
        await clearSession();
        throw new Error("Session expired. Sign in to CodeOrbit again.");
      }
      throw refreshError;
    }
  }
}
function trusted(sender) {
  if (sender.id!==chrome.runtime.id) return false;
  const url=sender.url || "";
  return url.startsWith(chrome.runtime.getURL("")) ||
    /^https:\/\/(codeforces\.com|leetcode\.com|www\.geeksforgeeks\.org|www\.hackerrank\.com|www\.codechef\.com)\//.test(url);
}
function contentSender(sender) {
  try {
    const url=new URL(sender.url);
    return sender.tab?.id!=null && url.protocol==="https:" && ["codeforces.com","leetcode.com","www.geeksforgeeks.org","www.hackerrank.com","www.codechef.com"].includes(url.hostname);
  } catch { return false; }
}
async function persistResult(submission,result) {
  await chrome.storage.local.set({lastSubmission:submission,activity:{
    platform:submission.platform,title:submission.title,language:submission.language,status:submission.status
  },lastResult:result});
}
async function dispatch(message,sender) {
  if (!trusted(sender)) throw new Error("Untrusted sender.");
  switch(message.type) {
    case "LOGIN": {
      if (contentSender(sender)) throw new Error("Login is only available in the popup.");
      const data=await login(message.email,message.password);
      await clearSession();
      await chrome.storage.local.set({session:data});
      return {user:data.user};
    }
    case "LOGOUT": {
      if (contentSender(sender)) throw new Error("Invalid request.");
      const current=await session();
      await clearSession();
      if (current?.refreshToken) await request("/auth/logout",{method:"POST",body:{refreshToken:current.refreshToken}}).catch(()=>{});
      return {};
    }
    case "STATUS": {
      const current=await session();
      const stored=await chrome.storage.local.get(["activity","lastResult","askBeforePushing","lastSubmission"]);
      if (!current) return {loggedIn:false};
      let github;
      try {github=await tokenCall(getStatus);} catch(e) {return {loggedIn:!!(await session()),user:current.user,...stored,error:e.message};}
      return {loggedIn:true,user:current.user,github,...stored};
    }
    case "SET_ASK":
      if (contentSender(sender)) throw new Error("Invalid request.");
      await chrome.storage.local.set({askBeforePushing:!!message.value}); return {};
    case "CODEFORCES_PROFILE_COUNT": {
      if (!contentSender(sender)) throw new Error("Invalid sender.");
      const url = new URL(sender.url);
      const match = url.hostname === "codeforces.com" && url.pathname.match(/^\/profile\/([A-Za-z0-9_.-]+)\/?$/);
      if (!match || match[1].toLowerCase() !== String(message.username).toLowerCase()
          || !Number.isSafeInteger(message.total) || message.total < 0 || message.total > 10000000)
        throw new Error("Invalid profile count.");
      await tokenCall(token => request("/platforms/codeforces/profile-count", {
        method:"POST", token, body:{username:message.username,total:message.total}
      }));
      return {};
    }
    case "CODEFORCES_HISTORY_BATCH": {
      if (!contentSender(sender)) throw new Error("Invalid sender.");
      const url = new URL(sender.url);
      const match = url.hostname === "codeforces.com" && url.pathname.match(/^\/submissions\/([A-Za-z0-9_.-]+)(?:\/page\/\d+)?\/?$/);
      if (!match || match[1].toLowerCase() !== String(message.username).toLowerCase()
          || !Array.isArray(message.submissions) || !message.submissions.length || message.submissions.length > 50)
        throw new Error("Invalid history batch.");
      return await tokenCall(async token => {
        const accounts = await request("/platforms", {token});
        const account = accounts.find(a => a.platform === "CODEFORCES" && a.verificationStatus === "VERIFIED"
          && a.platformUsername?.toLowerCase() === match[1].toLowerCase());
        if (!account) throw new Error("Connect and verify this Codeforces account in CodeOrbit first.");
        return await request("/platforms/" + account.id + "/import-browser-history", {
          method:"POST", token, body:{username:match[1],submissions:message.submissions}
        });
      });
    }
    case "CODEFORCES_HISTORY_RUN": {
      if (!contentSender(sender)) throw new Error("Invalid sender.");
      const url = new URL(sender.url);
      const match = url.hostname === "codeforces.com" && url.pathname.match(/^\/submissions\/([A-Za-z0-9_.-]+)(?:\/page\/(\d+))?\/?$/);
      const current = await session();
      if (!match || !current || match[1].toLowerCase() !== String(message.username).toLowerCase())
        throw new Error("Sign in to CodeOrbit and open your own Codeforces submissions.");
      const key = "codeforces-history-run:" + sender.tab.id;
      let run = (await chrome.storage.session.get(key))[key];
      if (message.action === "start") {
        run = {username:match[1],userId:current.user.id,expected:1,imported:0,duplicates:0,skipped:0,started:Date.now()};
        await chrome.storage.session.set({[key]:run});
        return {run};
      }
      if (!run || run.userId !== current.user.id || run.username.toLowerCase() !== match[1].toLowerCase()
          || Date.now() - run.started > 30 * 60 * 1000) {
        await chrome.storage.session.remove(key);
        return {run:null};
      }
      if (message.action === "get") return {run};
      if (message.action === "stop") { await chrome.storage.session.remove(key); return {}; }
      const page = Number(match[2] || 1);
      if (message.action !== "advance" || page !== run.expected || !Number.isSafeInteger(message.imported)
          || !Number.isSafeInteger(message.duplicates) || !Number.isSafeInteger(message.skipped)
          || [message.imported,message.duplicates,message.skipped].some(n => n < 0 || n > 500)
          || (message.next !== null && message.next !== page + 1)) throw new Error("Invalid history progress.");
      run.imported += message.imported; run.duplicates += message.duplicates; run.skipped += message.skipped;
      if (message.next === null) { await chrome.storage.session.remove(key); return {run,complete:true}; }
      if (message.next > 200) { await chrome.storage.session.remove(key); throw new Error("Stopped at the 200 page limit."); }
      run.expected = message.next;
      await chrome.storage.session.set({[key]:run});
      return {run};
    }
    case "CLAIM": {
      if (!contentSender(sender)) throw new Error("Invalid sender.");
      const own=await session();
      if (!own) throw new Error("Sign in to CodeOrbit in the extension.");
      const host=new URL(sender.url).hostname;
      const expected={"codeforces.com":"CODEFORCES","leetcode.com":"LEETCODE","www.geeksforgeeks.org":"GFG","www.hackerrank.com":"HACKERRANK","www.codechef.com":"CODECHEF"}[host];
      if (message.submission?.platform!==expected || message.submission?.status!=="ACCEPTED") throw new Error("Invalid submission.");
      let submission=message.submission;
      if (!submission.externalSubmissionId) {
        submission={...submission,externalSubmissionId:await buildSubmissionId(submission.platform,submission.platformProblemId,submission.sourceCode,Date.now())};
      }
      const key=own.user.id+":"+submission.platform+":"+submission.externalSubmissionId;
      if (!handled.claim(key)) return {duplicate:true};
      await chrome.storage.session.set({[claimKey(key)]:{tabId:sender.tab.id,userId:own.user.id,submission}});
      const settings=await chrome.storage.local.get("askBeforePushing");
      return {submission,key,ask:settings.askBeforePushing!==false};
    }
    case "RELEASE":
      if (!contentSender(sender)) throw new Error("Invalid sender.");
      const claim=(await chrome.storage.session.get(claimKey(message.key)))[claimKey(message.key)];
      if (claim?.tabId===sender.tab.id) { await chrome.storage.session.remove(claimKey(message.key)); handled.release(message.key); }
      return {};
    case "SUBMIT": {
      if (!contentSender(sender)) throw new Error("Invalid sender.");
      const claim=(await chrome.storage.session.get(claimKey(message.key)))[claimKey(message.key)];
      const current=await session();
      if (!claim || claim.tabId!==sender.tab.id || claim.userId!==current?.user.id) throw new Error("The submission session has expired.");
      const base=claim.submission;
      const submission={...base,approachNote:message.submission.approachNote || null,
        skipAutoSync:message.submission.skipAutoSync===true, conflictAction:message.submission.conflictAction || null};
      await chrome.storage.local.set({lastSubmission:submission,activity:{
        platform:submission.platform,title:submission.title,language:submission.language,status:submission.status
      },lastResult:null});
      const data=await tokenCall(token=>postSubmission(token,submission));
      const result=resultMessage(data.sync);
      await persistResult(submission,{...result,submissionId:data.submission.id,duplicate:data.duplicate});
      if (result.kind!=="conflict") await chrome.storage.session.remove(claimKey(message.key));
      return {result,submissionId:data.submission.id,duplicate:data.duplicate};
    }
    case "RETRY": {
      const stored=await chrome.storage.local.get(["lastSubmission","lastResult"]);
      if (!stored.lastSubmission) throw new Error("No submission is available to retry.");
      if (contentSender(sender) && (!message.expected || message.expected.platform !== stored.lastSubmission.platform
          || message.expected.externalSubmissionId !== stored.lastSubmission.externalSubmissionId))
        throw new Error("A newer submission replaced this retry. Open CodeOrbit to review it.");
      const id=stored.lastResult?.submissionId;
      let result;
      if (id) result=resultMessage(await tokenCall(token=>request("/github/sync/"+id,{method:"POST",token,body:{}})));
      else {
        const data=await tokenCall(token=>postSubmission(token,stored.lastSubmission));
        const sync=data.sync || (contentSender(sender) && stored.lastSubmission.skipAutoSync ? null : await tokenCall(token=>request("/github/sync/"+data.submission.id,{method:"POST",token,body:{}})));
        result={...resultMessage(sync),submissionId:data.submission.id};
      }
      await chrome.storage.local.set({lastResult:{...stored.lastResult,...result}});
      return result;
    }
    case "RESOLVE_CONFLICT": {
      if (contentSender(sender)) throw new Error("Invalid request.");
      const stored=await chrome.storage.local.get("lastResult");
      const id=stored.lastResult?.submissionId;
      if (!id || !["KEEP_BOTH","REPLACE","SKIP"].includes(message.action)) throw new Error("No conflict is available.");
      const result=resultMessage(await tokenCall(token=>request("/github/sync/"+id,{method:"POST",token,body:{conflictAction:message.action}})));
      await chrome.storage.local.set({lastResult:{...stored.lastResult,...result}});
      return result;
    }
    case "OPEN_DASHBOARD":
      if (contentSender(sender)) throw new Error("Invalid request.");
      await chrome.tabs.create({url:DASHBOARD_URL+(message.path==="/github"?"/github":message.path==="/settings"?"/settings":"/dashboard")});return {};
    default: throw new Error("Unknown request.");
  }
}
chrome.runtime.onMessage.addListener((message,sender,sendResponse)=>{
  dispatch(message,sender).then(value=>sendResponse({ok:true,...value}))
    .catch(error=>sendResponse({ok:false,error:error.message || "CodeOrbit request failed."}));
  return true;
});
