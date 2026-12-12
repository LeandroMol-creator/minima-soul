(async()=>{
 const $=s=>document.querySelector(s),audio=$('audio'),list=$('#tracks'),status=$('#playback-status');
 let tracks=[],current=0,counts={},showPlays=true,selection=0,finished=false,coverVersion=0;
 const counter=new PlayCounter(audio,id=>MS.rpc('begin_play',{p_track:id}),ticket=>MS.rpc('finish_play',{p_ticket:ticket}),(id,total)=>{counts[id]=total;render();});
 function render(){list.replaceChildren(...tracks.map((t,i)=>{const li=document.createElement('li'),b=document.createElement('button'),n=document.createElement('small'),name=document.createElement('span'),right=document.createElement('small');b.type='button';b.setAttribute('aria-current',String(i===current));b.setAttribute('aria-label',`${i===current&&!audio.paused?'Pausar':'Ouvir'} ${t.title}`);n.textContent=i===current&&!audio.paused?'Ⅱ':String(i+1).padStart(2,'0');name.textContent=t.title;if(showPlays){const p=document.createElement('span');p.className='play-number';p.textContent=`${counts[t.id]||0} ${counts[t.id]===1?'play':'plays'}`;name.append(p);}const d=Math.round(t.duration||0);right.textContent=`${Math.floor(d/60)}:${String(d%60).padStart(2,'0')}`;b.append(n,name,right);b.onclick=()=>{if(i===current&&!audio.paused)audio.pause();else select(i,true);};li.append(b);return li;}));$('#previous').disabled=current===0;$('#next').disabled=current>=tracks.length-1;$('#track-count').textContent=`${tracks.length} ${tracks.length===1?'faixa':'faixas'}`;$('#now-label').textContent=`${audio.paused?'SELECIONADA':'EM ESCUTA'} / ${String(current+1).padStart(2,'0')}`;}
 async function loadCover(t){
  const version=++coverVersion,art=$('.art'),image=$('#cover-image');
  image.hidden=true;image.removeAttribute('src');art.classList.remove('has-cover');art.classList.add('is-loading');
  const paths=[...new Set([t.cover_display_path,t.cover_path].filter(Boolean))];
  for(const path of paths){
   try{
    const src=await MS.asset(path);if(version!==coverVersion)return;if(!src)continue;
    const decoded=new Image();decoded.src=src;await decoded.decode();
    if(version!==coverVersion)return;
    image.src=src;image.alt='Capa de '+t.title;image.hidden=false;art.classList.add('has-cover');art.classList.remove('is-loading');return;
   }catch(e){if(version!==coverVersion)return;}
  }
  if(version===coverVersion)art.classList.remove('is-loading');
 }
 async function select(i,play=false){if(!tracks[i])return;status.textContent='';const seq=++selection;
  if(i!==current||!audio.dataset.loaded){audio.pause();current=i;finished=false;const t=tracks[i];counter.reset(t.id);$('h1').textContent=t.title;$('.art-title').textContent=t.title;$('.quote').textContent=t.subtitle?`“${t.subtitle}”`:'';$('.lyrics').textContent=t.lyrics;$('.player-label span').textContent='MINIMA SOUL — '+t.title.toUpperCase();audio.setAttribute('aria-label','Ouvir '+t.title+' de Minima Soul');$('.release').setAttribute('aria-label','Música '+t.title);$('.art').setAttribute('aria-label','Capa de '+t.title);void loadCover(t);try{const src=await MS.asset(t.audio_path);if(seq!==selection)return;audio.src=src;audio.dataset.loaded='true';}catch(e){status.textContent='Não foi possível carregar a faixa. Tente novamente.';audio.dataset.loaded='';render();return;}}
  if(finished){counter.reset(tracks[current].id);audio.currentTime=0;finished=false;}
  if(play)try{await audio.play();}catch{status.textContent='Toque no play para continuar.';}render();
 }
 $('#previous').onclick=()=>select(current-1,true);$('#next').onclick=()=>select(current+1,true);
 audio.addEventListener('ended',()=>{finished=true;if(current+1<tracks.length)select(current+1,true);else{status.textContent='Fim da lista de músicas.';render();}});
 audio.addEventListener('play',()=>{if(finished){counter.reset(tracks[current].id);finished=false;}render();});audio.addEventListener('pause',render);
 audio.addEventListener('error',()=>{status.textContent='Não foi possível carregar esta música.';});
 try{const [catalog,settings,plays]=await Promise.all([MS.call('/rest/v1/tracks?select=*&published=eq.true&order=position.asc,created_at.asc'),MS.call('/rest/v1/site_settings?id=eq.1&select=*'),MS.call('/rest/v1/play_counts?select=*')]);tracks=catalog;showPlays=settings[0]?.show_plays!==false;if(settings[0])$('.about p').textContent=settings[0].about;plays.forEach(p=>counts[p.track_id]=p.plays);if(!tracks.length){$('.release').hidden=true;$('.lyrics-section').hidden=true;$('#catalog-message').textContent='Novas músicas em breve.';return;}const initial=select(0);$('.release').hidden=false;$('.lyrics-section').hidden=false;$('#catalog-message').textContent='';await initial;render();}catch{audio.removeAttribute('src');$('#catalog-message').textContent='Não foi possível carregar o catálogo. Atualize a página para tentar novamente.';}
})();
