import test from "node:test";
import assert from "node:assert/strict";
import {readFile} from "node:fs/promises";
import vm from "node:vm";

async function exercise(script,{accepted=true,own=true,code=true,avatar=false,timestamp="submitted at Dec 02, 2026 13:54",historyOwner='owner',historyRow=true,apiOwner=null,apiPages=null,apiRequests=[],fresh=true}={}) {
  let capture=null;
  const codeforces=script==="codeforces";
  const nodes=codeforces?{
    ".submissionVerdictWrapper, .verdict-accepted":{textContent:accepted?"Accepted":"Wrong answer"},
    ".lang-chooser a[href^='/profile/']":{getAttribute:()=>"/profile/owner"},
    ".submission-info a[href^='/profile/']":{getAttribute:()=>own?"/profile/owner":"/profile/other"},
    ".submission-info a[href*='/problem/']":{href:"https://codeforces.com/contest/4/problem/A",textContent:"A - Watermelon"},
    ".submission-info .programming-language":{textContent:"Java"},
    "#program-source-text":code?{textContent:"class Main {}"}:null
  }:{
    "[data-e2e-locator='submission-result']":{textContent:accepted?"Accepted":"Wrong Answer"},
    '#web-user-dropdown-content a[href^="/u/"]':avatar?null:{href:"https://leetcode.com/u/owner/"},
    'button[aria-label="User Menu"] img':{src:avatar==="generic"?"https://assets.leetcode.com/static_assets/default.png":"https://assets.leetcode.com/users/owner/avatar.png"},
    'main a[href^="/u/"], #main-content a[href^="/u/"]':{href:"https://leetcode.com/u/"+(own?"owner":"other")},
    'h3 a[href^="/problems/"]':{href:"https://leetcode.com/problems/two-sum/",textContent:"Two Sum"},
    'main pre code[class*="language-"], #main-content pre code[class*="language-"]':code?{textContent:"1class Solution {}",className:"language-java",cloneNode:()=>({textContent:"class Solution {}",querySelectorAll:()=>[]})}:null
  };
  const url=codeforces?"https://codeforces.com/contest/4/submission/123":"https://leetcode.com/submissions/detail/123/";
  const document={addEventListener(){},querySelector:s=>nodes[s],querySelectorAll:()=>timestamp?[{textContent:timestamp}]:[],documentElement:{}};
  const now=codeforces ? Date.parse(apiOwner || apiPages ? "2026-12-06T06:02:58Z" : "2026-12-02T08:24:00Z") : new Date("Dec 02, 2026 13:54").getTime();
  class TestDate extends Date { static now(){return now;} }
  const sessionStorage={getItem:()=>fresh?JSON.stringify({slug:'two-sum',problem:codeforces?'4A':null,at:now}):null,removeItem(){}};
  const context={document,sessionStorage,Date:TestDate,location:new URL(url),URL,console:{info(){}},setTimeout,
    fetch:async url=>{apiRequests.push(new URL(url).searchParams.get('from'));return {ok:true,url, text:async()=>'',json:async()=>({status:'OK',result:apiPages ? (apiPages[new URL(url).searchParams.get('from')]||[]) : apiOwner?[{id:123,verdict:'OK',creationTimeSeconds:1796536978,author:{members:[{handle:apiOwner}]}}]:[]})}},
    DOMParser:class {parseFromString(){return {querySelector:s=>s.startsWith('#header')?{getAttribute:()=>'/profile/'+historyOwner}:historyRow?{querySelectorAll:()=>[{}, {textContent:'Dec/02/2026 13:54 UTC+5.5'}]}:null}}},
    MutationObserver:class{observe(){}},codeOrbitUI:{capture:s=>{capture=s;},toast(){},language:x=>x.trim()}};
  vm.runInNewContext(await readFile(new URL("../content/"+script+".js",import.meta.url),"utf8"),context);
  await new Promise(resolve=>setImmediate(resolve));
  return capture;
}
test('LeetCode ignores previously viewed submissions without a new submit',async()=>{
  assert.equal(await exercise('leetcode',{fresh:false}),null);
});
test('Codeforces ignores old submissions without a new submit',async()=>{
  assert.equal(await exercise('codeforces',{fresh:false}),null);
});
test('Codeforces rejects timestamps from another account or an unrelated history',async()=>{
  assert.equal(await exercise('codeforces',{historyOwner:'someone-else'}),null);
  assert.equal(await exercise('codeforces',{historyRow:false}),null);
  assert.equal((await exercise('codeforces')).submittedAt,'2026-12-02T08:24:00.000Z');
});
test('Codeforces uses the public API timestamp only for the matching account and submission',async()=>{
  assert.equal((await exercise('codeforces',{apiOwner:'owner',historyRow:false})).submittedAt,'2026-12-06T06:02:58.000Z');
  assert.equal(await exercise('codeforces',{apiOwner:'someone-else',historyRow:false}),null);
});
test('Codeforces recovers an older submission timestamp without accepting another author',async()=>{
  const first=Array.from({length:100},(_,i)=>({id:1000+i}));
  const older={id:123,verdict:'OK',creationTimeSeconds:1796536978,author:{members:[{handle:'owner'}]}};
  const apiRequests=[];
  const result=await exercise('codeforces',{historyRow:false,apiPages:{1:first,101:[older]},apiRequests});
  assert.equal(result.submittedAt,'2026-12-06T06:02:58.000Z');
  assert.deepEqual(apiRequests,['1','101']);
  older.author.members[0].handle='someone-else';
  assert.equal(await exercise('codeforces',{historyRow:false,apiPages:{1:first,101:[older]}}),null);
});
test('Codeforces avoids an older-history request when recent results are complete',async()=>{
  const apiRequests=[];
  await exercise('codeforces',{historyRow:false,apiPages:{1:[{id:999}]},apiRequests});
  assert.deepEqual(apiRequests.filter(Boolean),['1']);
});
for (const platform of ["codeforces","leetcode"]) {
  test(platform+" captures only an accepted submission belonging to the signed-in user",async()=>{
    assert.equal((await exercise(platform)).status,"ACCEPTED");
    assert.equal(await exercise(platform,{own:false}),null);
    assert.equal(await exercise(platform,{accepted:false}),null);
    assert.equal(await exercise(platform,{code:false}),null);
  });
}

