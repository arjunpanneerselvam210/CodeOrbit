import test from 'node:test';
import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';
import vm from 'node:vm';
async function capture({owner='sample',path='/profile/sample',value='39 problems'}={}) {
  let sent;
  const counter={querySelector:s=>s.includes('Description')?{textContent:'solved for all time'}:{textContent:value}};
  const document={documentElement:{},querySelector:()=>({getAttribute:()=>'/profile/'+owner}),querySelectorAll:()=>[counter]};
  const context={document,location:{pathname:path},chrome:{runtime:{sendMessage:m=>{sent=m;return Promise.resolve({ok:true})}}},
    MutationObserver:class{observe(){}},setTimeout,console};
  vm.runInNewContext(await readFile(new URL('../content/codeforces-profile.js',import.meta.url),'utf8'),context);
  return sent;
}
test('Codeforces profile count reads only the signed-in profile',async()=>{
  const result=await capture();assert.equal(result.total,39);assert.equal(result.username,'sample');
  assert.equal(await capture({owner:'other'}),undefined);
  assert.equal(await capture({value:'not available'}),undefined);
});
