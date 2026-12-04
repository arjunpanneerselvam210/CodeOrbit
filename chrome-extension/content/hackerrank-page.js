(() => {
  // Monaco renders only visible lines. Capture the complete model, or stop.
  const SELECTORS={submit:'button.hr-monaco-submit',editor:'.monaco-editor[data-uri]',language:'#select-language-input',success:'.congrats-text'};
  let pending=null;
  // Observe only this challenge's submission POST. Do not log or transmit its
  // body; it is used solely to recover the editor source when Monaco is private.
  function rememberSource(url,method,body) {
    if(!pending || String(method).toUpperCase()!=='POST') return;
    let path; try {const u=new URL(url,location.href);if(u.origin!==location.origin)return;path=u.pathname;}catch{return;}
    if(!path.includes('/challenges/'+pending.id+'/') || !/submission/i.test(path))return;
    let data;try{data=typeof body==='string'?JSON.parse(body):body;}catch{try{data=Object.fromEntries(new URLSearchParams(body));}catch{return;}}
    const source=data?.source ?? data?.code ?? data?.source_code;
    if(typeof source==='string' && source.trim())pending.sourceCode=source;
  }
  const originalFetch=window.fetch;
  if(originalFetch) window.fetch=function(input,init){try{rememberSource(typeof input==='string'?input:input.url,init?.method||input?.method||'GET',init?.body);}catch{}return originalFetch.apply(this,arguments)};
  const originalOpen=XMLHttpRequest.prototype.open,originalSend=XMLHttpRequest.prototype.send;
  XMLHttpRequest.prototype.open=function(method,url){this.codeorbitRequest={method,url};return originalOpen.apply(this,arguments)};
  XMLHttpRequest.prototype.send=function(body){try{rememberSource(this.codeorbitRequest?.url,this.codeorbitRequest?.method,body);}catch{}return originalSend.apply(this,arguments)};
  document.addEventListener('click',event=>{
    const button=event.target.closest?.(SELECTORS.submit);
    if(!button || button.disabled)return;
    const id=location.pathname.match(/^\/challenges\/([^/]+)\/(?:problem)?\/?$/)?.[1];
    const title=document.title.split(' | ')[0].trim();
    const langContainer=document.querySelector(SELECTORS.language)?.closest('[class*="-container"]');
    const language=langContainer?.querySelector('[class*="-singleValue"], [class*="-control"] > div > div:first-child')?.textContent.trim();
    let sourceCode;
    try {const uri=document.querySelector(SELECTORS.editor)?.getAttribute('data-uri');sourceCode=window.monaco?.editor?.getModels()?.find(model=>model.uri.toString()===uri)?.getValue();}catch{}
    if(!id||!title||!language){
      window.postMessage({type:'CODEORBIT_HACKERRANK_ERROR'},location.origin);pending=null;return;
    }
    const oldSuccess=!!document.querySelector(SELECTORS.success);
    pending={id,title,language,sourceCode,problemUrl:location.origin+'/challenges/'+id+'/problem',submittedAt:new Date().toISOString(),sawPending:false,oldResultCleared:!oldSuccess};
  },true);
  new MutationObserver(()=>{
    if(!pending)return;
    if(document.querySelector(SELECTORS.submit)?.disabled)pending.sawPending=true;
    if(!pending.sawPending)return;
    const success=document.querySelector(SELECTORS.success);
    if(!success)pending.oldResultCleared=true;
    if(pending.oldResultCleared && /^You solved this challenge\./i.test(success?.textContent.trim()||'')){
      const submission=pending;pending=null;
      if(!submission.sourceCode?.trim()){window.postMessage({type:'CODEORBIT_HACKERRANK_ERROR'},location.origin);return;}
      window.postMessage({type:'CODEORBIT_HACKERRANK_ACCEPTED',submission},location.origin);
    }
  }).observe(document.documentElement,{childList:true,subtree:true,characterData:true,attributes:true,attributeFilter:['disabled']});
})();
