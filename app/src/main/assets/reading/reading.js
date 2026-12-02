/* Bundled isolated content script. Reads geometry only, never page text or composer. */
(function(){
  "use strict";
  if(window!==window.top||!globalThis.GBCReadingGeometry)return;
  const G=globalThis.GBCReadingGeometry,NATIVE="gbcReading";
  let current="",changed=0,claimInFlight=false,claimed=false,activeRestore=false,lastSample="",lastScroll=0;
  let timer=null,attempts=0,interaction=false;
  const selectors=["[data-testid^='conversation-turn-']","article[data-turn]","section[data-turn-id]","section[data-turn]"];
  function view(){
    const mains=document.querySelectorAll("main");
    if(mains.length!==1)return null;
    const main=mains[0];
    let turns=[];
    for(const selector of selectors){
      turns=Array.from(main.querySelectorAll(selector)).filter(e=>e.getClientRects().length>0);
      if(turns.length)break;
    }
    if(!turns.length||turns.length>2000)return null;
    const turnSet=new Set(turns);
    if(turns.some(e=>{for(let p=e.parentElement;p&&p!==main;p=p.parentElement)if(turnSet.has(p))return true;return false;}))return null;
    let container=turns[0].parentElement;
    while(container){
      const style=getComputedStyle(container);
      if((style.overflowY==="auto"||style.overflowY==="scroll")&&container.clientHeight>0&&container.scrollHeight>container.clientHeight)break;
      container=container.parentElement;
    }
    if(!container||!turns.every(e=>container.contains(e)))return null;
    const rect=container.getBoundingClientRect(),top=container.scrollTop,extent=container.scrollHeight-container.clientHeight;
    const starts=turns.map(e=>e.getBoundingClientRect().top-rect.top-container.clientTop+top);
    const position=G.capture(top,extent,container.clientHeight,starts);
    return position?{container,starts,position}:null;
  }
  function message(kind,route,fields={}){return browser.runtime.sendNativeMessage(NATIVE,{kind,route,...fields});}
  function reset(route){
    current=route;changed++;claimInFlight=false;claimed=false;activeRestore=false;lastSample="";lastScroll=0;attempts=0;interaction=false;
  }
  function schedule(delay=350){if(timer===null)timer=setTimeout(()=>{timer=null;tick();},delay);}
  function input(e){
    if(!e.isTrusted)return;
    interaction=true;
    if(activeRestore)schedule(0);
  }
  async function tick(){
    if(document.visibilityState==="hidden")return;
    const route=location.href;
    if(route!==current)reset(route);
    if(!G.route(route))return;
    const generation=changed;
    if(claimInFlight||activeRestore)return;
    const found=view();
    if(!found){if(attempts++<16)schedule(350);return;}
    if(!claimed&&attempts<16){
      claimInFlight=true;attempts++;
      let response=null;
      try{response=await message("claim",route);}catch(_){}
      if(generation!==changed||route!==location.href)return;
      claimInFlight=false;
      const p=response&&response.ready===true?response.position:null;
      if(G.valid(p)){
        claimed=true;activeRestore=true;
        // Wait briefly for stable layout; never move the viewport after trusted user input.
        const started=Date.now();
        let previous=null,stable=0,success=false;
        while(Date.now()-started<4500&&!interaction&&route===location.href&&generation===changed&&document.visibilityState!=="hidden"){
          const f=view();
          if(f){
            const y=G.target(p,f.position.extent,f.position.viewport,f.starts);
            const fingerprint=JSON.stringify([f.position.extent,f.position.viewport,f.position.count,y]);
            if(y!==null&&fingerprint===previous)stable++;else stable=0;
            previous=fingerprint;
            if(stable>=2){
              f.container.scrollTop=y;
              await Promise.race([new Promise(resolve=>requestAnimationFrame(()=>requestAnimationFrame(resolve))),new Promise(resolve=>setTimeout(resolve,300))]);
              success=!interaction&&route===location.href&&Math.abs(f.container.scrollTop-y)<=2;
              break;
            }
          }
          await new Promise(resolve=>setTimeout(resolve,120));
        }
        if(generation===changed&&route===location.href){
          try{await message("complete",route,{success});}catch(_){}
          activeRestore=false;schedule(350);
        }
        return;
      }
      if((!response||response.ready!==true)&&attempts<16){schedule(350);return;}
      claimed=true;
    }
    const key=JSON.stringify(found.position);
    if(key!==lastSample){
      lastSample=key;
      try{if(await message("sample",route,found.position)!==true)lastSample="";}catch(_){lastSample="";}
    }
  }
  // SPA route changes are detected on ordinary lifecycle/scroll and a bounded low-cost foreground poll.
  for(const event of ["pointerdown","wheel","touchstart","keydown"])window.addEventListener(event,input,{capture:true,passive:true});
  window.addEventListener("scroll",()=>{lastScroll=Date.now();schedule();},true);
  window.addEventListener("pageshow",()=>schedule(0));
  document.addEventListener("visibilitychange",()=>{if(document.visibilityState==="visible")schedule(0);});
  setInterval(()=>{if(document.visibilityState==="visible"&&(location.href!==current||!claimed||Date.now()-lastScroll<1200))schedule();},500);
  schedule(0);
})();
