(() => {
  const SELECTORS = {
    detailUrl: /^\/(?:contest|gym|problemset)\/(?:submission\/(\d+)\/(\d+)|(\d+)\/submission\/(\d+))\/?$/,
    login: ".lang-chooser a[href^='/profile/']", // Signed-in handle in the page header.
    author: ".submission-info a[href^='/profile/']", // Submission author in its metadata.
    verdict: ".submissionVerdictWrapper, .verdict-accepted", // Final submission verdict.
    problem: ".submission-info a[href*='/problem/']", // Problem link and title.
    language: ".submission-info .programming-language", // Submitted language.
    code: "#program-source-text" // Source shown on the submission detail page.
  };
  let queued=false, lastUrl="", reading=false, statusErrorFor="";
  const pendingKey='codeorbit-codeforces-pending-submit';
  document.addEventListener('submit', event => {
    const form=event.target;
    const action=new URL(form?.getAttribute?.('action') || location.href,location.href);
    if (action.origin!==location.origin || !/\/(?:contest|gym|problemset)\/.*submit\/?$/i.test(action.pathname)) return;
    const contest=(action.pathname.match(/\/(?:contest|gym)\/(\d+)\//) || location.pathname.match(/\/(?:contest|gym)\/(\d+)\//))?.[1];
    const index=form.querySelector?.('[name="submittedProblemIndex"]')?.value || form.querySelector?.('[name="submittedProblemCode"]')?.value;
    const problem=contest&&index ? contest+index : (/^\d+[a-z][a-z0-9]*$/i.test(index || '') ? index : null);
    sessionStorage.setItem(pendingKey,JSON.stringify({at:Date.now(),problem}));
  },true);
  function submissionTime(cell) {
    const text=cell?.textContent?.replace(/\s+/g,' ').trim() || '';
    const match=text.match(/^([A-Za-z]{3})\/(\d{1,2})\/(\d{4})\s+(\d{1,2}):(\d{2})\s*UTC([+-]\d+(?:\.\d+)?)$/i);
    if (!match) return undefined;
    const month=['Jan','Feb','Mar','Apr','May','Jun','Jul','Aug','Sep','Oct','Nov','Dec'].findIndex(x=>x.toLowerCase()===match[1].toLowerCase());
    const offset=Number(match[6]);
    if (month<0 || Math.abs(offset)>14 || +match[4]>23 || +match[5]>59) return undefined;
    const local=new Date(Date.UTC(+match[3],month,+match[2],+match[4],+match[5]));
    if (local.getUTCFullYear()!==+match[3] || local.getUTCMonth()!==month || local.getUTCDate()!==+match[2]) return undefined;
    const date=new Date(local.getTime()-offset*3600000);
    return Number.isNaN(date.getTime()) ? undefined : date.toISOString();
  }
  function find(selector,name) {
    const node=document.querySelector(selector);
    if (!node) console.info("[CodeOrbit] could not find "+name);
    return node;
  }
  async function historyTime(owner, submissionId) {
    try {
      const url=new URL('/submissions/'+encodeURIComponent(owner),location.origin);
      const response=await fetch(url.href,{credentials:'same-origin'});
      if (!response.ok || new URL(response.url).origin!==location.origin) return undefined;
      const doc=new DOMParser().parseFromString(await response.text(),'text/html');
      const signed=doc.querySelector('#header a[href^="/profile/"]')?.getAttribute('href')?.match(/^\/profile\/([^/]+)\/?$/)?.[1];
      if (!signed || signed.toLowerCase()!==owner.toLowerCase()) return undefined;
      const row=doc.querySelector('tr[data-submission-id="'+submissionId+'"]');
      return submissionTime(row?.querySelectorAll('td')?.[1]);
    } catch { return undefined; }
  }
  async function apiTime(owner, submissionId) {
    try {
      // Most captures are recent; request older history only when needed. A
      // bounded second page lets users recover older code without importing or
      // automatically pushing their entire history.
      for (const [from,count] of [[1,100],[101,9900]]) {
        const url=new URL('/api/user.status',location.origin);
        url.searchParams.set('handle',owner); url.searchParams.set('from',String(from)); url.searchParams.set('count',String(count));
        const response=await fetch(url.href,{credentials:'same-origin'});
        if (!response.ok || new URL(response.url).origin!==location.origin) return undefined;
        const data=await response.json();
        if (data.status!=='OK' || !Array.isArray(data.result)) return undefined;
        const row=data.result.find(item=>String(item.id)===submissionId);
        if (row) {
          if (row.verdict!=='OK' || !row.author?.members?.some(member=>member.handle?.toLowerCase()===owner.toLowerCase())
              || !Number.isSafeInteger(row.creationTimeSeconds) || row.creationTimeSeconds<=0) return undefined;
          const date=new Date(row.creationTimeSeconds*1000);
          return Number.isNaN(date.getTime()) ? undefined : date.toISOString();
        }
        if (data.result.length<count) return undefined;
      }
      return undefined;
    } catch { return undefined; }
  }
  async function scanStatus() {
    if (reading || !/\/(?:status|my)\/?$/.test(location.pathname)) return;
    let pending;
    try { pending=JSON.parse(sessionStorage.getItem(pendingKey)); } catch { return; }
    if (!pending?.problem || Date.now()<pending.at || Date.now()-pending.at>20*60*1000) return;
    const login=document.querySelector("a[href$='/logout']")?.parentElement?.querySelector("a[href^='/profile/']") || document.querySelector(SELECTORS.login);
    const owner=login?.getAttribute('href')?.match(/^\/profile\/([^/]+)\/?$/i)?.[1];
    if (!owner) return;
    for (const row of document.querySelectorAll('tr[data-submission-id]')) {
      const cells=row.querySelectorAll('td');
      const author=row.querySelector("a[href^='/profile/']")?.getAttribute('href')?.match(/^\/profile\/([^/]+)\/?$/i)?.[1];
      const problem=row.querySelector("a[href*='/problem/']");
      const path=problem && new URL(problem.href,location.href).pathname.match(/\/(?:contest|gym|problemset)\/(?:problem\/(\d+)\/([A-Za-z0-9]+)|(\d+)\/problem\/([A-Za-z0-9]+))/);
      const id=path && (path[1] || path[3])+(path[2] || path[4]);
      const submittedAt=submissionTime(cells[1]);
      const verdict=row.querySelector('.verdict-accepted, .submissionVerdictWrapper');
      const sourceLink=row.querySelector("a[href*='/submission/']");
      const submissionId=row.getAttribute('data-submission-id');
      if (!id || id.toLowerCase()!==pending.problem.toLowerCase() || author?.toLowerCase()!==owner.toLowerCase() ||
          !submittedAt || new Date(submittedAt).getTime()<pending.at-60*1000) continue;
      // The newest matching row may still be judging or may have failed.
      // Never fall through to an older accepted submission in that case.
      if (!/^accepted$/i.test(verdict?.textContent.trim() || '') || !sourceLink || !submissionId) return;
      const sourceUrl=new URL(sourceLink.href,location.href);
      if (sourceUrl.origin!==location.origin) return;
      reading=true;
      try {
        const response=await fetch(sourceUrl.href,{credentials:'same-origin'});
        if (!response.ok || new URL(response.url).origin!==location.origin) throw new Error('Submission unavailable');
        const doc=new DOMParser().parseFromString(await response.text(),'text/html');
        const source=doc.querySelector(SELECTORS.code);
        if (!source?.textContent?.trim()) {
          throw new Error('Submission source unavailable');
        }
        const lines=source.querySelectorAll('ol.linenums > li');
        const sourceCode=lines.length ? Array.from(lines,line=>line.textContent).join('\n') : source.textContent;
        const title=(problem.getAttribute('title') || problem.textContent).trim().replace(/^[A-Za-z0-9]+\s*[-.]\s*/, '');
        const language=cells[4]?.textContent?.trim();
        if (!title || !language || sessionStorage.getItem(pendingKey)!==JSON.stringify(pending)) return;
        sessionStorage.removeItem(pendingKey);
        codeOrbitUI.capture({platform:'CODEFORCES',platformProblemId:id,title,problemUrl:problem.href,
          language:codeOrbitUI.language(language),status:'ACCEPTED',sourceCode,submittedAt,externalSubmissionId:submissionId});
      } catch {
        if (statusErrorFor!==submissionId) {
          statusErrorFor=submissionId;
          codeOrbitUI.toast('Could not read the accepted Codeforces solution. Open its submission page to try again.');
        }
      } finally { reading=false; }
      return;
    }
  }
  async function scan() {
    await scanStatus();
    const match=location.pathname.match(SELECTORS.detailUrl);
    if (!match || lastUrl===location.href || reading) return;
    const submissionId=match[2] || match[4];
    const row=document.querySelector("tr.highlighted-row");
    const cells=row?.querySelectorAll("td");
    if (cells && cells[0]?.textContent.trim() !== submissionId) return;
    const verdict=row?.querySelector(".verdict-accepted, .submissionVerdictWrapper") || find(SELECTORS.verdict,"verdict");
    if (!verdict || !/^accepted$/i.test(verdict.textContent.trim())) return;
    const login=document.querySelector("a[href$='/logout']")?.parentElement?.querySelector("a[href^='/profile/']") || find(SELECTORS.login,"signed-in account");
    const author=row?.querySelector("a[href^='/profile/']") || find(SELECTORS.author,"submission author");
    if (!login || !author || login.getAttribute("href").toLowerCase()!==author.getAttribute("href").toLowerCase()) return;
    const problem=row?.querySelector("a[href*='/problem/']") || find(SELECTORS.problem,"problem"),language=cells?.[3] || find(SELECTORS.language,"language"),source=find(SELECTORS.code,"source code");
    if (!source?.textContent?.trim()) {codeOrbitUI.toast("Could not read your code. The submission was not pushed.");return;}
    if (!problem || !language) return;
    const problemPath=new URL(problem.href,location.href).pathname.match(/\/(?:contest|gym|problemset)\/(?:problem\/(\d+)\/([A-Za-z0-9]+)|(\d+)\/problem\/([A-Za-z0-9]+))/);
    const title=(problem.getAttribute?.("title") || problem.textContent).trim().replace(/^[A-Za-z0-9]+\s*[-.]\s*/,"");
    if (!problemPath || !title || !language.textContent.trim()) {console.info("[CodeOrbit] could not find problem metadata");return;}
    reading=true;
    const pageUrl=location.href;
    const owner=login.getAttribute('href').match(/^\/profile\/([^/]+)\/?$/i)?.[1];
    const submittedAt=submissionTime(cells?.[1]) || (owner && (await apiTime(owner,submissionId) || await historyTime(owner,submissionId)));
    reading=false;
    if (location.href!==pageUrl) return;
    if (!submittedAt) { lastUrl=pageUrl; codeOrbitUI.toast('Could not verify the submission time from recent Codeforces history. The submission was not pushed.'); return; }
    let pending;
    try { pending=JSON.parse(sessionStorage.getItem(pendingKey)); } catch { return; }
    const problemId=(problemPath[1] || problemPath[3])+(problemPath[2] || problemPath[4]);
    if (!pending || (pending.problem && pending.problem.toLowerCase()!==problemId.toLowerCase()) ||
        Date.now()<pending.at || Date.now()-pending.at>20*60*1000 || new Date(submittedAt).getTime()<pending.at-2*60*1000) return;
    sessionStorage.removeItem(pendingKey);
    lastUrl=pageUrl;
    const lines=source.querySelectorAll?.("ol.linenums > li");
    const sourceCode=lines?.length ? Array.from(lines, line=>line.textContent).join("\n") : source.textContent;
    codeOrbitUI.capture({platform:"CODEFORCES",platformProblemId:(problemPath[1] || problemPath[3])+(problemPath[2] || problemPath[4]),title,
      problemUrl:new URL(problem.href,location.href).href,language:codeOrbitUI.language(language.textContent),status:"ACCEPTED",
      sourceCode,submittedAt,externalSubmissionId:submissionId});
  }
  const observer=new MutationObserver(()=>{
    if (queued) return;
    queued=true;setTimeout(()=>{queued=false;scan().catch(()=>console.info("[CodeOrbit] could not read submission"));},400);
  });
  observer.observe(document.documentElement,{childList:true,subtree:true,characterData:true});
  scan().catch(()=>console.info("[CodeOrbit] could not read submission"));
})();
