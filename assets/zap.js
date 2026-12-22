(function(){
  if(window.__antaresPicking)return;
  window.__antaresPicking=true;
  window.__antaresPicked='';
  function pick(e){
    e.preventDefault(); e.stopImmediatePropagation();
    let node=e.target, path=[];
    if(!node || !node.localName)return;
    for(let n=node;n && n!==document.body && n!==document.documentElement;n=n.parentElement){
      let idx=1;
      for(let s=n.previousElementSibling;s;s=s.previousElementSibling)if(s.localName===n.localName)idx++;
      path.unshift(n.localName+':nth-of-type('+idx+')');
    }
    if(path.length && path.length<50){
      node.style.setProperty('display','none','important');
      window.__antaresPicked='body>'+path.join('>');
    }
    window.__antaresPicking=false;
  }
  document.addEventListener('click',pick,{capture:true,once:true});
  setTimeout(()=>{document.removeEventListener('click',pick,true);window.__antaresPicking=false},15000);
})();
