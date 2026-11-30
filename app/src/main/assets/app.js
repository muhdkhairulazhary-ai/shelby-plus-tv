'use strict';
const $=id=>document.getElementById(id);
let token=sessionStorage.getItem('shelby-token')||'', state=null, toastTimer;
function notify(text,error=false){const t=$('toast');t.textContent=text;t.classList.toggle('error',error);t.hidden=false;clearTimeout(toastTimer);toastTimer=setTimeout(()=>t.hidden=true,5500);}
async function api(path,body,raw=false){
 const headers={};if(token)headers.Authorization='Bearer '+token;if(body!==undefined&&!raw)headers['Content-Type']='application/json';
 const response=await fetch(path,{method:body===undefined?'GET':'POST',headers,body:body===undefined?undefined:raw?body:JSON.stringify(body),cache:'no-store',signal:AbortSignal.timeout?AbortSignal.timeout(30000):undefined});
 let data;try{data=await response.json();}catch{throw Error('Jawapan TV tidak sah. Cuba semula.');}
 if(response.status===401){token='';sessionStorage.removeItem('shelby-token');showPair();}
 if(!response.ok)throw Error(data.error||'Permintaan gagal');return data;
}
function showPair(){$('pair').hidden=false;$('dashboard').hidden=true;}
function node(tag,text,className){const n=document.createElement(tag);if(text!==undefined)n.textContent=text;if(className)n.className=className;return n;}
function button(text,action,secondary=false){const b=node('button',text,secondary?'secondary':'');b.type='button';b.addEventListener('click',()=>run(action,b));return b;}
async function run(action,control){try{if(control)control.disabled=true;await action();await refresh();}catch(e){notify(e.message,true);}finally{if(control)control.disabled=false;}}
async function config(data){await api('/api/config',data);notify('Tetapan disimpan pada TV.');}
function fillProfile(p){$('profile-id').value=p?.id||'';$('profile-name').value=p?.name||'';$('profile-age').value=p?.age||7;$('profile-minutes').value=p?.minutes||60;}
function draw(s){
 state=s;$('pair').hidden=true;$('dashboard').hidden=false;$('connection').textContent='TV tersambung';
 const p=s.profiles.find(p=>p.id===s.active)||s.profiles[0];const total=(p.minutes+(p.bonus||0))*60000;const left=Math.max(0,total-(p.usedMs||0));
 $('subtitle').textContent='Urus TV keluarga kau dari iPhone. Semua data kekal pada TV.';$('remaining').textContent=Math.ceil(left/60000)+' min';$('used').textContent=Math.floor((p.usedMs||0)/60000)+' min digunakan / '+(p.minutes+(p.bonus||0))+' min';$('meter-fill').style.width=Math.min(100,(p.usedMs||0)/total*100)+'%';$('child-name').textContent=p.name;$('child-detail').textContent=p.age+' tahun · '+p.minutes+' min sehari';$('monitor-warning').hidden=s.monitor;
 const profiles=$('profiles');profiles.replaceChildren();for(const child of s.profiles){const b=button(child.name,async()=>{await config({action:'select',id:child.id});fillProfile(child);});b.classList.toggle('selected',child.id===s.active);profiles.append(b);}
 if(!$('profile-id').value&&document.activeElement?.form?.id!=='profile-form')fillProfile(p);
 if(!document.activeElement?.closest('#bedtime-form')){$('bed-enabled').checked=s.bedEnabled;$('bed-start').value=s.bedStart;$('bed-end').value=s.bedEnd;}
 const requests=$('requests');requests.replaceChildren();const pending=s.requests.filter(r=>r.status==='pending');if(!pending.length)requests.append(node('p','Tiada permintaan baharu.','muted'));
 for(const r of pending){const row=node('div',undefined,'row');row.append(node('strong',r.name+' · +15 minit'));const actions=node('div',undefined,'actions');for(const [text,approve]of[['Luluskan',true],['Tolak',false]])actions.append(button(text,()=>config({action:'request',id:r.id,approve}),!approve));row.append(actions);requests.append(row);}
 const appList=$('app-list');if(!appList.contains(document.activeElement)){appList.replaceChildren();for(const app of s.apps){const row=node('article',undefined,'card app-row');row.append(node('h3',app.name),node('span',app.package,'package'));const switches=node('div',undefined,'app-switches');for(const [key,label]of[['enabled','Dikawal'],['quiz','Kuiz'],['locked','Kunci']]){const wrap=node('label',undefined,'toggle');const check=document.createElement('input');check.type='checkbox';check.checked=app.rule[key]??(key==='quiz');wrap.append(check,node('span',label));check.addEventListener('change',()=>run(async()=>{app.rule[key]=check.checked;await config({action:'rule',package:app.package,enabled:!!app.rule.enabled,quiz:app.rule.quiz??true,locked:!!app.rule.locked});},check));switches.append(wrap);}row.append(switches);appList.append(row);}}
 const prayer=s.prayer;const times=$('prayer-times');times.replaceChildren();if(prayer.today)for(const [key,name]of[['fajr','Subuh'],['dhuhr','Zohor'],['asr','Asar'],['maghrib','Maghrib'],['isha','Isyak']]){const tile=node('div');tile.append(node('span',name),node('strong',prayer.today[key].slice(0,5)));times.append(tile);}
 const date=prayer.today?.date||'Jadual hari ini belum tersedia';$('prayer-status').textContent=date+' · '+(prayer.zone||'Pilih zon')+' · '+(prayer.exact?'Penggera tepat tersedia':'Izin penggera tepat belum diberi');if(document.activeElement!==$('zone')&&!$('zone').value)$('zone').value=prayer.zone||'';
 $('audio-status').textContent=prayer.audio?'Audio azan tersedia pada TV.':'Belum ada audio. Import fail sebelum menghidupkan azan.';$('azan-enabled').checked=prayer.enabled;
 const select=$('launch-app');if(document.activeElement!==select){const chosen=select.value;select.replaceChildren();for(const app of s.apps){const option=node('option',app.name);option.value=app.package;select.append(option);}if(chosen)select.value=chosen;}
 const messages=$('messages');messages.replaceChildren();for(const m of [...s.messages].reverse().slice(0,5)){const row=node('div',undefined,'row');row.append(node('p',m.text),node('span',m.read?'Dibaca':'Belum dibaca','muted'));messages.append(row);}
}
async function refresh(){if(!token)return;try{draw(await api('/api/state'));}catch(e){$('connection').textContent='TV tidak tersambung';throw e;}}
$('pair-form').addEventListener('submit',e=>{e.preventDefault();run(async()=>{const r=await api('/api/pair',{code:$('code').value.trim()});token=r.token;sessionStorage.setItem('shelby-token',token);$('code').value='';notify('iPhone berjaya dipadankan.');},e.submitter);});
document.querySelectorAll('[data-tab]').forEach(b=>b.addEventListener('click',()=>{document.querySelectorAll('[data-tab]').forEach(n=>n.classList.toggle('active',n===b));document.querySelectorAll('.tab-content').forEach(n=>n.hidden=n.id!==b.dataset.tab);}));
$('profile-form').addEventListener('submit',e=>{e.preventDefault();run(()=>config({action:'profile',id:$('profile-id').value,name:$('profile-name').value,age:Number($('profile-age').value),minutes:Number($('profile-minutes').value)}),e.submitter);});
$('new-profile').addEventListener('click',()=>{fillProfile(null);$('profile-name').focus();});
$('bedtime-form').addEventListener('submit',e=>{e.preventDefault();run(()=>config({action:'bedtime',enabled:$('bed-enabled').checked,start:$('bed-start').value,end:$('bed-end').value}),e.submitter);});
$('zone-form').addEventListener('submit',e=>{e.preventDefault();run(async()=>{await api('/api/prayer',{zone:$('zone').value.trim().toUpperCase()});notify('Jadual JAKIM disimpan pada TV.');},e.submitter);});
$('upload-audio').addEventListener('click',e=>run(async()=>{const file=$('audio').files[0];if(!file)throw Error('Pilih fail audio dahulu.');if(file.size>5*1024*1024)throw Error('Maksimum 5 MB.');await api('/api/audio',file,true);notify('Audio disimpan pada TV.');},e.currentTarget));
$('azan-enabled').addEventListener('change',e=>run(()=>api('/api/prayer',{enabled:e.target.checked}),e.target));
$('test-azan').addEventListener('click',e=>run(()=>api('/api/azan-test',{}),e.currentTarget));$('stop-azan').addEventListener('click',e=>run(()=>api('/api/azan-stop',{}),e.currentTarget));
document.querySelectorAll('[data-remote]').forEach(b=>b.addEventListener('click',()=>run(()=>api('/api/remote',{action:b.dataset.remote}),b)));
$('launch').addEventListener('click',e=>run(()=>api('/api/remote',{action:'launch',package:$('launch-app').value}),e.currentTarget));
$('message-form').addEventListener('submit',e=>{e.preventDefault();run(async()=>{await api('/api/message',{text:$('message').value});$('message').value='';notify('Mesej dihantar ke TV.');},e.submitter);});
$('disconnect').addEventListener('click',()=>{token='';sessionStorage.removeItem('shelby-token');showPair();notify('Padanan dilupakan di iPhone. Batalkan token juga dari TV jika perlu.');});
setInterval(()=>{if(!document.hidden&&token)refresh().catch(()=>{});},5000);if(token)refresh().catch(e=>notify(e.message,true));
