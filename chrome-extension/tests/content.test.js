import test from "node:test";
import assert from "node:assert/strict";
import {readFile} from "node:fs/promises";
import vm from "node:vm";

async function exercise(script,{accepted=true,own=true,code=true,avatar=false,timestamp="submitted at Dec 02, 2026 13:54"}={}) {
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
  const document={querySelector:s=>nodes[s],querySelectorAll:()=>timestamp?[{textContent:timestamp}]:[],documentElement:{}};
  const context={document,location:new URL(url),URL,console:{info(){}},setTimeout,
    MutationObserver:class{observe(){}},codeOrbitUI:{capture:s=>{capture=s;},toast(){},language:x=>x.trim()}};
  vm.runInNewContext(await readFile(new URL("../content/"+script+".js",import.meta.url),"utf8"),context);
  return capture;
}
for (const platform of ["codeforces","leetcode"]) {
  test(platform+" captures only an accepted submission belonging to the signed-in user",async()=>{
    assert.equal((await exercise(platform)).status,"ACCEPTED");
    assert.equal(await exercise(platform,{own:false}),null);
    assert.equal(await exercise(platform,{accepted:false}),null);
    assert.equal(await exercise(platform,{code:false}),null);
  });
}

test("Codeforces reads the live problemset submission layout and preserves source lines",async()=>{
  let captured;
  const profile={getAttribute:()=>"/profile/owner"};
  const problem={href:"https://codeforces.com/problemset/problem/2276/A",textContent:"2276A",getAttribute:()=>"A - Perfect Sandwiches"};
  const cells=[{textContent:"400763529"}, {}, {}, {textContent:"C++23"}];
  const row={querySelectorAll:()=>cells,querySelector:s=>s.includes("verdict")?{textContent:"Accepted"}:s.includes("profile")?profile:problem};
  const source={textContent:"firstsecond",querySelectorAll:()=>[{textContent:"first"},{textContent:"second"}]};
  const document={documentElement:{},querySelector:s=>s==="tr.highlighted-row"?row:s==="a[href$='/logout']"?{parentElement:{querySelector:()=>profile}}:s==="#program-source-text"?source:null};
  const context={document,location:new URL("https://codeforces.com/problemset/submission/2276/400763529"),URL,console:{info(){}},setTimeout,MutationObserver:class{observe(){}},codeOrbitUI:{capture:s=>{captured=s;},toast(){},language:x=>x.trim()}};
  vm.runInNewContext(await readFile(new URL("../content/codeforces.js",import.meta.url),"utf8"),context);
  assert.equal(captured.platformProblemId,"2276A");
  assert.equal(captured.title,"Perfect Sandwiches");
  assert.equal(captured.sourceCode,"first\nsecond");
  assert.equal(captured.externalSubmissionId,"400763529");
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
