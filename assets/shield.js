(function(hidden, dark){
  if(document.getElementById('antares-css'))return 0;
  let css=document.createElement('style');
  css.id='antares-css';
  const ads=['ins.adsbygoogle','.OUTBRAIN','.trc_rbox','[id^="div-gpt-ad"]','[data-ad-slot]','iframe[src*="doubleclick.net/"]'];
  const consent=['#onetrust-banner-sdk','#onetrust-consent-sdk','.onetrust-pc-dark-filter','#CybotCookiebotDialog','#CybotCookiebotDialogBodyUnderlay','#didomi-host','.cc-window','.qc-cmp2-container'];
  const count=document.querySelectorAll(consent.join(',')).length;
  css.textContent=ads.concat(consent).join(',')+'{display:none!important}';
  if(dark)css.textContent+=':root{color-scheme:dark}';
  for(const path of hidden)if(/^body>[a-z0-9-]+:nth-of-type\([0-9]+\)(>[a-z0-9-]+:nth-of-type\([0-9]+\))*$/.test(path))
    css.textContent+=path+'{display:none!important}';
  (document.head||document.documentElement).appendChild(css);
  return count;
})
