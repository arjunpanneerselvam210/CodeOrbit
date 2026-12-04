(() => {
  window.addEventListener('message', event => {
    if (event.source!==window || event.origin!==location.origin) return;
    if (event.data?.type==='CODEORBIT_CODECHEF_ERROR') {codeOrbitUI.toast('Could not read your code. The submission was not pushed.');return;}
    if (event.data?.type!=='CODEORBIT_CODECHEF_ACCEPTED') return;
    const value=event.data.submission;
    const id=location.pathname.match(/\/problems\/([A-Za-z0-9_-]+)\/?$/)?.[1];
    if (!value || !id || value.id!==id || value.problemUrl!==location.origin+location.pathname || !value.sourceCode?.trim() || !value.language || !value.title) return;
    // The result view does not expose the submission ID; background derives a
    // fallback from platform, problem, source hash and minute.
    codeOrbitUI.capture({platform:'CODECHEF',platformProblemId:id,title:value.title,problemUrl:value.problemUrl,
      language:codeOrbitUI.language(value.language),status:'ACCEPTED',sourceCode:value.sourceCode,submittedAt:value.submittedAt});
  });
})();
