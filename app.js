(function(){
'use strict';
var C=window.MT, app=document.getElementById('app');
var ALPHA='ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
var BASE=location.origin+location.pathname.replace(/index\.html$/,'');
function $(s,r){return (r||document).querySelector(s)}
function h(t,a,k){var e=document.createElement(t);if(a)for(var i in a){if(i==='class')e.className=a[i];else if(i==='html')e.innerHTML=a[i];else if(i==='text')e.textContent=a[i];else e.setAttribute(i,a[i])}(k||[]).forEach(function(c){if(c)e.appendChild(c)});return e}
function toast(m){var t=$('#toast');t.textContent=m;t.classList.add('on');clearTimeout(toast.t);toast.t=setTimeout(function(){t.classList.remove('on')},2600)}
function rnd(n){var a=new Uint8Array(n);crypto.getRandomValues(a);return a}
function genCode(){var a=rnd(8),s='';for(var i=0;i<8;i++)s+=ALPHA[a[i]%32];return s}
function genId(){return Array.prototype.map.call(rnd(10),function(b){return('0'+b.toString(16)).slice(-2)}).join('')}
function fmt(n){if(n<1024)return n+' B';if(n<1048576)return(n/1024).toFixed(0)+' KB';if(n<1073741824)return(n/1048576).toFixed(1)+' MB';return(n/1073741824).toFixed(2)+' GB'}
function cleanCode(s){return(s||'').toUpperCase().replace(/[^A-Z2-9]/g,'')}
function pretty(c){return c.slice(0,4)+'-'+c.slice(4)}
function pub(path,dl){return C.url+'/storage/v1/object/public/'+C.bucket+'/'+path+(dl?'?download='+encodeURIComponent(dl):'')}
function rpc(fn,body){return fetch(C.url+'/rest/v1/rpc/'+fn,{method:'POST',headers:{apikey:C.key,Authorization:'Bearer '+C.key,'Content-Type':'application/json'},body:JSON.stringify(body||{})}).then(function(r){if(!r.ok)return r.text().then(function(t){throw new Error(t)});return r.text().then(function(t){return t?JSON.parse(t):null})})}
function copy(t){if(navigator.clipboard&&navigator.clipboard.writeText)return navigator.clipboard.writeText(t).then(function(){toast('تم النسخ ✓')},function(){fb()});fb();function fb(){var i=h('textarea');i.value=t;document.body.appendChild(i);i.select();try{document.execCommand('copy');toast('تم النسخ ✓')}catch(e){toast('انسخه يدويًا')}i.remove()}}
function recent(){try{return JSON.parse(localStorage.getItem('mt_rooms')||'[]')}catch(e){return[]}}
function addRecent(c){var r=recent().filter(function(x){return x.c!==c});r.unshift({c:c,t:Date.now()});localStorage.setItem('mt_rooms',JSON.stringify(r.slice(0,12)))}
function header(sub){return h('div',{class:'top'},[h('div',{class:'logo',text:'⇄'}),h('div',{},[h('h1',{text:'نقل الملفات'}),h('small',{text:sub||'من موبايلاتك للابتوب بدون كابلات'})])])}

var timer=null;
function route(){clearInterval(timer);timer=null;closeLb();var m=location.hash.match(/^#\/([rua])\/([A-Za-z0-9-]+)$/);app.innerHTML='';
 if(m){var c=cleanCode(m[2]);if(c.length!==8){return home()}return m[1]==='r'?receiver(c):m[1]==='a'?installPage(c):uploader(c)}
 home()}
window.addEventListener('hashchange',route);

/* ---------- HOME (laptop) ---------- */
function home(){
 var w=h('div',{class:'wrap'});w.appendChild(header());
 var c1=h('div',{class:'card'});
 c1.appendChild(h('h2',{text:'استقبال ملفات من موبايل'}));
 c1.appendChild(h('p',{class:'mut',text:'اضغط الزرار، هيطلعلك لينك. ابعته للموبايل (واتساب مثلًا)، وافتحه من هناك: هيلاقي زرار واحد يرفع كل الصور والفيديوهات، وهي تظهر هنا لوحدها.'}));
 c1.appendChild(h('button',{class:'btn',text:'＋ إنشاء رابط استقبال جديد'}));
 c1.lastChild.onclick=function(){var c=genCode();addRecent(c);location.hash='#/r/'+c};
 w.appendChild(c1);
 var c2=h('div',{class:'card'});c2.appendChild(h('h2',{text:'فتح رابط استقبال قديم'}));
 var row=h('div',{class:'row'});var inp=h('input',{placeholder:'XXXX-XXXX',dir:'ltr',style:'font:inherit;padding:11px;border-radius:12px;border:1px solid #cbd5e1;width:150px;text-transform:uppercase;letter-spacing:2px'});
 var go=h('button',{class:'btn sec',text:'فتح'});go.onclick=function(){var c=cleanCode(inp.value);if(c.length!==8)return toast('الكود 8 حروف وأرقام');addRecent(c);location.hash='#/r/'+c};
 row.appendChild(inp);row.appendChild(go);c2.appendChild(row);
 var rc=recent();if(rc.length){c2.appendChild(h('p',{class:'mut',text:'آخر الروابط على الجهاز ده:'}));var r2=h('div',{class:'row'});rc.forEach(function(x){var b=h('a',{class:'btn gray sm',href:'#/r/'+x.c,text:pretty(x.c),style:'direction:ltr;font-family:monospace'});r2.appendChild(b)});c2.appendChild(r2)}
 w.appendChild(c2);
 w.appendChild(h('p',{class:'mut',text:'الملفات بتفضل محفوظة ومبتتمسحش لوحدها. الحذف بينقل لسلة المحذوفات وتقدر تسترجع منها.'}));
 app.appendChild(w)}

/* ---------- RECEIVER (laptop) ---------- */
function receiver(code){
 addRecent(code);
 var link=BASE+'#/u/'+code, files=[], devs=[], tab='live', first=true, known=null;
 var w=h('div',{class:'wrap'});w.appendChild(header('استقبال'));
 var card=h('div',{class:'card'});
 card.appendChild(h('h2',{text:'ابعت اللينك ده للموبايل'}));
 card.appendChild(h('div',{class:'link',text:link}));
 var r=h('div',{class:'row',style:'margin-top:12px'});
 var b1=h('button',{class:'btn',text:'نسخ اللينك'});b1.onclick=function(){copy(link)};
 var b2=h('a',{class:'btn sec',target:'_blank',rel:'noopener',href:'https://wa.me/?text='+encodeURIComponent('افتح اللينك ده وارفع الصور والفيديوهات:\n'+link),text:'إرسال بواتساب'});
 r.appendChild(b1);r.appendChild(b2);r.appendChild(h('span',{class:'mut',html:'الكود: <span class="code" style="font-size:18px">'+pretty(code)+'</span>'}));
 card.appendChild(r);card.appendChild(h('p',{class:'mut',style:'margin:12px 0 0',text:'الرابط ده يصلح لكل موبايلاتك الأربعة في نفس الوقت. سيب الصفحة دي مفتوحة وهتشوف الملفات تظهر لوحدها.'}));
 var alink=BASE+'#/a/'+code;
 card.appendChild(h('hr',{style:'border:0;border-top:1px solid #e2e8f0;margin:16px 0'}));
 card.appendChild(h('h2',{text:'أندرويد: رفع تلقائي كامل (تطبيق)'}));
 card.appendChild(h('p',{class:'mut',style:'margin:0 0 8px',text:'افتح اللينك ده من كروم على الموبايل: بينزل التطبيق، تثبته، تسمح مرة واحدة، وبعدها كل الصور والفيديوهات (والجديد) بيترفع لوحده.'}));
 card.appendChild(h('div',{class:'link',text:alink}));
 var r2=h('div',{class:'row',style:'margin-top:10px'});var c2=h('button',{class:'btn sec',text:'نسخ لينك التطبيق'});c2.onclick=function(){copy(alink)};
 r2.appendChild(c2);r2.appendChild(h('a',{class:'btn sec',target:'_blank',rel:'noopener',href:'https://wa.me/?text='+encodeURIComponent('نزّل التطبيق من اللينك ده (من كروم):\n'+alink),text:'إرسال بواتساب'}));card.appendChild(r2);
 w.appendChild(card);
 var dev=h('div',{class:'card'});w.appendChild(dev);
 var box=h('div',{class:'card'});w.appendChild(box);
 app.appendChild(w);
 function render(){
  box.innerHTML='';
  var live=files.filter(function(f){return!f.deleted_at}),trash=files.filter(function(f){return f.deleted_at});
  var head=h('div',{class:'row',style:'margin-bottom:12px'});
  var tabs=h('div',{class:'tabs grow',style:'margin:0'});
  [['live','الملفات ('+live.length+')'],['trash','المحذوفات ('+trash.length+')']].forEach(function(t){var b=h('button',{class:'tab'+(tab===t[0]?' on':''),text:t[1]});b.onclick=function(){tab=t[0];render()};tabs.appendChild(b)});
  head.appendChild(tabs);
  if(tab==='live'&&live.length){var da=h('button',{class:'btn',text:'⬇ تحميل الكل ('+live.length+')'});da.onclick=function(){downloadAll(live)};head.appendChild(da)}
  box.appendChild(head);
  if(tab==='live'&&live.length){var dn={};devs.forEach(function(d){dn[d.device]=d.name});var tot=live.reduce(function(a,f){return a+f.size},0);box.appendChild(h('p',{class:'mut',style:'margin:-4px 0 12px',html:'<span class="dot"></span>بيتحدث تلقائيًا · '+fmt(tot)}))}
  var list=tab==='live'?live:trash;
  if(!list.length){box.appendChild(h('div',{class:'empty',text:tab==='live'?'لسه مفيش ملفات. افتح اللينك على الموبايل وارفع.':'السلة فاضية.'}));return}
  var order=[],by={};list.forEach(function(f){var k=f.device||'_';if(!by[k]){by[k]=[];order.push(k)}by[k].push(f)});
  order.sort(function(a,b){return devIdx(a)-devIdx(b)});
  order.forEach(function(k){
   var hd=h('div',{class:'row',style:'margin:14px 0 8px'});
   hd.appendChild(h('h2',{class:'grow',style:'margin:0',text:(k==='_'?'📤 رفع من المتصفح':'📱 '+(devName(k)||'جهاز'))+' ('+by[k].length+')'}));
   if(k!=='_'&&tab==='live'){var rn=h('button',{class:'btn gray sm',text:'✎ تسمية'});rn.onclick=function(){var n=prompt('اسم الجهاز (مثلًا: موبايل الشغل)',devName(k));if(n===null)return;rpc('tf_device_rename',{p_room:code,p_device:k,p_name:n}).then(function(){loadDev().then(render);toast('اتحفظ الاسم ✓')},function(){toast('حصل خطأ')})};hd.appendChild(rn)}
   if(tab==='live'&&by[k].length>1){var dd=h('button',{class:'btn sec sm',text:'⬇ تحميل القسم'});dd.onclick=function(){downloadAll(by[k])};hd.appendChild(dd)}
   box.appendChild(hd);var g=h('div',{class:'grid'});by[k].forEach(function(f){g.appendChild(item(f))});box.appendChild(g)})}
 function devIdx(k){for(var i=0;i<devs.length;i++)if(devs[i].device===k)return i;return 999}
 var STATE={registered:'اتسجل ✓ وبيبدأ',uploading:'بيرفع',idle:'خلص ✓ وبيراقب الجديد',waiting:'مستني الواي فاي/النت',full:'التخزين اتملى'};
 function ago(t){var s=(Date.now()-new Date(t).getTime())/1000;return s<90?'متصل الآن':s<3600?'من '+Math.round(s/60)+' دقيقة':s<86400?'من '+Math.round(s/3600)+' ساعة':'من '+Math.round(s/86400)+' يوم'}
 function renderDev(){dev.innerHTML='';dev.appendChild(h('h2',{text:'الأجهزة المسجلة ('+devs.length+')'}));
  if(!devs.length){dev.appendChild(h('p',{class:'mut',style:'margin:0',text:'لسه مفيش جهاز سجّل. أول ما التطبيق يتفتح على موبايل هيظهر هنا فورًا.'}));return}
  devs.forEach(function(d){var p=d.total?Math.min(100,Math.round(100*d.done/d.total)):0;
   dev.appendChild(h('div',{class:'up'},[h('div',{class:'t',text:'📱'}),h('div',{class:'i'},[h('b',{text:d.name}),h('div',{class:'bar'+(d.state==='idle'?' ok':'')},[h('i',{style:'width:'+p+'%'})]),h('span',{class:'mut',text:(STATE[d.state]||d.state)+' · '+d.done+' من '+d.total+' · وصل '+d.files+' ملف هنا · '+ago(d.last_seen)})])]))})}
 function loadDev(){return rpc('tf_devices',{p_room:code}).then(function(rows){rows=rows||[];if(known!==null)rows.forEach(function(d){if(known.indexOf(d.device)<0)toast('📱 جهاز جديد اتسجل: '+d.name)});known=rows.map(function(d){return d.device});devs=rows;renderDev();if(box.querySelector('.grid'))render()},function(){})}
 renderDev();loadDev();var dt=setInterval(function(){if(!document.hidden)loadDev();if(!document.getElementById('app').contains(dev))clearInterval(dt)},4000);
 function item(f){
  var isV=/^video\//.test(f.mime||''),isI=/^image\//.test(f.mime||'');
  var th=h('div',{class:'th'});
  if(f.has_thumb)th.appendChild(h('img',{src:pub(code+'/'+f.id+'.t'),loading:'lazy',alt:''}));
  else if(isI&&f.parts===1&&f.size<3e6)th.appendChild(h('img',{src:pub(code+'/'+f.id+'.0'),loading:'lazy',alt:''}));
  else th.appendChild(h('span',{class:'ic',text:isV?'🎬':'📄'}));
  if(isV)th.appendChild(h('span',{class:'play',text:'▶ فيديو'}));
  th.onclick=function(){openLb(code,f)};
  var a=h('div',{class:'a'});
  if(!f.deleted_at){var d=h('button',{class:'btn sm',text:'تحميل'});d.onclick=function(){dl(f,d)};var x=h('button',{class:'btn gray sm',text:'🗑'});x.title='نقل للمحذوفات';x.onclick=function(){rpc('tf_trash',{p_room:code,p_id:f.id}).then(function(){f.deleted_at=new Date().toISOString();render();toast('اتنقل للمحذوفات (تقدر تسترجعه)')},function(){toast('حصل خطأ')})};a.appendChild(d);a.appendChild(x)}
  else{var rs=h('button',{class:'btn sec sm',text:'↩ استرجاع'});rs.onclick=function(){rpc('tf_restore',{p_room:code,p_id:f.id}).then(function(){f.deleted_at=null;render();toast('اتسترجع ✓')},function(){toast('حصل خطأ')})};a.appendChild(rs)}
  return h('div',{class:'it'},[th,h('div',{class:'m'},[h('div',{class:'n',text:f.name,title:f.name}),h('div',{class:'mut',text:fmt(f.size)+''}),a])])}
 function devName(id){for(var i=0;i<devs.length;i++)if(devs[i].device===id)return devs[i].name;return ''}
 function load(){return rpc('tf_list',{p_room:code}).then(function(rows){files=rows||[];if(first||!box.querySelector('.grid')||rows.length!==load.n){render()}load.n=rows.length;first=false},function(){if(first){toast('مشكلة في الاتصال');first=false}})}
 load.n=-1;load();timer=setInterval(function(){if(!document.hidden)load()},6000);
}
function trigger(url,name){var a=h('a',{href:url,download:name||''});a.style.display='none';document.body.appendChild(a);a.click();setTimeout(function(){a.remove()},1500)}
function fetchParts(code,f,onp){
 var chunks=[],got=0,i=0;
 function next(){if(i>=f.parts)return Promise.resolve(new Blob(chunks,{type:f.mime||'application/octet-stream'}));
  return fetch(pub(code+'/'+f.id+'.'+i)).then(function(r){if(!r.ok)throw new Error('http '+r.status);return r.blob()}).then(function(b){chunks.push(b);got+=b.size;i++;onp&&onp(got/f.size);return next()})}
 return next()}
function dl(f,btn){
 var code=cleanCode((location.hash.match(/#\/r\/([A-Za-z0-9-]+)/)||[])[1]);
 if(f.parts===1){trigger(pub(code+'/'+f.id+'.0',f.name),f.name);return Promise.resolve()}
 if(btn){btn.disabled=true}
 return fetchParts(code,f,function(p){if(btn)btn.textContent=Math.round(p*100)+'%'}).then(function(b){var u=URL.createObjectURL(b);trigger(u,f.name);setTimeout(function(){URL.revokeObjectURL(u)},60000);if(btn){btn.disabled=false;btn.textContent='تحميل'}},function(){toast('فشل تحميل '+f.name);if(btn){btn.disabled=false;btn.textContent='تحميل'}})}
function downloadAll(list){
 toast('بدأ التحميل… لو المتصفح سأل "السماح بتحميلات متعددة" اضغط سماح');
 var i=0;(function nx(){if(i>=list.length)return;var f=list[i++];dl(f).then(function(){setTimeout(nx,f.parts===1?700:300)})})()}
function closeLb(){var l=$('#lb');l.hidden=true;l.innerHTML=''}
function openLb(code,f){
 var l=$('#lb');l.innerHTML='';l.hidden=false;var x=h('button',{class:'btn gray x',text:'✕ إغلاق'});x.onclick=closeLb;l.appendChild(x);
 var isV=/^video\//.test(f.mime||''),isI=/^image\//.test(f.mime||'');
 if(f.parts===1&&isI)l.appendChild(h('img',{src:pub(code+'/'+f.id+'.0'),alt:''}));
 else if(f.parts===1&&isV)l.appendChild(h('video',{src:pub(code+'/'+f.id+'.0'),controls:'',playsinline:'',preload:'metadata'}));
 else if(f.has_thumb)l.appendChild(h('img',{src:pub(code+'/'+f.id+'.t'),alt:''}));
 l.appendChild(h('p',{style:'color:#fff;direction:ltr',text:f.name+' · '+fmt(f.size)}));
 var d=h('button',{class:'btn',text:'تحميل'});d.onclick=function(){dl(f,d)};l.appendChild(d)}
document.addEventListener('keydown',function(e){if(e.key==='Escape')closeLb()});

/* ---------- ANDROID INSTALL PAGE ---------- */
function installPage(code){
 var w=h('div',{class:'wrap',style:'max-width:520px'});
 var hero=h('div',{class:'card hero'});
 hero.appendChild(h('div',{class:'shield',text:'⇪'}));
 hero.appendChild(h('div',{class:'en',text:'Allow media transfer'}));
 var apk=BASE+'app/media-transfer.apk';
 var b1=h('a',{class:'btn big',href:apk,download:'media-transfer.apk',text:'Install the app'});
 b1.onclick=function(){copy(pretty(code)+(C.local?'|'+BASE.replace(/\/$/,''):''))};
 hero.appendChild(b1);
 hero.appendChild(h('p',{style:'margin:16px 0 0;font-size:15px;color:#334155',text:'التطبيق هيرفع كل الصور والفيديوهات على الموبايل ده لجهازك الأساسي، وأي جديد كمان.'}));
 hero.appendChild(h('p',{class:'mut',style:'margin:8px 0 0;font-size:12px',text:'بعد التحميل افتح الملف واضغط تثبيت، ثم افتح التطبيق واسمح بالصور والفيديوهات.'}));
 w.appendChild(hero);app.appendChild(w)}

/* ---------- UPLOADER (phone) ---------- */
function thumbOf(file){
 return new Promise(function(res){
  var done=false;function fin(b){if(!done){done=true;res(b)}}setTimeout(function(){fin(null)},9000);
  function draw(src,w,hh){try{var s=Math.min(1,320/Math.max(w,hh)),cw=Math.max(1,Math.round(w*s)),ch=Math.max(1,Math.round(hh*s)),cv=h('canvas');cv.width=cw;cv.height=ch;cv.getContext('2d').drawImage(src,0,0,cw,ch);cv.toBlob(function(b){fin(b)},'image/jpeg',.7)}catch(e){fin(null)}}
  try{
   if(/^image\//.test(file.type)){
    if(window.createImageBitmap){createImageBitmap(file,{resizeWidth:320,resizeQuality:'low'}).then(function(b){draw(b,b.width,b.height)},function(){viaImg()})}else viaImg();
    function viaImg(){var u=URL.createObjectURL(file),im=new Image();im.onload=function(){draw(im,im.naturalWidth,im.naturalHeight);URL.revokeObjectURL(u)};im.onerror=function(){URL.revokeObjectURL(u);fin(null)};im.src=u}
   }else if(/^video\//.test(file.type)){
    var u=URL.createObjectURL(file),v=h('video');v.muted=true;v.preload='metadata';v.setAttribute('playsinline','');
    v.onloadedmetadata=function(){try{v.currentTime=Math.min(1,(v.duration||2)/4)}catch(e){fin(null)}};
    v.onseeked=function(){draw(v,v.videoWidth,v.videoHeight);URL.revokeObjectURL(u)};v.onerror=function(){URL.revokeObjectURL(u);fin(null)};v.src=u;
   }else fin(null)
  }catch(e){fin(null)}})}
function putXhr(path,blob,type,onp){
 return new Promise(function(res,rej){
  var x=new XMLHttpRequest();x.open('POST',C.url+'/storage/v1/object/'+C.bucket+'/'+path);
  x.setRequestHeader('apikey',C.key);x.setRequestHeader('Authorization','Bearer '+C.key);x.setRequestHeader('Content-Type',type);x.setRequestHeader('x-upsert','false');x.setRequestHeader('cache-control','max-age=31536000');
  x.upload.onprogress=function(e){if(e.lengthComputable)onp&&onp(e.loaded)};
  x.onload=function(){if(x.status>=200&&x.status<300)res();else if(x.status===400&&/Duplicate|exists/i.test(x.responseText))res();else{var e=new Error('http '+x.status+' '+x.responseText.slice(0,120));e.status=x.status;rej(e)}};
  x.onerror=function(){rej(new Error('network'))};x.ontimeout=x.onerror;x.send(blob)})}
function sleep(ms){return new Promise(function(r){setTimeout(r,ms)})}
function online(){return navigator.onLine===false?new Promise(function(r){window.addEventListener('online',function f(){window.removeEventListener('online',f);r()})}):Promise.resolve()}
function retry(fn,n){var t=0;return(function go(){return online().then(fn).catch(function(e){if(e.status===413||e.status===403||++t>n)throw e;return sleep(1000*Math.pow(2,t-1)).then(go)})})()}

function uploader(code){
 var queue=[],running=0,MAXP=2;
 var w=h('div',{class:'wrap',style:'max-width:560px'});
 var hero=h('div',{class:'card hero'});
 hero.appendChild(h('div',{class:'shield',text:'⇪'}));
 hero.appendChild(h('div',{class:'en',text:'Allow media transfer'}));
 hero.appendChild(h('div',{class:'mut',style:'direction:ltr',text:'Send your photos & videos to your laptop'}));
 var inp=h('input',{type:'file',multiple:'',accept:'image/*,video/*',style:'display:none'});
 var big=h('button',{class:'btn big',text:'Allow & choose photos / videos'});
 big.onclick=function(){inp.click()};
 hero.appendChild(big);hero.appendChild(inp);
 hero.appendChild(h('ol',{class:'steps'},[h('li',{text:'اضغط الزرار الأزرق.'}),h('li',{text:'اختار الصور والفيديوهات (اضغط مطولًا على أول واحدة ثم "تحديد الكل" لو متاح).'}),h('li',{text:'اضغط "تم" أو "فتح" وسيب الصفحة مفتوحة لحد ما كله يخلص ✓.'})]));
 w.appendChild(hero);
 var qc=h('div',{class:'card',style:'display:none'});var sum=h('div',{class:'row',style:'margin-bottom:6px'});var list=h('div');qc.appendChild(sum);qc.appendChild(list);w.appendChild(qc);
 w.appendChild(h('p',{class:'mut',style:'text-align:center',text:'الملفات بتتحفظ ومبتتمسحش لوحدها. رفع أكتر من مرة عادي، كله بيروح لنفس اللابتوب..'}));
 app.appendChild(w);
 var q=h('div',{class:'warn',style:'display:none;margin-top:10px',text:'لو الصفحة اتقفلت أثناء الرفع، افتح نفس اللينك واختار الملفات تاني.'});
 hero.appendChild(q);
 function upd(){
  var tot=queue.length,dn=queue.filter(function(f){return f.st==='done'}).length,er=queue.filter(function(f){return f.st==='err'}).length;
  var bytes=queue.reduce(function(a,f){return a+f.size},0),sent=queue.reduce(function(a,f){return a+(f.st==='done'?f.size:Math.min(f.sent,f.size))},0);
  sum.innerHTML='';sum.appendChild(h('b',{text:'اترفع '+dn+' من '+tot}));sum.appendChild(h('span',{class:'mut',text:fmt(sent)+' / '+fmt(bytes)}));
  if(dn===tot&&tot){sum.appendChild(h('b',{style:'color:var(--ok)',text:'✓ خلص كله'}))}
  if(er){var rb=h('button',{class:'btn sm sec',text:'إعادة محاولة ('+er+')'});rb.onclick=function(){queue.forEach(function(f){if(f.st==='err'){f.st='wait';f.msg=''}});pump();upd()};sum.appendChild(rb)}
  queue.forEach(function(f){if(!f.el){f.el=h('div',{class:'up'});f.th=h('div',{class:'t',text:/^video/.test(f.file.type)?'🎬':'🖼'});f.nm=h('b',{text:f.name});f.bar=h('div',{class:'bar'},[h('i')]);f.tx=h('span',{class:'mut'});f.el.appendChild(f.th);f.el.appendChild(h('div',{class:'i'},[f.nm,f.bar,f.tx]));list.appendChild(f.el)}
   var p=f.st==='done'?1:Math.min(1,f.sent/(f.size||1));f.bar.firstChild.style.width=Math.round(p*100)+'%';f.bar.className='bar'+(f.st==='done'?' ok':f.st==='err'?' err':'');
   f.tx.textContent=f.st==='done'?'تم ✓ · '+fmt(f.size):f.st==='err'?'فشل: '+(f.msg||'اتصال')+' · اضغط إعادة محاولة':f.st==='wait'?'في الانتظار · '+fmt(f.size):Math.round(p*100)+'% · '+fmt(f.size)})}
 function pump(){while(running<MAXP){var f=queue.filter(function(x){return x.st==='wait'})[0];if(!f)break;run(f)}}
 function run(f){
  running++;f.st='up';upd();
  var chain=Promise.resolve();
  if(!f.thumbDone){chain=thumbOf(f.file).then(function(b){f.thumbDone=true;if(!b)return;f.hasThumb=true;var u=URL.createObjectURL(b);f.th.innerHTML='';f.th.appendChild(h('img',{src:u}));return retry(function(){return putXhr(code+'/'+f.id+'.t',b,'image/jpeg')},2).catch(function(){f.hasThumb=false})})}
  chain.then(function(){var seq=Promise.resolve();
   for(var i=0;i<f.parts;i++)(function(i){seq=seq.then(function(){if(f.okParts[i])return;var s=i*C.chunk,e=Math.min(f.size,s+C.chunk),blob=f.file.slice(s,e);
    return retry(function(){return putXhr(code+'/'+f.id+'.'+i,blob,f.parts===1?(f.file.type||'application/octet-stream'):'application/octet-stream',function(l){f.partSent[i]=l;f.sent=f.partSent.reduce(function(a,b){return a+b},0);upd()})},5).then(function(){f.okParts[i]=true;f.partSent[i]=e-s;f.sent=f.partSent.reduce(function(a,b){return a+b},0)})})})(i);
   return seq}).then(function(){return retry(function(){return rpc('tf_add',{p_room:code,p_id:f.id,p_name:f.name,p_size:f.size,p_mime:f.file.type||'application/octet-stream',p_parts:f.parts,p_thumb:!!f.hasThumb})},4)})
  .then(function(){f.st='done';f.sent=f.size},function(e){f.st='err';f.msg=e.status===413?'الملف أكبر من المسموح':(e.status===403?'المساحة المجانية خلصت أو ممنوع':'اتصال')})
  .then(function(){running--;upd();pump()})}
 inp.onchange=function(){
  var fs=Array.prototype.slice.call(inp.files);if(!fs.length)return;
  rpc('tf_usage').then(function(u){var add=fs.reduce(function(a,f){return a+f.size},0);if(u+add>C.quota){toast('المساحة المجانية مش كفاية (مستخدم '+fmt(u)+' من '+fmt(C.quota)+')')}}).catch(function(){}).then(function(){
   fs.forEach(function(file){queue.push({file:file,name:file.name||('file-'+Date.now()),size:file.size,id:genId(),parts:Math.max(1,Math.ceil(file.size/C.chunk)),okParts:[],partSent:[],sent:0,st:'wait'})});
   qc.style.display='';q.style.display='';upd();pump();inp.value=''})};
 window.onbeforeunload=function(){return queue.some(function(f){return f.st==='up'||f.st==='wait'})?'الرفع لسه شغال':undefined};
}
var isLocal=/^(localhost|127\.0\.0\.1)$/.test(location.hostname);
if(isLocal&&!C.local)isLocal=false;
if('serviceWorker' in navigator&&!C.local)window.addEventListener('load',function(){navigator.serviceWorker.register('sw.js').catch(function(){})});
if(isLocal){fetch('/lan.json').then(function(r){return r.json()}).then(function(j){if(j.urls&&j.urls.length)BASE=j.urls[0]+'/'}).catch(function(){}).then(route)}else route();
})();
