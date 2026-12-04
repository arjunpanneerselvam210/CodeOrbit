(() => {
  // CodeChef's Ace editor virtualizes displayed lines; use its full editor model.
  const SELECTORS = { submit:'#submit_btn', editor:'#submit-ide-v2', language:'#language-select', result:'[class*="_status__container_"], tr' };
  let pending = null;
  document.addEventListener('click', event => {
    const button = event.target.closest?.(SELECTORS.submit);
    if (!button || button.disabled) return;
    const id = location.pathname.match(/\/problems\/([A-Za-z0-9_-]+)\/?$/)?.[1];
    const title = document.title.split(' Practice Problem')[0].trim();
    const language = document.querySelector(SELECTORS.language)?.textContent.trim();
    let sourceCode;
    try {const editor=document.querySelector(SELECTORS.editor);sourceCode=(editor?.env?.editor || window.ace?.edit(editor))?.getValue();} catch {}
    if (!id || !title || !language || !sourceCode?.trim()) {
      window.postMessage({type:'CODEORBIT_CODECHEF_ERROR'}, location.origin); pending=null; return;
    }
    const oldResult = [...document.querySelectorAll(SELECTORS.result)].some(e=>/^total score\s*=\s*100%$/i.test(e.textContent.trim()));
    pending={id,title,language,sourceCode,problemUrl:location.origin+location.pathname,submittedAt:new Date().toISOString(),sawPending:false,oldResultCleared:!oldResult};
  }, true);
  new MutationObserver(() => {
    if (!pending) return;
    // A disabled Submit marks the judging of this specific submission, so an
    // earlier success message cannot trigger a second capture.
    if (document.querySelector(SELECTORS.submit)?.disabled) pending.sawPending=true;
    if (!pending.sawPending) return;
    const results=[...document.querySelectorAll(SELECTORS.result)].map(e=>e.textContent.trim());
    if (!results.some(t=>/^total score\s*=\s*100%$/i.test(t))) pending.oldResultCleared=true;
    if (!pending.oldResultCleared) return;
    if (results.some(t=>/^total score\s*=\s*100%$/i.test(t))) {
      const submission=pending;pending=null;
      window.postMessage({type:'CODEORBIT_CODECHEF_ACCEPTED',submission}, location.origin);
    } else if (results.some(t=>/wrong answer|runtime error|compilation error|time limit/i.test(t))) pending=null;
  }).observe(document.documentElement,{childList:true,subtree:true,characterData:true,attributes:true,attributeFilter:['disabled']});
})();