async function codeforcesDetail(time){
  let captured;
  const profile={getAttribute:()=>"/profile/owner"};
  const problem={href:"https://codeforces.com/problemset/problem/2276/A",textContent:"2276A",getAttribute:()=>"A - Perfect Sandwiches"};
  const cells=[{textContent:"400763529"}, {textContent:time}, {}, {textContent:"C++23"}];
  const row={querySelectorAll:()=>cells,querySelector:s=>s.includes("verdict")?{textContent:"Accepted"}:s.includes("profile")?profile:problem};
  const source={textContent:"firstsecond",querySelectorAll:()=>[{textContent:"first"},{textContent:"second"}]};
  const document={addEventListener(){},documentElement:{},querySelector:s=>s==="tr.highlighted-row"?row:s==="a[href$='/logout']"?{parentElement:{querySelector:()=>profile}}:s==="#program-source-text"?source:null};
  const now=time.startsWith("Jan/01") ? Date.parse("2025-12-31T18:40:00Z") : Date.parse("2026-12-05T15:24:00Z");
  class TestDate extends Date {static now(){return now;}}
  const sessionStorage={getItem:()=>JSON.stringify({at:now,problem:'2276A'}),removeItem(){}};
  const context={document,sessionStorage,Date:TestDate,location:new URL("https://codeforces.com/problemset/submission/2276/400763529"),URL,console:{info(){}},setTimeout,MutationObserver:class{observe(){}},codeOrbitUI:{capture:s=>{captured=s;},toast(){},language:x=>x.trim()}};
  vm.runInNewContext(await readFile(new URL("../content/codeforces.js",import.meta.url),"utf8"),context);
  await new Promise(resolve=>setImmediate(resolve));
  return captured;
}
test("Codeforces reads the live problemset submission layout and preserves source lines",async()=>{
  const captured=await codeforcesDetail("Dec/05/2026 20:54 UTC+5.5");
  assert.equal(captured.platformProblemId,"2276A");
  assert.equal(captured.title,"Perfect Sandwiches");
  assert.equal(captured.sourceCode,"first\nsecond");
  assert.equal(captured.externalSubmissionId,"400763529");
  assert.equal(captured.submittedAt,"2026-12-05T15:24:00.000Z");
});
test("Codeforces timestamp handles day boundaries and rejects malformed dates",async()=>{
  assert.equal((await codeforcesDetail("Jan/01/2026 00:10 UTC+5.5")).submittedAt,"2025-12-31T18:40:00.000Z");
  for(const invalid of ["Feb/30/2026 12:00 UTC+0", "Dec/05/2026 24:00 UTC+0", "Dec/05/2026 12:60 UTC+0", "Dec/05/2026 12:00 UTC+15", "unknown"])
    assert.equal(await codeforcesDetail(invalid),undefined);
});

