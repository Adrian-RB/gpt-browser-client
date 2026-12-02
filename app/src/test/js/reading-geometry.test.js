"use strict";
const test=require("node:test"),assert=require("node:assert/strict");
const G=require("../../main/assets/reading/geometry.js");
const chat="https://chatgpt.com/c/12345678-1234-1234-1234-123456789abc";
test("only known top-level ordinary chat routes",()=>{
  assert.ok(G.route(chat));assert.ok(G.route("https://chatgpt.com/g/g-p-12345678123412341234123456789abc-demo/c/12345678-1234-1234-1234-123456789abc"));
  for(const x of [chat+"?x=1",chat+"#x",chat.replace("chatgpt.com","chatgpt.com.invalid"),"https://chatgpt.com/auth/login"])assert.equal(G.route(x),false);
});
test("numeric anchor follows stable turn count after reflow",()=>{
  const p=G.capture(370,1000,300,[0,200,350,650]);
  assert.deepEqual(p,{top:370,extent:1000,viewport:300,count:4,anchor:2,offset:20});
  assert.equal(G.target(p,1200,300,[0,250,420,800]),440);
});
test("reject changed turn count, malformed and out of range geometry",()=>{
  const p=G.capture(370,1000,300,[0,200,350,650]);
  assert.equal(G.target(p,1200,300,[0,250,420]),null);
  assert.equal(G.target(p,100,300,[0,250,420,800]),null);
  assert.equal(G.capture(20,100,20,[0,90,10]),null);
  assert.equal(G.valid({...p,text:"private"}),false);assert.equal(G.valid({...p,offset:1.5}),false);
});
