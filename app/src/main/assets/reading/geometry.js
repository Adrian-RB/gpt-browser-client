/* Numeric geometry only; independent of message text, identity or composer. */
(function(root){
  "use strict";
  const MAX=10000000,LIMIT=10000;
  function valid(p){
    return p&&Object.keys(p).length===6&&["top","extent","viewport","count","anchor","offset"].every(k=>Number.isSafeInteger(p[k]))&&
      p.top>=0&&p.top<=p.extent&&p.extent<=MAX&&p.viewport>0&&p.viewport<=MAX&&p.count>0&&p.count<=LIMIT&&
      p.anchor>=0&&p.anchor<p.count&&Math.abs(p.offset)<=MAX;
  }
  function route(url){
    const id="[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}";
    return typeof url==="string"&&url.length<=240&&new RegExp("^https://chatgpt\\.com/(?:g/g-p-[0-9a-fA-F]{32}(?:-[a-zA-Z0-9-]{1,100})?/)?c/"+id+"$").test(url);
  }
  function capture(top,extent,viewport,starts){
    if(!Array.isArray(starts)||!starts.length||starts.length>LIMIT||!starts.every(Number.isFinite))return null;
    if(starts.some((x,i)=>i>0&&x<starts[i-1]))return null;
    let anchor=0;
    for(let i=0;i<starts.length;i++){if(starts[i]>top)break;anchor=i;}
    const p={top:Math.round(top),extent:Math.round(extent),viewport:Math.round(viewport),count:starts.length,anchor,offset:Math.round(top-starts[anchor])};
    return valid(p)?p:null;
  }
  function target(p,extent,viewport,starts){
    if(!valid(p)||!Array.isArray(starts)||starts.length!==p.count||!starts.every(Number.isFinite)||
      starts.some((x,i)=>i>0&&x<starts[i-1])||!Number.isFinite(extent)||extent<0||extent>MAX||
      !Number.isFinite(viewport)||viewport<1||viewport>MAX)return null;
    const next=Math.round(starts[p.anchor]+p.offset);
    if(next<0||next>extent)return null;
    return next;
  }
  const api=Object.freeze({route,valid,capture,target});
  if(typeof module==="object"&&module.exports)module.exports=api;else root.GBCReadingGeometry=api;
})(globalThis);
