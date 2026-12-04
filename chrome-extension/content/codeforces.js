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
  let queued=false, lastUrl="";
  function find(selector,name) {
    const node=document.querySelector(selector);
    if (!node) console.info("[CodeOrbit] could not find "+name);
    return node;
  }
  function scan() {
    const match=location.pathname.match(SELECTORS.detailUrl);
    if (!match || lastUrl===location.href) return;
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
    lastUrl=location.href;
    const lines=source.querySelectorAll?.("ol.linenums > li");
    const sourceCode=lines?.length ? Array.from(lines, line=>line.textContent).join("\n") : source.textContent;
    codeOrbitUI.capture({platform:"CODEFORCES",platformProblemId:(problemPath[1] || problemPath[3])+(problemPath[2] || problemPath[4]),title,
      problemUrl:new URL(problem.href,location.href).href,language:codeOrbitUI.language(language.textContent),status:"ACCEPTED",
      sourceCode,externalSubmissionId:submissionId});
  }
  const observer=new MutationObserver(()=>{
    if (queued) return;
    queued=true;setTimeout(()=>{queued=false;try{scan();}catch{console.info("[CodeOrbit] could not read submission");}},400);
  });
  observer.observe(document.documentElement,{childList:true,subtree:true,characterData:true});
  try {scan();}catch{console.info("[CodeOrbit] could not read submission");}
})();
