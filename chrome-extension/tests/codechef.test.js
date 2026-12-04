import test from 'node:test';
import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';
import vm from 'node:vm';

test('CodeChef captures a fresh accepted submit and ignores stale or failed results', async () => {
  let click, observe, result='Total Score = 100%', sent=[];
  let button={disabled:false};
  const location=new URL('https://www.codechef.com/practice/course/arrays/ARRAYS/problems/SEARCHINARR');
  const editor={env:{editor:{getValue:()=> 'complete source\nline two'}}};
  const document={title:'Search an element in an array Practice Problem in Arrays',documentElement:{},
    addEventListener:(_,fn)=>{click=fn},querySelector:s=>s==='#submit_btn'?button:s==='#submit-ide-v2'?editor:{textContent:'Java'},
    querySelectorAll:()=>result?[{textContent:result}]:[]};
  const window={postMessage:value=>sent.push(value)};
  vm.runInNewContext(await readFile(new URL('../content/codechef-page.js',import.meta.url),'utf8'),{document,window,location,Date,MutationObserver:class{constructor(f){observe=f}observe(){}}});
  const submit=()=>click({target:{closest:s=>{assert.equal(s,'#submit_btn');return button}}});
  submit();button.disabled=true;observe();assert.equal(sent.length,0);
  result='';observe();result='Wrong Answer';observe();assert.equal(sent.length,0);
  button.disabled=false;result='';submit();button.disabled=true;observe();result='Total Score = 100%';observe();
  assert.equal(sent.length,1);assert.equal(sent[0].submission.sourceCode,'complete source\nline two');observe();assert.equal(sent.length,1);
});
