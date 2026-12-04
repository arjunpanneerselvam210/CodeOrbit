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
