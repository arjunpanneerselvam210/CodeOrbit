import test from "node:test";
import assert from "node:assert/strict";
import {buildSubmissionId,resultMessage,createHandled} from "../utils/helpers.js";

test("fallback IDs are stable for whitespace and minute, and distinct across platforms",async()=>{
  const first=await buildSubmissionId("LEETCODE","1","x  \r\ny\n",120001);
  assert.equal(first,await buildSubmissionId("LEETCODE","1","x\ny",179999));
  assert.notEqual(first,await buildSubmissionId("CODEFORCES","1","x\ny",120001));
  assert.notEqual(first,await buildSubmissionId("LEETCODE","1","x\ny",180000));
});
test("duplicate event guard permits release and retry",()=>{
  const guard=createHandled();
  assert.equal(guard.claim("user:event"),true);
  assert.equal(guard.claim("user:event"),false);
  guard.release("user:event");assert.equal(guard.claim("user:event"),true);
});
test("sync response shows success, conflicts and errors",()=>{
  assert.deepEqual(resultMessage({status:"CONFLICT",message:"choose"}),{kind:"conflict",text:"choose"});
  assert.equal(resultMessage({status:"FAILED",message:"offline"}).text,"offline");
  assert.equal(resultMessage({status:"SYNCED",filePath:"Leetcode/1/A.java",commitUrl:"https://github.com/x"}).url,"https://github.com/x");
});
