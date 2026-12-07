import test from 'node:test';
import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';
import vm from 'node:vm';

test('signed-in Codeforces history imports gym submissions with correct UTC time and no source code',async()=>{
  let handlers={}, sent, status, buttons={};
  const anchor={textContent:'C - Print from N to 1',getAttribute:()=>'/gym/223339/problem/C'};
  const cells=[{}, {textContent:'Sep/17/2025 16:04UTC+5.5'}, {querySelector:()=>({getAttribute:()=>'/profile/sample'})},
    {querySelector:()=>anchor}, {textContent:'C++23'}];
  const row={querySelectorAll:()=>cells,querySelector:()=>({getAttribute:()=> 'OK'}),getAttribute:()=> '339060341'};
  const table={before(){}};
  const doc={documentElement:{},querySelector(s){if(s.startsWith('#header'))return {getAttribute:()=>'/profile/sample'}; return {closest:()=>table};},
    querySelectorAll(s){return s.startsWith('tr')?[row]:[];},
    createElement(tag){if(tag==='button')return {style:{},addEventListener(_,fn){handlers[this.textContent]=fn;buttons[this.textContent]=this;}};if(tag==='span')return status={style:{},setAttribute(){}};return {style:{},append(){}};}};
  const parsed={querySelector:()=>({getAttribute:()=>'/profile/sample'}),querySelectorAll(s){return s.startsWith('tr')?[row]:[];}};
  const context={document:doc,location:{pathname:'/submissions/sample'},URL,console,
    DOMParser:class{parseFromString(){return parsed;}},fetch:async()=>({ok:true,url:'https://codeforces.com/submissions/sample/page/1',text:async()=>''}),
    chrome:{runtime:{sendMessage:async message=>{if(message.type==='CODEFORCES_HISTORY_RUN')return {ok:true,run:null};sent=message;return {ok:true,imported:1,duplicates:0};}}}};
  vm.runInNewContext(await readFile(new URL('../content/codeforces-history.js',import.meta.url),'utf8'),context);
  const importing=handlers['Import this page into CodeOrbit']();
  assert.equal(buttons['Import all history pages'].disabled,true);
  await importing;
  assert.equal(buttons['Import all history pages'].disabled,false);
  assert.equal(sent.submissions[0].platformProblemId,'223339C');
  assert.equal(sent.submissions[0].submittedAt,'2025-09-17T10:34:00.000Z');
  assert.equal(sent.submissions[0].sourceCode,undefined);
  assert.match(status.textContent,/1 imported/);
  sent=undefined;
  cells[1].textContent='Feb/30/2026 16:04UTC+5.5';
  await handlers['Import this page into CodeOrbit']();
  assert.equal(sent,undefined);
  assert.match(status.textContent,/Invalid submission date/);
});

test('all-page import resumes on the next page and completes with cumulative results',async()=>{
  let run=null, navigated=null, messages=[];
  const code=await readFile(new URL('../content/codeforces-history.js',import.meta.url),'utf8');
  const sendMessage=async m=>{
    if(m.type==='CODEFORCES_HISTORY_BATCH'){messages.push(m);return {ok:true,imported:1,duplicates:0};}
    if(m.action==='get')return {ok:true,run};
    if(m.action==='start')return {ok:true,run:run={expected:1,imported:0,duplicates:0,skipped:0}};
    if(m.action==='stop'){run=null;return {ok:true};}
    if(m.action==='advance'){
      run={...run,imported:run.imported+m.imported,duplicates:run.duplicates+m.duplicates,skipped:run.skipped+m.skipped};
      if(m.next===null){const finished=run;run=null;return {ok:true,run:finished,complete:true};}
      run.expected=m.next;return {ok:true,run};
    }
  };
  function setup(page) {
    let handlers={}, status;
    const link={textContent:'A - Test',getAttribute:()=>'/gym/123456/problem/A'};
    const cells=[{}, {textContent:'Sep/17/2025 16:04UTC+5.5'}, {querySelector:()=>({getAttribute:()=>'/profile/sample'})}, {querySelector:()=>link}, {textContent:'C++'}];
    const row={querySelectorAll:()=>cells,querySelector:()=>({getAttribute:()=> 'OK'}),getAttribute:()=>String(100+page)};
    const doc={querySelector(s){if(s.startsWith('#header'))return {getAttribute:()=>'/profile/sample'};if(s.includes('td:nth-child'))return cells[1];return {closest:()=>({before(){}})};},
      querySelectorAll(s){if(s.startsWith('tr'))return [row];return page===1?[{getAttribute:()=>'/submissions/sample/page/2'}]:[];},
      createElement(tag){if(tag==='button')return {style:{},addEventListener(_,fn){handlers[this.textContent]=fn;}};if(tag==='span')return status={style:{},setAttribute(){}};return {style:{},append(){}};}};
    const location={pathname:page===1?'/submissions/sample':'/submissions/sample/page/2',search:'',assign(v){navigated=v;}};
    vm.runInNewContext(code,{document:doc,location,chrome:{runtime:{sendMessage}},setTimeout,console});
    return {handlers,status};
  }
  const first=setup(1);await first.handlers['Import all history pages']();
  assert.equal(navigated,'/submissions/sample/page/2');assert.equal(run.expected,2);
  const second=setup(2);await new Promise(resolve=>setImmediate(resolve));
  assert.match(second.status.textContent,/Finished: 2 imported/);assert.equal(run,null);assert.equal(messages.length,2);
});

