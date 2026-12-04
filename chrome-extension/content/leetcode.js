(() => {
  // The standalone submission detail page exposes the author as a profile link.
  let queued = false, lastUrl = "";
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
    const match = location.pathname.match(/^\/submissions\/detail\/(\d+)\/?$/);
    if (!match || lastUrl === location.href) return;
    const result = document.querySelector("[data-e2e-locator='submission-result']");
    if (!result || !/^accepted$/i.test(result.textContent.trim())) return;
    const owner = signedInHandle();
    const author = profileHandle(document.querySelector('main a[href^="/u/"], #main-content a[href^="/u/"]')?.href);
    if (!owner || !author || owner !== author) return;
    const problem = document.querySelector('h3 a[href^="/problems/"]');
    const problemUrl = problem && new URL(problem.href, location.href);
    const slug = problemUrl?.origin === location.origin && problemUrl.pathname.match(/^\/problems\/([^/]+)\/?$/)?.[1];
    const source = document.querySelector('main pre code[class*="language-"], #main-content pre code[class*="language-"]');
    const language = source?.className?.match(/(?:^|\s)language-([^\s]+)/)?.[1];
    const title = problem?.textContent.trim();
    if (!slug || !title || !language || !source?.textContent.trim()) return;
    // LeetCode renders the submission timestamp in the browser's local time.
    const timestamp = Array.from(document.querySelectorAll('main span, #main-content span'))
      .map(node => node.textContent.trim())
      .find(text => /^submitted at\s+[A-Za-z]{3} \d{1,2}, \d{4} \d{2}:\d{2}$/.test(text));
    const parsed = timestamp && new Date(timestamp.replace(/^submitted at\s+/, ''));
    if (!parsed || Number.isNaN(parsed.getTime())) {
      console.info('[CodeOrbit] submission time unavailable; capture skipped');
      return;
    }
    // The syntax highlighter inserts visible line-number spans into textContent.
    const cleaned = source.cloneNode(true);
    cleaned.querySelectorAll('.react-syntax-highlighter-line-number').forEach(node => node.remove());
    const sourceCode = cleaned.textContent;
    if (!sourceCode?.trim()) return;
    lastUrl = location.href;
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
