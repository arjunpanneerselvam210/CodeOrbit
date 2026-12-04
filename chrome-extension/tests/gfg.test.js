import test from 'node:test';
import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';
import vm from 'node:vm';

test('GeeksforGeeks captures a full editor snapshot only after a fresh successful submission', async () => {
  let click, observer, result = '', sent = [];
  const location = new URL('https://www.geeksforgeeks.org/problems/reverse-coding2452/1');
  const editor = {};
  const document = {title:'Sum of Natural Numbers | Practice | GeeksforGeeks', documentElement:{dataset:{}},
    addEventListener:(_,f)=>{click=f;}, querySelector:s=>s==='#ace-editor'?editor:{textContent:'C (gcc 5.4)'},
    querySelectorAll:s=>{assert.equal(s,'#problem_left_section h3'); return result?[{textContent:result}]:[]}};
  const window = {ace:{edit:()=>({getValue:()=> 'full source\nsecond line'})},postMessage:payload=>sent.push(payload)};
  const context={window,document,location,console,Date,MutationObserver:class{constructor(f){observer=f}observe(){}}};
  vm.runInNewContext(await readFile(new URL('../content/gfg-page.js',import.meta.url),'utf8'),context);
  const submit=()=>click({target:{closest:s=>{assert.equal(s, 'button[class*="problems_submit_button"]');return {disabled:false,textContent:'Submit'}}}});
  submit(); result='Problem Solved Successfully'; observer(); assert.equal(sent.length,0);
  result='Queuing'; observer(); result='Wrong Answer'; observer(); assert.equal(sent.length,0);
  submit(); result='Queuing'; observer(); result='Problem Solved Successfully'; observer();
  assert.equal(sent.length,1); assert.equal(sent[0].submission.sourceCode,'full source\nsecond line');
  observer(); assert.equal(sent.length,1);
});
