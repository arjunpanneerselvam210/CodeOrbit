(() => {
  // Ace virtualizes displayed lines, so snapshot the complete editor model.
  const SELECTORS = {
    submit: 'button[class*="problems_submit_button"]', editor: '#ace-editor',
    language: '[class*="problems_language_dropdown"] [role="alert"]',
    results: '#problem_left_section h3',
  };
  document.documentElement.dataset.codeorbitGfgPage = 'ready';
  let pending = null;
  document.addEventListener('click', event => {
    const button = event.target.closest?.(SELECTORS.submit);
    if (!button || button.disabled || !/^submit$/i.test(button.textContent.trim())) return;
    document.documentElement.dataset.codeorbitGfgPage = 'submit';
    const slug = location.pathname.match(/^\/problems\/([^/]+)\/\d+\/?$/)?.[1];
    const title = document.title.split(' | ')[0]?.trim();
    const language = document.querySelector(SELECTORS.language)?.textContent.trim();
    let sourceCode;
    try {
      const element = document.querySelector(SELECTORS.editor);
      sourceCode = (element?.env?.editor || window.ace?.edit(element))?.getValue();
    } catch {}
    if (!slug || !title || !language || !sourceCode?.trim()) {
      document.documentElement.dataset.codeorbitGfgPage = 'missing-source';
      console.warn('[CodeOrbit] could not read complete submission');
      window.postMessage({type:'CODEORBIT_GFG_ERROR'}, location.origin);
      pending = null; return;
    }
    document.documentElement.dataset.codeorbitGfgPage = 'waiting';
    pending = {slug,title,language,sourceCode,problemUrl:location.origin+location.pathname,submittedAt:new Date().toISOString(),sawPending:false};
  }, true);
  new MutationObserver(() => {
    if (!pending) return;
    const headings = [...document.querySelectorAll(SELECTORS.results)].map(n => n.textContent.trim());
    if (headings.some(t => /^(queuing|running|compiling|evaluating)/i.test(t))) pending.sawPending = true;
    if (!pending.sawPending) return;
    if (headings.some(t => /^problem solved successfully$/i.test(t))) {
      document.documentElement.dataset.codeorbitGfgPage = 'accepted';
      const submission = pending; pending = null;
      window.postMessage({type:'CODEORBIT_GFG_ACCEPTED',submission}, location.origin);
    } else if (headings.some(t => /^(wrong answer|compilation error|runtime error|time limit exceeded)/i.test(t))) pending = null;
  }).observe(document.documentElement,{childList:true,subtree:true,characterData:true});
})();
