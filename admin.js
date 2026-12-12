(async()=>{
 const $=s=>document.querySelector(s),message=$('#message');let tracks=[],editing=null,counts={},busy=false,dirty=false,previewVersion=0,objectURLs=[];
 function say(t,error=false){message.textContent=t;message.classList.toggle('error',error);}
 function lock(v){busy=v;document.querySelectorAll('button').forEach(b=>b.disabled=v);}
 const query=(path,opts={})=>MS.call('/rest/v1/'+path,{...opts,auth:true});
 function render(){const list=$('#admin-tracks');list.replaceChildren(...tracks.map(t=>{const li=document.createElement('li'),b=document.createElement('button'),name=document.createElement('span'),info=document.createElement('small');b.type='button';b.setAttribute('aria-current',String(editing?.id===t.id));name.textContent=t.title;info.textContent=`${t.published?'Publicada':'Rascunho'} · ordem ${t.position} · ${counts[t.id]||0} plays`;b.append(name,info);b.onclick=()=>edit(t);li.append(b);return li;}));$('#catalog-summary').textContent=`${tracks.length} músicas cadastradas · ${tracks.filter(t=>t.published).length} publicadas`;}
 async function refresh(){[tracks,counts]=await Promise.all([query('tracks?select=*&order=position.asc,created_at.asc'),query('play_counts?select=*')]);counts=Object.fromEntries(counts.map(x=>[x.track_id,x.plays]));render();}
 function previewText(){$('#preview-title').textContent=$('#title').value||'Nome da música';$('#preview-subtitle').textContent=$('#subtitle').value?'“'+$('#subtitle').value+'”':'';$('#preview-lyrics').textContent=$('#lyrics').value;}
 async function previewMedia(){const version=++previewVersion;objectURLs.forEach(URL.revokeObjectURL);objectURLs=[];$('#preview-audio').pause();const a=$('#audio-file').files[0],c=$('#cover-file').files[0];try{const audio=a?URL.createObjectURL(a):editing?.audio_path?await MS.asset(editing.audio_path,true):null;if(a)objectURLs.push(audio);const cover=$('#remove-cover').checked?null:c?URL.createObjectURL(c):editing?.cover_path?await MS.asset(editing.cover_path,true):null;if(c&&cover)objectURLs.push(cover);if(version!==previewVersion)return;if(audio)$('#preview-audio').src=audio;else $('#preview-audio').removeAttribute('src');$('#preview-cover').hidden=!cover;if(cover)$('#preview-cover').src=cover;}catch(e){say('Prévia indisponível: '+e.message,true);}}
 async function edit(t){if(busy)return;if(dirty&&!confirm('Descartar as alterações ainda não salvas?'))return;editing=t;$('#track-form').reset();$('#editor-heading').textContent=t?'Editar música':'Nova música';for(const key of ['title','subtitle','lyrics','position'])$('#'+key).value=t?.[key]??(key==='position'?Math.max(0,...tracks.map(x=>x.position))+1:'');$('#published').checked=t?.published||false;$('#audio-hint').textContent=t?'Áudio já cadastrado. Envie outro MP3 apenas para substituí-lo.':'Selecione um MP3 de até 20 MB.';dirty=false;render();previewText();await previewMedia();}
 async function showDashboard(){if(!await query('rpc/is_site_admin',{method:'POST',body:{}}))throw Error('Este usuário não está autorizado a administrar o site.');const settings=await query('site_settings?id=eq.1&select=*');$('#about').value=settings[0]?.about||'';$('#show-plays').checked=settings[0]?.show_plays!==false;await refresh();$('#login-section').hidden=true;$('#dashboard').hidden=false;$('#logout').hidden=false;await edit(null);}
 $('#login-form').onsubmit=async e=>{e.preventDefault();lock(true);say('Entrando…');try{await MS.login($('#email').value.trim(),$('#password').value);$('#password').value='';await showDashboard();say('');}catch(e){say('Não foi possível entrar: '+e.message,true);}finally{lock(false);}};
 $('#logout').onclick=async()=>{if(dirty&&!confirm('Sair sem salvar as alterações?'))return;await MS.logout();location.reload();};
 $('#new-track').onclick=()=>edit(null);
 $('#track-form').addEventListener('input',()=>{dirty=true;previewText();});
 ['#audio-file','#cover-file','#remove-cover'].forEach(s=>$(s).addEventListener('change',previewMedia));
 async function reduced(file,size,quality){
  const url=URL.createObjectURL(file);
  try{
   const img=new Image();img.src=url;await img.decode();
   const scale=Math.min(1,size/Math.max(img.naturalWidth,img.naturalHeight));
   const canvas=document.createElement('canvas');canvas.width=Math.max(1,Math.round(img.naturalWidth*scale));canvas.height=Math.max(1,Math.round(img.naturalHeight*scale));
   const ctx=canvas.getContext('2d');ctx.imageSmoothingQuality='high';ctx.drawImage(img,0,0,canvas.width,canvas.height);
   const blob=await new Promise((resolve,reject)=>canvas.toBlob(b=>b?resolve(b):reject(Error('Não foi possível reduzir a capa.')),'image/webp',quality));
   if(blob.type!=='image/webp')throw Error('O navegador não suporta criação de WebP. Use Chrome ou Edge.');
   return new File([blob],size+'.webp',{type:'image/webp'});
  }finally{URL.revokeObjectURL(url);}
 }
 async function optimized(file,uploaded){
  const [thumb,display]=await Promise.all([reduced(file,128,.82),reduced(file,800,.86)]);
  const thumbPath=await MS.upload(thumb);uploaded.push(thumbPath);
  const displayPath=await MS.upload(display);uploaded.push(displayPath);
  return {cover_thumb_path:thumbPath,cover_display_path:displayPath};
 }
 const batch=document.createElement('button');batch.type='button';batch.textContent='Otimizar capas existentes';$('#catalog-summary').after(batch);
 batch.onclick=async()=>{
  if(busy)return;
  if(dirty){say('Salve ou descarte as alterações antes de otimizar.',true);return;}
  const pending=tracks.filter(t=>t.cover_path&&(!t.cover_thumb_path||!t.cover_display_path));
  if(!pending.length){say('Todas as capas já estão otimizadas.');return;}
  lock(true);let done=0,failed=[];
  try{
   for(const t of pending){
    say('Otimizando '+(done+failed.length+1)+' de '+pending.length+': '+t.title);
    const uploaded=[];let committed=false;
    try{
     const url=await MS.asset(t.cover_path,true);const response=await fetch(url);
     if(!response.ok)throw Error('Capa indisponível');
     const data=await optimized(await response.blob(),uploaded);
     const rows=await query('tracks?id=eq.'+t.id+'&cover_path=eq.'+encodeURIComponent(t.cover_path),{method:'PATCH',body:data,headers:{Prefer:'return=representation'}});
     if(!rows.length)throw Error('Capa alterada durante a operação');
     committed=true;done++;
    }catch(e){
     if(!committed&&uploaded.length)try{await MS.call('/storage/v1/object/music',{method:'DELETE',auth:true,body:{prefixes:uploaded}});}catch{}
     failed.push(t.title);
    }
   }
   await refresh();say(done+' capas otimizadas.'+(failed.length?' Falhas: '+failed.join(', ')+'. Tente novamente.':''),!!failed.length);
  }catch(e){say(e.message,true);}finally{lock(false);}
 };
 function duration(file){return new Promise((resolve,reject)=>{const a=new Audio(),url=URL.createObjectURL(file),timer=setTimeout(()=>{URL.revokeObjectURL(url);reject(Error('Não foi possível ler o MP3.'));},15000);a.onloadedmetadata=()=>{clearTimeout(timer);URL.revokeObjectURL(url);Number.isFinite(a.duration)?resolve(a.duration):reject(Error('Duração do MP3 inválida.'));};a.onerror=()=>{clearTimeout(timer);URL.revokeObjectURL(url);reject(Error('Arquivo de áudio inválido.'));};a.src=url;});}
 $('#track-form').onsubmit=async e=>{e.preventDefault();if(busy)return;const audio=$('#audio-file').files[0],cover=$('#cover-file').files[0];if(!editing&&!audio){say('Selecione o MP3 da música.',true);return;}if(!editing&&tracks.length>=40){say('O catálogo está configurado para até 40 músicas.',true);return;}if(audio&&!/\.mp3$/i.test(audio.name)){say('Selecione um arquivo MP3.',true);return;}if(cover&&!/\.(png|jpe?g|webp)$/i.test(cover.name)){say('Selecione uma capa JPG, PNG ou WebP.',true);return;}lock(true);say('Salvando… Aguarde o envio dos arquivos.');const uploaded=[];let committed=false;try{const data={title:$('#title').value.trim(),subtitle:$('#subtitle').value.trim(),lyrics:$('#lyrics').value,position:Number($('#position').value),published:$('#published').checked,audio_path:editing?.audio_path,cover_path:$('#remove-cover').checked?null:editing?.cover_path||null,cover_thumb_path:$('#remove-cover').checked?null:editing?.cover_thumb_path||null,cover_display_path:$('#remove-cover').checked?null:editing?.cover_display_path||null,duration:editing?.duration||0};if(!data.title)throw Error('Preencha o nome da música.');if(audio){data.duration=await duration(audio);data.audio_path=await MS.upload(audio);uploaded.push(data.audio_path);}if(cover&&!$('#remove-cover').checked){data.cover_path=await MS.upload(cover);uploaded.push(data.cover_path);Object.assign(data,await optimized(cover,uploaded));}const rows=await query('tracks'+(editing?'?id=eq.'+editing.id:''),{method:editing?'PATCH':'POST',body:data,headers:{Prefer:'return=representation'}});committed=true;dirty=false;await refresh();lock(false);await edit(rows[0]);say(data.published?'Música salva e publicada.':'Rascunho salvo. A música não aparece na lista pública.');}catch(e){if(!committed&&uploaded.length)try{await MS.call('/storage/v1/object/music',{method:'DELETE',auth:true,body:{prefixes:uploaded}});}catch{}say((committed?'A música foi salva, mas não foi possível atualizar a lista. Recarregue o painel. ':'Não foi possível salvar: ')+e.message,true);}finally{lock(false);}};
 $('#settings-form').onsubmit=async e=>{e.preventDefault();lock(true);try{await query('site_settings?id=eq.1',{method:'PATCH',body:{about:$('#about').value,show_plays:$('#show-plays').checked}});say('Apresentação e preferência de plays salvas.');}catch(e){say(e.message,true);}finally{lock(false);}};
 window.addEventListener('beforeunload',e=>{if(dirty){e.preventDefault();e.returnValue='';}});
 if(MS.hasSession())try{await showDashboard();}catch(e){say(e.message,true);}
})();