test("LeetCode verifies ownership through a user-specific avatar when the menu is closed",async()=>{
  assert.equal((await exercise("leetcode",{avatar:true})).platformProblemId,"two-sum");
  assert.equal(await exercise("leetcode",{avatar:true,own:false}),null);
  assert.equal(await exercise("leetcode",{avatar:"generic"}),null);
});

test("LeetCode capture excludes displayed line numbers",async()=>{
  const submission=await exercise("leetcode");
  assert.equal(submission.sourceCode,"class Solution {}");
  assert.equal(submission.submittedAt,new Date("Dec 02, 2026 13:54").toISOString());
});

test("LeetCode refuses to capture when the original submission time is unavailable",async()=>{
  assert.equal(await exercise("leetcode",{timestamp:null}),null);
  assert.equal(await exercise("leetcode",{timestamp:"unknown"}),null);
});

test('LeetCode captures the inline result only for the signed-in author',async()=>{
  for (const [own,hasHeading] of [[true,true],[true,false],[false,true]]) {
    let captured;
    const author={href:'https://leetcode.com/u/'+(own?'owner':'someone-else')};
    const source={className:'language-cpp',textContent:'1class Solution {};',cloneNode:()=>({textContent:'class Solution {};',querySelectorAll:()=>[]})};
    const detail={querySelector:s=>s.startsWith('a[')?author:source,querySelectorAll:()=>[{textContent:'submitted at Jan 18, 2026 19:53'}]};
    const result={textContent:'Accepted',querySelector:()=>null,parentElement:detail};
    const document={addEventListener(){},title:'Two Sum - LeetCode',documentElement:{},body:{},querySelector:s=>s.includes('submission-result')?result:s.includes('dropdown-content')?{href:'https://leetcode.com/u/owner/'}:s.startsWith('h1 ')&&hasHeading?{href:'https://leetcode.com/problems/two-sum/',textContent:'1. Two Sum'}:null};
    const now=new Date('Jan 18, 2026 19:53').getTime(); class TestDate extends Date {static now(){return now;}}
    const sessionStorage={getItem:()=>JSON.stringify({slug:'two-sum',at:now}),removeItem(){}};
    const context={document,sessionStorage,Date:TestDate,location:new URL('https://leetcode.com/problems/two-sum/submissions/1888947187/'),URL,console:{info(){}},setTimeout,
      MutationObserver:class{observe(){}},codeOrbitUI:{capture:s=>{captured=s},language:x=>x,toast(){}}};
    vm.runInNewContext(await readFile(new URL('../content/leetcode.js',import.meta.url),'utf8'),context);
    if(own){assert.equal(captured.platformProblemId,'two-sum');assert.equal(captured.title,'Two Sum');assert.equal(captured.sourceCode,'class Solution {};');}
    else assert.equal(captured,undefined);
  }
});

