import test from 'node:test';
import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';
import vm from 'node:vm';

test('HackerRank captures only a new successful submission and its complete model',async()=>{
 let click,observer,success=null,sent=[],disabled=false;
 const uri='file:///solution.cpp',button={get disabled(){return disabled}};
 const document={title:'Solve Me First | HackerRank',documentElement:{},addEventListener:(_,fn)=>click=fn,
  querySelector:s=>s==='button.hr-monaco-submit'?button:s==='.monaco-editor[data-uri]'?{getAttribute:()=>uri}:s==='#select-language-input'?{closest:()=>({querySelector:()=>({textContent:'C++11'})})}:success};
 const window={monaco:{editor:{getModels:()=>[{uri:{toString:()=>uri},getValue:()=> 'full source\nline 2'}]}},postMessage:value=>sent.push(value)};
 const location=new URL('https://www.hackerrank.com/challenges/solve-me-first/problem');
 vm.runInNewContext(await readFile(new URL('../content/hackerrank-page.js',import.meta.url),'utf8'),{document,window,location,Date,URL,URLSearchParams,XMLHttpRequest:class{open(){} send(){}},MutationObserver:class{constructor(fn){observer=fn}observe(){}}});
 click({target:{closest:()=>button}});disabled=true;observer();assert.equal(sent.length,0);
 success={textContent:'You solved this challenge. Would you like to challenge your friends?'};observer();assert.equal(sent.length,1);assert.equal(sent[0].submission.sourceCode,'full source\nline 2');observer();assert.equal(sent.length,1);
});

test('HackerRank offers manual code only after a new accepted result when source is unavailable',async()=>{
 let click,observer,success=null,disabled=false,sent=[];
 const button={get disabled(){return disabled}};
 const document={title:'Solve Me First | HackerRank',documentElement:{},addEventListener:(_,fn)=>click=fn,
  querySelector:s=>s==='button.hr-monaco-submit'?button:s==='#select-language-input'?{closest:()=>({querySelector:()=>({textContent:'C++11'})})}:null};
 const originalQuery=document.querySelector; document.querySelector=s=>s==='.congrats-text'?success:originalQuery(s);
 const window={postMessage:value=>sent.push(value)},location=new URL('https://www.hackerrank.com/challenges/solve-me-first/problem');
 vm.runInNewContext(await readFile(new URL('../content/hackerrank-page.js',import.meta.url),'utf8'),{document,window,location,Date,URL,URLSearchParams,XMLHttpRequest:class{open(){} send(){}},MutationObserver:class{constructor(fn){observer=fn}observe(){}}});
 click({target:{closest:()=>button}}); disabled=true; observer(); assert.equal(sent.length,0);
 success={textContent:'You solved this challenge.'}; observer();
 assert.equal(sent[0].type,'CODEORBIT_HACKERRANK_ACCEPTED'); assert.equal(sent[0].submission.sourceCode,undefined);
});

test('HackerRank routes missing code to the manual prompt and rejects other origins',async()=>{
 let listener,manual=[],captured=[];
 const location=new URL('https://www.hackerrank.com/challenges/solve-me-first/problem');
 const window={addEventListener:(_,fn)=>listener=fn};
 const codeOrbitUI={language:x=>x,capture:x=>captured.push(x),captureWithPastedSource:x=>manual.push(x),toast:()=>{}};
 vm.runInNewContext(await readFile(new URL('../content/hackerrank.js',import.meta.url),'utf8'),{window,location,codeOrbitUI});
 const submission={id:'solve-me-first',title:'Solve Me First',problemUrl:location.origin+'/challenges/solve-me-first/problem',language:'C++',submittedAt:'2026-12-05T00:00:00Z'};
 listener({source:window,origin:'https://example.com',data:{type:'CODEORBIT_HACKERRANK_ACCEPTED',submission}}); assert.equal(manual.length,0);
 listener({source:window,origin:location.origin,data:{type:'CODEORBIT_HACKERRANK_ACCEPTED',submission}}); assert.equal(manual.length,1); assert.equal(captured.length,0);
 listener({source:window,origin:location.origin,data:{type:'CODEORBIT_HACKERRANK_ACCEPTED',submission:{...submission,sourceCode:'return 1;'}}}); assert.equal(captured.length,1);
});
