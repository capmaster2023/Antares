const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
let sheet,click,tick,hidden;
const body = {localName:'body'};
const node = {localName:'aside', previousElementSibling:{localName:'aside'}, parentElement:body, style:{setProperty:(s,v)=>hidden=s+':'+v}};
const document = {
  getElementById:id=>sheet,
  createElement:()=>({}),
  querySelectorAll:()=>[1,2],
  head:{appendChild:e=>sheet=e},
  body,
  addEventListener:(e,fn)=>{click=fn;},
  removeEventListener:()=>{click=null;}
};
const window = {};
const env = {document,window,setTimeout:fn=>{tick=fn;}};
vm.runInNewContext(fs.readFileSync('assets/zap.js','utf8'),env);
click({target:node,preventDefault(){},stopImmediatePropagation(){}});
assert.equal(window.__antaresPicked,'body>aside:nth-of-type(2)');
assert.equal(hidden,'display:none');
tick();assert.equal(click,null);
const apply=vm.runInNewContext(fs.readFileSync('assets/shield.js','utf8'),env);
assert.equal(apply([window.__antaresPicked,'body{color:red}'],true),2);
assert.ok(sheet.textContent.includes('body>aside:nth-of-type(2){display:none!important}'));
assert.ok(!sheet.textContent.includes('color:red'));
assert.equal(apply([],true),0);
console.log("Zap, CSS et initialisation unique validés dans un DOM simulé.");
