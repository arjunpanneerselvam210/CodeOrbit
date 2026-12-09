(() => {
  // The standalone submission detail page exposes the author as a profile link.
  let queued = false, lastUrl = "";
  const pendingKey = "codeorbit-leetcode-pending-submit";
  document.addEventListener("click", event => {
    const button = event.target.closest?.('button');
    if (!button || button.disabled) return;
    const label = (button.getAttribute('data-e2e-locator') || '').toLowerCase();
    if (label !== 'console-submit-button' && !/^submit$/i.test(button.textContent.trim())) return;
    const slug = location.pathname.match(/^\/problems\/([^/]+)\//)?.[1];
    if (slug) sessionStorage.setItem(pendingKey, JSON.stringify({slug, at: Date.now(), previousId: location.pathname.match(/\/submissions\/(\d+)\/?$/)?.[1] || null}));
  }, true);
  function profileHandle(href) {
    if (!href) return null;
    const url = new URL(href, location.href);
    return url.origin === location.origin ? url.pathname.match(/^\/u\/([^/]+)\/?$/)?.[1]?.toLowerCase() : null;
  }
  function signedInHandle() {
    const menu = document.querySelector('#web-user-dropdown-content a[href^="/u/"]');
    if (menu) return profileHandle(menu.href);
    // Custom LeetCode avatars contain the account name; generic avatars do not.
    const avatar = document.querySelector('button[aria-label="User Menu"] img');
    if (!avatar?.src) return null;
    const url = new URL(avatar.src, location.href);
    if (url.hostname !== 'assets.leetcode.com') return null;
    return url.pathname.match(/^\/users\/([^/]+)\//)?.[1]?.toLowerCase() || null;
  }
  function scan() {
    const match = location.pathname.match(/^\/submissions\/detail\/(\d+)\/?$/)
      || location.pathname.match(/^\/problems\/[^/]+\/submissions\/(\d+)\/?$/);
    if (!match || lastUrl === location.href) return;
    const result = document.querySelector("[data-e2e-locator='submission-result']");
    if (!result || !/^accepted$/i.test(result.textContent.trim())) return;
    const inline = location.pathname.startsWith('/problems/');
    let detail = result;
    if (inline) {
      // The embedded result is separate from the problem description and the
      // editor. Require the author and source to be inside the same result.
      while (detail && !(detail.querySelector('a[href^="/u/"]') && detail.querySelector('pre code[class*="language-"]'))) detail = detail.parentElement;
      if (!detail || detail === document.body || detail === document.documentElement) return;
    }
    const owner = signedInHandle();
    const author = profileHandle((inline ? detail.querySelector('a[href^="/u/"]') : document.querySelector('main a[href^="/u/"], #main-content a[href^="/u/"]'))?.href);
    if (!owner || !author || owner !== author) return;
    const problem = document.querySelector(inline ? 'h1 a[href^="/problems/"]' : 'h3 a[href^="/problems/"]');
    const inlineSlug = inline && location.pathname.match(/^\/problems\/([a-z0-9-]+)\/submissions\/\d+\/?$/i)?.[1];
    const problemUrl = problem ? new URL(problem.href, location.href) : inlineSlug ? new URL('/problems/'+inlineSlug+'/',location.origin) : null;
    const slug = problemUrl?.origin === location.origin && problemUrl.pathname.match(/^\/problems\/([^/]+)\/?$/)?.[1];
    if (inline && !location.pathname.startsWith('/problems/'+slug+'/submissions/')) return;
    const source = inline ? detail.querySelector('pre code[class*="language-"]') : document.querySelector('main pre code[class*="language-"], #main-content pre code[class*="language-"]');
    const language = source?.className?.match(/(?:^|\s)language-([^\s]+)/)?.[1];
    const title = (problem?.textContent.trim() || (inlineSlug && document.title.replace(/\s*-\s*LeetCode\s*$/i, '').trim()) || '').replace(/^\d+\.\s*/, '');
    if (!slug || !title || !language || !source?.textContent.trim()) return;
    // LeetCode renders the submission timestamp in the browser's local time.
    const timestamp = Array.from(inline ? detail.querySelectorAll('span') : document.querySelectorAll('main span, #main-content span'))
      .map(node => node.textContent.trim())
      .find(text => /^submitted at\s+[A-Za-z]{3} \d{1,2}, \d{4} \d{2}:\d{2}$/.test(text));
    const parsed = timestamp && new Date(timestamp.replace(/^submitted at\s+/, ''));
    if (!parsed || Number.isNaN(parsed.getTime())) {
      console.info('[CodeOrbit] submission time unavailable; capture skipped');
      return;
    }
    // Only prompt for a submission made in this tab, never when browsing history.
    let pending;
    try { pending = JSON.parse(sessionStorage.getItem(pendingKey)); } catch { return; }
    if (!pending || pending.slug !== slug || pending.previousId === match[1] || Date.now() - pending.at > 20 * 60 * 1000 ||
        Date.now() < pending.at || parsed.getTime() < pending.at - 2 * 60 * 1000) return;
    // The syntax highlighter inserts visible line-number spans into textContent.
    const cleaned = source.cloneNode(true);
    cleaned.querySelectorAll('.react-syntax-highlighter-line-number').forEach(node => node.remove());
    const sourceCode = cleaned.textContent;
    if (!sourceCode?.trim()) return;
    lastUrl = location.href;
    sessionStorage.removeItem(pendingKey);
    codeOrbitUI.capture({platform:"LEETCODE",platformProblemId:slug,title,
      problemUrl:problemUrl.origin + problemUrl.pathname,language:codeOrbitUI.language(language),status:"ACCEPTED",
      sourceCode,submittedAt:parsed.toISOString(),externalSubmissionId:match[1]});
  }
  const observer = new MutationObserver(() => {
    if (queued) return;
    queued = true;
    setTimeout(() => {queued = false; try {scan();} catch {console.info("[CodeOrbit] could not read submission");}}, 400);
  });
  observer.observe(document.documentElement,{childList:true,subtree:true,characterData:true});
  try {scan();} catch {console.info("[CodeOrbit] could not read submission");}
})();
