import test from 'node:test';
import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';
import vm from 'node:vm';

test('signed-in Codeforces history imports gym submissions with correct UTC time and no source code',async()=>{
  let handler, sent, status;
  const anchor={textContent:'C - Print from N to 1',getAttribute:()=>'/gym/223339/problem/C'};
  const cells=[{}, {textContent:'Sep/17/2025 16:04UTC+5.5'}, {querySelector:()=>({getAttribute:()=>'/profile/sample'})},
    {querySelector:()=>anchor}, {textContent:'C++23'}];
  const row={querySelectorAll:()=>cells,querySelector:()=>({getAttribute:()=> 'OK'}),getAttribute:()=> '339060341'};
  const table={before(){}};
  const doc={documentElement:{},querySelector(s){if(s.startsWith('#header'))return {getAttribute:()=>'/profile/sample'}; return {closest:()=>table};},
    querySelectorAll(s){return s.startsWith('tr')?[row]:[];},
    createElement(tag){if(tag==='button')return {addEventListener(_,fn){handler=fn;}};if(tag==='span')return status={style:{},setAttribute(){}};return {style:{},append(){}};}};
  const parsed={querySelector:()=>({getAttribute:()=>'/profile/sample'}),querySelectorAll(s){return s.startsWith('tr')?[row]:[];}};
  const context={document:doc,location:{pathname:'/submissions/sample'},URL,console,
    DOMParser:class{parseFromString(){return parsed;}},fetch:async()=>({ok:true,url:'https://codeforces.com/submissions/sample/page/1',text:async()=>''}),
    chrome:{runtime:{sendMessage:async message=>{sent=message;return {ok:true,imported:1,duplicates:0};}}}};
  vm.runInNewContext(await readFile(new URL('../content/codeforces-history.js',import.meta.url),'utf8'),context);
  await handler();
  assert.equal(sent.submissions[0].platformProblemId,'223339C');
  assert.equal(sent.submissions[0].submittedAt,'2025-09-17T10:34:00.000Z');
  assert.equal(sent.submissions[0].sourceCode,undefined);
  assert.match(status.textContent,/1 imported/);
});
