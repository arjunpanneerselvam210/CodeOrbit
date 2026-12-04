import test from "node:test";
import assert from "node:assert/strict";
import {pathToFileURL} from "node:url";

test("background stores accepted submissions, skips GitHub, resolves conflicts and handles retries",async()=>{
  let listener,store={},sessionStore={},requests=[],mode="conflict";
  globalThis.chrome={
    runtime:{id:"test-extension",getURL:path=>"chrome-extension://test-extension/"+path,onMessage:{addListener(fn){listener=fn;}}},
    storage:{session:{
      async get(key){return {[key]:sessionStore[key]};},
      async set(values){Object.assign(sessionStore,values);},
      async remove(key){delete sessionStore[key];},
      async clear(){sessionStore={};}
    },local:{
      async get(keys){if(typeof keys==="string")keys=[keys];return Object.fromEntries(keys.filter(k=>k in store).map(k=>[k,store[k]]));},
      async set(values){Object.assign(store,values);},
      async remove(keys){for(const key of keys)delete store[key];}
    }},
    tabs:{async create(){}}
  };
  globalThis.fetch=async(url,opts)=>{
    const body=opts.body?JSON.parse(opts.body):null;requests.push({url,body});
    if(url.endsWith("/auth/login"))return new Response(JSON.stringify({accessToken:"access",refreshToken:"refresh",user:{id:1,fullName:"Tester"}}));
    if(url.endsWith("/github/status"))return new Response(JSON.stringify({connected:true,autoSync:true}));
    if(url.endsWith("/platforms"))return new Response(JSON.stringify([{id:8,platform:"CODEFORCES",platformUsername:"sample",verificationStatus:"VERIFIED"}]));
    if(url.endsWith("/platforms/8/import-browser-history"))return new Response(JSON.stringify({imported:1,duplicates:0}));
    if(url.endsWith("/submissions")) {
      if (mode==="offline") throw new Error("offline");
      return new Response(JSON.stringify({submission:{id:42},duplicate:!!body.conflictAction,
        sync:body.skipAutoSync?null:body.conflictAction?{status:"SYNCED",filePath:"A.java",commitUrl:"https://github.com/a"}:
        {status:"CONFLICT",message:"Choose"}}));
    }
    if(url.endsWith("/github/sync/42"))return new Response(JSON.stringify({status:"SYNCED",filePath:"A.java"}));
    throw new Error("Unexpected URL "+url);
  };
  await import(pathToFileURL(process.cwd()+"/background/background.js").href+"?test");
  const popup={id:"test-extension",url:"chrome-extension://test-extension/popup/popup.html"};
  const content={id:"test-extension",url:"https://codeforces.com/contest/4/submission/1",tab:{id:7}};
  const call=(message,sender=popup)=>new Promise(resolve=>listener(message,sender,resolve));
  assert.equal((await call({type:"LOGIN",email:"a@b.com",password:"secret"})).ok,true);
  const historySender={id:"test-extension",url:"https://codeforces.com/submissions/sample",tab:{id:7}};
  const history=await call({type:"CODEFORCES_HISTORY_BATCH",username:"sample",submissions:[{externalSubmissionId:"1"}]},historySender);
  assert.equal(history.imported,1);
  assert.equal((await call({type:"CODEFORCES_HISTORY_BATCH",username:"other",submissions:[{}]},historySender)).ok,false);
  const submission={platform:"CODEFORCES",status:"ACCEPTED",platformProblemId:"4A",title:"Watermelon",language:"Java",sourceCode:"code",externalSubmissionId:"1"};
  const claim=await call({type:"CLAIM",submission},content);
  assert.equal(claim.ok,true);
  assert.equal((await call({type:"CLAIM",submission},content)).duplicate,true);
  // A newly imported worker has no in-memory claims, as happens after Chrome stops it.
  await import(pathToFileURL(process.cwd()+"/background/background.js").href+"?restarted");
  const first=await call({type:"SUBMIT",key:claim.key,submission:{...submission,approachNote:"note"}},content);
  assert.equal(first.result.kind,"conflict");
  const resolved=await call({type:"SUBMIT",key:claim.key,submission:{...submission,conflictAction:"KEEP_BOTH"}},content);
  assert.equal(resolved.result.kind,"success");
  assert.equal(requests.at(-1).body.conflictAction,"KEEP_BOTH");
  const skip=await call({type:"CLAIM",submission:{...submission,externalSubmissionId:"2"}},content);
  const skipped=await call({type:"SUBMIT",key:skip.key,submission:{...skip.submission,skipAutoSync:true}},content);
  assert.equal(skipped.result.kind,"saved");
  assert.equal(requests.at(-1).body.skipAutoSync,true);
  mode="offline";
  const pending=await call({type:"CLAIM",submission:{...submission,externalSubmissionId:"3"}},content);
  assert.equal((await call({type:"SUBMIT",key:pending.key,submission:pending.submission},content)).ok,false);
  assert.equal(store.lastSubmission.externalSubmissionId,"3");
  mode="conflict";
  assert.equal((await call({type:"RETRY"})).kind,"conflict");
  assert.equal((await call({type:"RESOLVE_CONFLICT",action:"SKIP"})).kind,"success");
  assert.equal((await call({type:"LOGIN",email:"x",password:"x"},content)).ok,false);
  await call({type:"LOGOUT"});assert.equal(store.session,undefined);
});
