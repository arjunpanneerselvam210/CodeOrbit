(() => {
  const path = location.pathname.match(/^\/submissions\/([A-Za-z0-9_.-]+)(?:\/page\/\d+)?\/?$/);
  const signed = document.querySelector('#header a[href^="/profile/"]')?.getAttribute('href')?.match(/^\/profile\/([^/]+)\/?$/)?.[1];
  if (!path || !signed || path[1].toLowerCase() !== signed.toLowerCase()) return;
  const username = path[1];
  const table = document.querySelector('tr[data-submission-id]')?.closest('table');
  if (!table) return;
  const area = document.createElement('div');
  area.style.cssText = 'padding:12px;margin:12px 0;border:1px solid #aaa;background:#fff;color:#222';
  const button = document.createElement('button');
  button.type = 'button'; button.textContent = 'Import this page into CodeOrbit';
  const status = document.createElement('span'); status.style.marginLeft = '10px'; status.setAttribute('role','status');
  area.append(button, status); table.before(area);
  const verdicts = {OK:'ACCEPTED', WRONG_ANSWER:'WRONG_ANSWER', TIME_LIMIT_EXCEEDED:'TIME_LIMIT', RUNTIME_ERROR:'RUNTIME_ERROR', COMPILATION_ERROR:'COMPILE_ERROR'};
  function dateOf(cell) {
    const raw = cell?.textContent?.replace(/\s+/g,' ').trim() || '';
    const m = raw.match(/^([A-Za-z]{3})\/(\d{1,2})\/(\d{4})\s+(\d{1,2}):(\d{2})\s*UTC([+-]\d+(?:\.\d+)?)$/i);
    if (!m) throw new Error('Could not read a submission date. No later pages were imported.');
    const month = ['Jan','Feb','Mar','Apr','May','Jun','Jul','Aug','Sep','Oct','Nov','Dec'].findIndex(x => x.toLowerCase() === m[1].toLowerCase());
    if (month < 0 || Math.abs(Number(m[6])) > 14) throw new Error('Invalid submission date.');
    return new Date(Date.UTC(+m[3],month,+m[2],+m[4],+m[5]) - Number(m[6])*3600000).toISOString();
  }
  function readPage(doc) {
    const rows = [...doc.querySelectorAll('tr[data-submission-id]')];
    if (!rows.length) throw new Error('Codeforces returned an empty or unrecognized history page.');
    let skipped = 0;
    const entries = [];
    for (const row of rows) {
      const cells = row.querySelectorAll('td');
      const code = row.querySelector('[submissionverdict]')?.getAttribute('submissionverdict');
      if (!code || code === 'TESTING') { skipped++; continue; }
      const a = cells[3]?.querySelector('a[href]');
      const match = a?.getAttribute('href')?.match(/^\/(contest|gym)\/(\d+)\/problem\/([A-Za-z0-9]+)\/?$/);
      const id = row.getAttribute('data-submission-id');
      const author = cells[2]?.querySelector('a[href^="/profile/"]')?.getAttribute('href')?.split('/')[2];
      if (!match || !/^\d+$/.test(id || '') || author?.toLowerCase() !== username.toLowerCase()) { skipped++; continue; }
      const title = a.textContent.trim(), language = cells[4]?.textContent.trim();
      if (!title || !language) { skipped++; continue; }
      entries.push({platform:'CODEFORCES',platformProblemId:match[2]+match[3],title,problemUrl:'https://codeforces.com'+a.getAttribute('href'),
        language,status:verdicts[code] || 'OTHER',externalSubmissionId:id,submittedAt:dateOf(cells[1])});
    }
    return {entries,skipped};
  }
  button.addEventListener('click', async () => {
    button.disabled = true;
    let imported=0, duplicates=0, skipped=0;
    try {
      status.textContent = 'Reading this page…';
      const data = readPage(document); skipped += data.skipped;
      for (let i=0; i<data.entries.length; i+=50) {
        const result = await chrome.runtime.sendMessage({type:'CODEFORCES_HISTORY_BATCH',username,submissions:data.entries.slice(i,i+50)});
        if (!result?.ok) throw new Error(result?.error || 'CodeOrbit could not save this batch.');
        imported += result.imported; duplicates += result.duplicates;
      }
      status.textContent = `This page: ${imported} imported, ${duplicates} already saved, ${skipped} skipped. No source code was imported.`;
    } catch (error) {
      status.textContent = `Stopped after ${imported} imported and ${duplicates} already saved: ${error.message}`;
    } finally { button.disabled = false; }
  });
})();
