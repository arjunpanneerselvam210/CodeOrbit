(() => {
  window.addEventListener('message',event=>{
    if(event.source!==window||event.origin!==location.origin)return;
    if(event.data?.type==='CODEORBIT_HACKERRANK_ERROR'){codeOrbitUI.toast('Could not read your code. The submission was not pushed.');return;}
    if(event.data?.type!=='CODEORBIT_HACKERRANK_ACCEPTED')return;
    const value=event.data.submission,id=location.pathname.match(/^\/challenges\/([^/]+)\/(?:problem)?\/?$/)?.[1];
    if(!value||!id||value.id!==id||value.problemUrl!==location.origin+'/challenges/'+id+'/problem'||!value.language||!value.title)return;
    // The result screen lacks a stable exposed ID at capture time; the
    // background derives one from platform, problem, source hash and minute.
    const submission={platform:'HACKERRANK',platformProblemId:id,title:value.title,problemUrl:value.problemUrl,language:codeOrbitUI.language(value.language),status:'ACCEPTED',sourceCode:value.sourceCode,submittedAt:value.submittedAt};
    if (value.sourceCode?.trim()) codeOrbitUI.capture(submission);
    else codeOrbitUI.captureWithPastedSource(submission);
  });
})();