test('stopping an import prevents subsequent batches and navigation',async()=>{
  const handlers={}; let release, batchCount=0, advanced=false, status;
  const link={textContent:'A - Test',getAttribute:()=>'/gym/123456/problem/A'};
  const cells=[{}, {textContent:'Sep/17/2025 16:04UTC+5.5'}, {querySelector:()=>({getAttribute:()=>'/profile/sample'})}, {querySelector:()=>link}, {textContent:'C++'}];
  const rows=Array.from({length:51},(_,i)=>({querySelectorAll:()=>cells,querySelector:()=>({getAttribute:()=> 'OK'}),getAttribute:()=>String(i+1)}));
  const doc={querySelector(s){if(s.startsWith('#header'))return {getAttribute:()=>'/profile/sample'};if(s.includes('td:nth-child'))return cells[1];return {closest:()=>({before(){}})};},
    querySelectorAll(s){return s.startsWith('tr')?rows:[];},
    createElement(tag){if(tag==='button')return {style:{},addEventListener(_,fn){handlers[this.textContent]=fn;}};if(tag==='span')return status={style:{},setAttribute(){}};return {style:{},append(){}};}};
  const sendMessage=async m=>{
    if(m.type==='CODEFORCES_HISTORY_BATCH'){batchCount++;return await new Promise(resolve=>{release=resolve;});}
    if(m.action==='start')return {ok:true,run:{expected:1}};
    if(m.action==='advance')advanced=true;
    return {ok:true,run:null};
  };
  vm.runInNewContext(await readFile(new URL('../content/codeforces-history.js',import.meta.url),'utf8'),{document:doc,location:{pathname:'/submissions/sample',search:'',assign(){throw new Error('unexpected navigation');}},chrome:{runtime:{sendMessage}},setTimeout,console});
  const importing=handlers['Import all history pages']();
  await new Promise(resolve=>setImmediate(resolve));
  await handlers['Stop import']();
  release({ok:true,imported:50,duplicates:0});
  await importing;
  assert.equal(batchCount,1);assert.equal(advanced,false);
  assert.match(status.textContent,/Stopped by user/);
});

test('single-page import reports saved batches if a later batch fails',async()=>{
  const handlers={}; let batches=0, status;
  const link={textContent:'A - Test',getAttribute:()=>'/gym/123456/problem/A'};
  const cells=[{}, {textContent:'Sep/17/2025 16:04UTC+5.5'}, {querySelector:()=>({getAttribute:()=>'/profile/sample'})}, {querySelector:()=>link}, {textContent:'C++'}];
  const rows=Array.from({length:51},(_,i)=>({querySelectorAll:()=>cells,querySelector:()=>({getAttribute:()=> 'OK'}),getAttribute:()=>String(i+1)}));
  const doc={querySelector(s){if(s.startsWith('#header'))return {getAttribute:()=>'/profile/sample'};return {closest:()=>({before(){}})};},
    querySelectorAll(s){return s.startsWith('tr')?rows:[];},
    createElement(tag){if(tag==='button')return {style:{},addEventListener(_,fn){handlers[this.textContent]=fn;}};if(tag==='span')return status={style:{},setAttribute(){}};return {style:{},append(){}};}};
  const sendMessage=async m=>m.type==='CODEFORCES_HISTORY_RUN'?{ok:true,run:null}:++batches===1?{ok:true,imported:45,duplicates:5}:{ok:false,error:'Connection lost.'};
  vm.runInNewContext(await readFile(new URL('../content/codeforces-history.js',import.meta.url),'utf8'),{document:doc,location:{pathname:'/submissions/sample'},chrome:{runtime:{sendMessage}},setTimeout,console});
  await handlers['Import this page into CodeOrbit']();
  assert.match(status.textContent,/Stopped after 45 imported and 5 already saved: Connection lost/);
});