test('Codeforces captures a new matching form submission but ignores an unrelated problem',async()=>{
  for (const problemIndex of ['A','B']) {
    let listener,observe,captured;
    const now=Date.parse('2026-12-05T15:24:00Z');
    class TestDate extends Date {static now(){return now;}}
    const values=new Map();
    const sessionStorage={setItem:(key,value)=>values.set(key,value),getItem:key=>values.get(key)||null,removeItem:key=>values.delete(key)};
    const location=new URL('https://codeforces.com/contest/2276/submit');
    const profile={getAttribute:()=>'/profile/owner'};
    const problem={href:'https://codeforces.com/contest/2276/problem/A',textContent:'A - Perfect Sandwiches'};
    const cells=[{textContent:'123'}, {textContent:'Dec/05/2026 20:54 UTC+5.5'}, {}, {textContent:'Java'}];
    const row={querySelectorAll:()=>cells,querySelector:s=>s.includes('verdict')?{textContent:'Accepted'}:s.includes('profile')?profile:problem};
    const document={documentElement:{},addEventListener:(type,fn)=>{if(type==='submit')listener=fn},querySelector:s=>s==='tr.highlighted-row'?row:s==="a[href$='/logout']"?{parentElement:{querySelector:()=>profile}}:s==='#program-source-text'?{textContent:'class Main {}'}:null};
    const context={document,location,sessionStorage,Date:TestDate,URL,setTimeout,console:{info(){}},MutationObserver:class{constructor(fn){observe=fn}observe(){}},codeOrbitUI:{capture:s=>{captured=s},language:x=>x,toast(){}}};
    vm.runInNewContext(await readFile(new URL('../content/codeforces.js',import.meta.url),'utf8'),context);
    listener({target:{getAttribute:()=>'/contest/2276/submit',querySelector:()=>({value:problemIndex})}});
    location.pathname='/contest/2276/submission/123';
    observe();
    await new Promise(resolve=>setTimeout(resolve,450));
    assert.equal(!!captured,problemIndex==='A');
  }
});

test('Codeforces status page captures the new accepted submission, not an older one', async () => {
  for (const currentVerdict of ['Accepted', 'In queue']) {
    const now=Date.parse('2026-12-05T15:24:30Z');
    class TestDate extends Date { static now(){return now;} }
    let listener, observe, captured, fetched=0;
    const values=new Map();
    const sessionStorage={setItem:(key,value)=>values.set(key,value),getItem:key=>values.get(key)||null,removeItem:key=>values.delete(key)};
    const location=new URL('https://codeforces.com/problemset/submit');
    const profile={getAttribute:()=>'/profile/owner'};
    const problem={href:'https://codeforces.com/problemset/problem/1/A',textContent:'1A - Theatre Square',getAttribute:()=>null};
    const row=(id,verdict)=>({getAttribute:()=>id,querySelectorAll:()=>[{}, {textContent:'Dec/05/2026 20:54 UTC+5.5'}, {}, {}, {textContent:'Python 3'}],
      querySelector:s=>s.includes('profile')?profile:s.includes('problem/')?problem:s.includes('verdict')?{textContent:verdict}:s.includes('submission/')?{href:'https://codeforces.com/problemset/submission/1/'+id}:null});
    const document={documentElement:{},addEventListener:(_,fn)=>listener=fn,
      querySelector:s=>s==="a[href$='/logout']"?{parentElement:{querySelector:()=>profile}}:null,
      querySelectorAll:()=>[row('123',currentVerdict),row('122','Accepted')]};
    const source={textContent:'print(1)',querySelectorAll:()=>[]};
    const context={document,location,sessionStorage,Date:TestDate,URL,setTimeout,console:{info(){}},
      fetch:async url=>{fetched++;return {ok:true,url,text:async()=>''}},DOMParser:class{parseFromString(){return {querySelector:()=>source}}},
      MutationObserver:class{constructor(fn){observe=fn}observe(){}},codeOrbitUI:{capture:value=>{captured=value},language:x=>x,toast(){}}};
    vm.runInNewContext(await readFile(new URL('../content/codeforces.js',import.meta.url),'utf8'),context);
    listener({target:{getAttribute:()=>'/problemset/submit',querySelector:selector=>selector.includes('submittedProblemCode')?{value:'1A'}:null}});
    location.pathname='/problemset/status'; observe();
    await new Promise(resolve=>setTimeout(resolve,450));
    assert.equal(fetched,currentVerdict==='Accepted'?1:0);
    assert.equal(captured?.externalSubmissionId,currentVerdict==='Accepted'?'123':undefined);
    if (captured) assert.equal(captured.sourceCode,'print(1)');
  }
});
