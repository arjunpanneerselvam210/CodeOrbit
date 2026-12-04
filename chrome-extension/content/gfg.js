(() => {
  document.documentElement.dataset.codeorbitGfgContent = 'ready';
  window.addEventListener('message', event => {
    if (event.source !== window || event.origin !== location.origin) return;
    if (event.data?.type === 'CODEORBIT_GFG_ERROR') { codeOrbitUI.toast('Could not read your code. The submission was not pushed.'); return; }
    if (event.data?.type !== 'CODEORBIT_GFG_ACCEPTED') return;
    const value = event.data.submission;
    const slug = location.pathname.match(/^\/problems\/([^/]+)\/\d+\/?$/)?.[1];
    if (!value || !slug || value.slug !== slug || value.problemUrl !== location.origin+location.pathname || !value.sourceCode?.trim() || !value.language || !value.title) return;
    // With no ID on the result screen, the background derives a code-and-minute ID.
    document.documentElement.dataset.codeorbitGfgContent = 'capturing';
    codeOrbitUI.capture({platform:'GFG',platformProblemId:slug,title:value.title,problemUrl:value.problemUrl,
      language:codeOrbitUI.language(value.language),status:'ACCEPTED',sourceCode:value.sourceCode,submittedAt:value.submittedAt});
  });
})();
