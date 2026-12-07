(() => {
  const path = location.pathname.match(/^\/submissions\/([A-Za-z0-9_.-]+)(?:\/page\/(\d+))?\/?$/);
  const signed = document.querySelector('#header a[href^="/profile/"]')?.getAttribute('href')?.match(/^\/profile\/([^/]+)\/?$/)?.[1];
  if (!path || !signed || path[1].toLowerCase() !== signed.toLowerCase()) return;
  const username = path[1];
  const table = document.querySelector('tr[data-submission-id]')?.closest('table');
  if (!table) return;
  const area = document.createElement('div');
  area.style.cssText = 'padding:12px;margin:12px 0;border:1px solid #aaa;background:#fff;color:#222';
  const button = document.createElement('button');
  button.type = 'button'; button.textContent = 'Import this page into CodeOrbit';
  const allButton = document.createElement('button');
  allButton.type = 'button'; allButton.textContent = 'Import all history pages'; allButton.style.marginLeft = '10px';
  const stopButton = document.createElement('button');
  stopButton.type = 'button'; stopButton.textContent = 'Stop import'; stopButton.style.marginLeft = '10px'; stopButton.hidden = true;
  const status = document.createElement('span'); status.style.marginLeft = '10px'; status.setAttribute('role','status');
  area.append(button, allButton, stopButton, status); table.before(area);
  const verdicts = {OK:'ACCEPTED', WRONG_ANSWER:'WRONG_ANSWER', TIME_LIMIT_EXCEEDED:'TIME_LIMIT', RUNTIME_ERROR:'RUNTIME_ERROR', COMPILATION_ERROR:'COMPILE_ERROR'};
  function dateOf(cell) {
    const raw = cell?.textContent?.replace(/\s+/g,' ').trim() || '';
    const m = raw.match(/^([A-Za-z]{3})\/(\d{1,2})\/(\d{4})\s+(\d{1,2}):(\d{2})\s*UTC([+-]\d+(?:\.\d+)?)$/i);
    if (!m) throw new Error('Could not read a submission date. No later pages were imported.');
    const month = ['Jan','Feb','Mar','Apr','May','Jun','Jul','Aug','Sep','Oct','Nov','Dec'].findIndex(x => x.toLowerCase() === m[1].toLowerCase());
    if (month < 0 || Math.abs(Number(m[6])) > 14 || +m[4] > 23 || +m[5] > 59) throw new Error('Invalid submission date.');
    const local = new Date(Date.UTC(+m[3],month,+m[2],+m[4],+m[5]));
    if (local.getUTCFullYear() !== +m[3] || local.getUTCMonth() !== month || local.getUTCDate() !== +m[2])
      throw new Error('Invalid submission date.');
    return new Date(local.getTime() - Number(m[6])*3600000).toISOString();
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
  const pageNumber = Number(path[2] || 1);
  let cancelled = false;
  function checkCancelled() { if (cancelled) throw new Error('Stopped by user.'); }
  const runMessage = (action, extra = {}) => chrome.runtime.sendMessage({type:'CODEFORCES_HISTORY_RUN',username,action,...extra});
  function nextPage() {
    return [...document.querySelectorAll('a[href]')].some(a => {
      const match = a.getAttribute('href')?.match(/^\/submissions\/([A-Za-z0-9_.-]+)\/page\/(\d+)\/?$/);
      return match && match[1].toLowerCase() === username.toLowerCase() && Number(match[2]) === pageNumber + 1;
    }) ? pageNumber + 1 : null;
  }
  function navigate(page) { location.assign('/submissions/' + encodeURIComponent(username) + '/page/' + page); }
  async function savePage(check = () => {}, onProgress = () => {}) {
    const data = readPage(document);
    let imported = 0, duplicates = 0;
    for (let i=0; i<data.entries.length; i+=50) {
      check();
      const result = await chrome.runtime.sendMessage({type:'CODEFORCES_HISTORY_BATCH',username,submissions:data.entries.slice(i,i+50)});
      if (!result?.ok) throw new Error(result?.error || 'CodeOrbit could not save this batch.');
      imported += result.imported; duplicates += result.duplicates;
      onProgress({imported,duplicates,skipped:data.skipped});
      check();
    }
    return {imported,duplicates,skipped:data.skipped};
  }
  async function runPage(run) {
    if (run.expected !== pageNumber) {
      status.textContent = 'Import stopped because the page changed. Start again when ready.';
      await runMessage('stop'); return;
    }
    button.disabled = allButton.disabled = true; stopButton.hidden = false;
    status.textContent = `Importing page ${pageNumber}…`;
    try {
      // Codeforces converts timestamps after the page appears; never invent a date.
      for (let attempt=0; attempt<100; attempt++) {
        checkCancelled();
        const first = document.querySelector('tr[data-submission-id] td:nth-child(2)');
        if (first?.textContent?.includes('UTC')) break;
        await new Promise(resolve => setTimeout(resolve, 100));
      }
      const counts = await savePage(checkCancelled);
      checkCancelled();
      const next = nextPage();
      const result = await runMessage('advance',{...counts,next});
      checkCancelled();
      if (!result?.ok || !result.run) throw new Error(result?.error || 'The import session ended.');
      if (result.complete) {
        const r=result.run;
        status.textContent = `Finished: ${r.imported} imported, ${r.duplicates} already saved, ${r.skipped} skipped. No source code was imported.`;
      } else {
        status.textContent = `Page ${pageNumber} saved. Loading page ${next}…`;
        navigate(next); return;
      }
    } catch (error) {
      await runMessage('stop').catch(()=>{});
      status.textContent = `Import stopped: ${error.message} Previously saved submissions remain available.`;
    } finally { button.disabled = allButton.disabled = false; stopButton.hidden = true; }
  }
  allButton.addEventListener('click', async () => {
    cancelled = false;
    button.disabled = allButton.disabled = true;
    try {
      const result = await runMessage('start');
      if (!result?.ok || !result.run) throw new Error(result?.error || 'Could not start the import.');
      if (pageNumber !== 1 || location.search) { navigate(1); return; }
      await runPage(result.run);
    } catch (error) { status.textContent = error.message; button.disabled = allButton.disabled = false; }
  });
  stopButton.addEventListener('click', async () => {
    cancelled = true;
    stopButton.hidden = true;
    status.textContent = 'Import stopped. Previously saved submissions remain available.';
    await runMessage('stop');
  });
  button.addEventListener('click', async () => {
    button.disabled = allButton.disabled = true;
    let imported=0, duplicates=0, skipped=0;
    try {
      status.textContent = 'Reading this page…';
      ({imported,duplicates,skipped} = await savePage(undefined, counts => { ({imported,duplicates,skipped} = counts); }));
      status.textContent = `This page: ${imported} imported, ${duplicates} already saved, ${skipped} skipped. No source code was imported.`;
    } catch (error) {
      status.textContent = `Stopped after ${imported} imported and ${duplicates} already saved: ${error.message}`;
    } finally { button.disabled = allButton.disabled = false; }
  });
  runMessage('get').then(result => { if (result?.ok && result.run) runPage(result.run); }).catch(()=>{});
})();
