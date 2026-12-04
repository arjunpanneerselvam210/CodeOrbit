(() => {
  let lastValue;
  function scan() {
    const match = location.pathname.match(/^\/profile\/([A-Za-z0-9_.-]+)\/?$/);
    const login = document.querySelector('#header a[href^="/profile/"]');
    const signed = login?.getAttribute('href')?.match(/^\/profile\/([^/]+)\/?$/)?.[1];
    if (!match || !signed || match[1].toLowerCase() !== signed.toLowerCase()) return;
    const counter = Array.from(document.querySelectorAll('._UserActivityFrame_counter'))
      .find(node => /^solved for all time$/i.test(node.querySelector('._UserActivityFrame_counterDescription')?.textContent.trim() || ''));
    const text = counter?.querySelector('._UserActivityFrame_counterValue')?.textContent.trim();
    const count = text?.match(/^([\d,]+)\s+problems?$/i);
    if (!count) return;
    const total = Number(count[1].replaceAll(',', ''));
    if (!Number.isSafeInteger(total) || total === lastValue) return;
    lastValue = total;
    chrome.runtime.sendMessage({type:'CODEFORCES_PROFILE_COUNT',username:match[1],total})
      .then(result => { if (!result?.ok) lastValue = undefined; })
      .catch(() => { lastValue = undefined; });
  }
  let queued = false;
  new MutationObserver(() => {
    if (queued) return;
    queued = true;
    setTimeout(() => { queued = false; scan(); }, 500);
  }).observe(document.documentElement,{childList:true,subtree:true,characterData:true});
  scan();
})();
