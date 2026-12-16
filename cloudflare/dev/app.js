'use strict';
const $=id=>document.getElementById(id);
const db="https://tjfsmxzygsuulqcrbrwf.supabase.co", key="sb_publishable_JPScwkurMEBYHUKFMgkUWw_huDL9q_s";
const sets={artists:["Artistas","artista"],albums:["Álbuns","álbum"],tracks:["Músicas","música"]};
const data={artists:[],albums:[],tracks:[]};
let token="",kind="artists",item={},dirty=false,busy=false,staged=null;
const name=r=>r?.title||r?.name||"";
const parent=(type,id)=>data[type].find(r=>r.id===id);
const artist=r=>parent("artists",r?.artist_id);
const album=r=>parent("albums",r?.album_id);
const albumLabel=r=>[name(r),name(artist(r))].filter(Boolean).join(" · ");
const media=p=>p&&/^[\w-]+\.(webp|png|jpe?g|mp3)$/i.test(p)?"/"+p:"";
const clean=s=>s.normalize("NFD").replace(/[\u0300-\u036f]/g,"").toLowerCase();
const esc=s=>String(s??"").replace(/[&<>"']/g,c=>({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c]));
function note(msg="",bad=false){$("note").textContent=msg;$("note").className=bad?"err":"";}
async function request(path,method="GET",body){
 const upload=path==="/admin/upload";
 const headers=upload?{}:{apikey:key,"Content-Type":"application/json"};
 if(token)headers.Authorization="Bearer "+token;
 if(path.startsWith("/rest/")&&method!=="GET")headers.Prefer="return=representation";
 const res=await fetch((upload?"":db)+path,{method,headers,body:upload?body:JSON.stringify(body),cache:"no-store"});
 const json=await res.json().catch(()=>null);
 if(!res.ok)throw Error(json?.code==="23505"?"Já existe uma faixa com esse número no álbum.":res.status===401?"Sessão expirada. Entre novamente.":res.status===403?"Acesso administrativo necessário.":res.status===429?"Aguarde um minuto e tente novamente.":path.includes("/token")?"Confira e-mail e senha.":json?.message||"Falha ao salvar ou consultar o catálogo.");
 return json;
}
async function run(task){
 if(busy)return;
 busy=true; $("desk").inert=true;$("login").inert=true;$("logout").disabled=true;
 try{await task()}catch(e){note(e.message,true);$("note").scrollIntoView()}
 finally{busy=false;$("desk").inert=false;$("login").inert=false;$("logout").disabled=false;}
}
async function reload(){
 const tables=Object.keys(sets);
 const rows=await Promise.all(tables.map(k=>request("/rest/v1/"+k+"?select=*&order="+(k==="artists"?"name":k==="albums"?"title":"position,track_number"))));
 tables.forEach((k,i)=>data[k]=rows[i]);
}
$("auth").onsubmit=e=>{
 e.preventDefault();
 const credentials=Object.fromEntries(new FormData(e.target));
 e.target.elements.password.value="";
 run(async()=>{
  note("Verificando acesso…");
  try{
   token=(await request("/auth/v1/token?grant_type=password","POST",credentials)).access_token;
   const admins=await request("/rest/v1/site_admins?select=user_id&limit=1");
   if(!admins?.length)throw Error("Conta sem autorização para administrar o catálogo.");
   await reload();
   $("login").hidden=true;$("desk").hidden=$("logout").hidden=false;note();openKind("artists");
  }catch(e){token="";throw e;}
 });
};
function leave(){return !dirty||confirm("Descartar as alterações não salvas?")}
$("logout").onclick=()=>{if(leave())run(async()=>{dirty=false;try{await request("/auth/v1/logout?scope=local","POST")}finally{token="";location.reload()}})};
window.onbeforeunload=e=>{if(dirty||busy){e.preventDefault();e.returnValue=""}};
function openKind(k){
 if(!leave())return;
 kind=k;$("find").value="";$("nav").replaceChildren();
 for(const [id,[label]] of Object.entries(sets)){
  const btn=document.createElement("button");btn.textContent=label+" · "+data[id].length;btn.className=id===kind?"active":"";btn.onclick=()=>openKind(id);$("nav").append(btn);
 }
 $("title").textContent=sets[k][0];$("new").textContent="+ "+(k==="tracks"?"Nova ":"Novo ")+sets[k][1];
 listing();form({});
}
function listing(){
 const root=$("entries");root.replaceChildren();
 for(const row of data[kind]){
  const detail=kind==="artists"?"":kind==="albums"?name(artist(row)):albumLabel(album(row));
  if(!clean(name(row)+" "+detail).includes(clean($("find").value.trim())))continue;
  const active=row.published&&(kind==="artists"||kind==="albums"&&artist(row)?.published||kind==="tracks"&&album(row)?.published&&artist(album(row))?.published&&row.media_ready);
  const btn=document.createElement("button");
  const src=media(row.cover_thumb_path||row.image_path||row.cover_path);
  btn.className="item";
  btn.innerHTML=(src?'<img alt="" loading="lazy" src="'+src+'">':'<div class="thumb"></div>')+'<span>'+esc(name(row))+'<small>'+esc(detail)+'</small></span><b class="'+(active?"on":"")+'">'+(active?"Publicado":row.published?"Oculto":"Rascunho")+'</b>';
  btn.onclick=()=>{if(leave()){form(row);$("editor").scrollIntoView({block:"nearest"})}};root.append(btn);
 }
 if(!root.children.length)root.textContent="Nenhum resultado.";
}
$("find").oninput=listing;
$("new").onclick=()=>{if(leave()){form({});$("editor").scrollIntoView({block:"nearest"})}};
$("cancel").onclick=()=>{if(leave())form(item)};
$("edit").oninput=()=>{dirty=true};
let preview="";
function form(row){
 item=row;dirty=false;staged=null;
 if(preview)URL.revokeObjectURL(preview);
 const track=kind==="tracks",art=kind==="artists",label=sets[kind][1];
 $("heading").textContent=(row.id?"Editar ":track?"Nova ":"Novo ")+label;
 const field=(id,title,attrs="",value=row[id])=>'<label>'+title+'<input name="'+id+'" value="'+esc(value)+'" '+attrs+'></label>';
 const area=(id,title,max)=>'<label>'+title+'<textarea name="'+id+'" rows="5" maxlength="'+max+'">'+esc(row[id])+'</textarea></label>';
 const options=(id,title,entries)=>'<label>'+title+'<select required name="'+id+'"><option value="">Selecione</option>'+entries.map(([v,t])=>'<option value="'+esc(v)+'" '+(row[id]===v?"selected":"")+'>'+esc(t)+'</option>').join("")+'</select></label>';
 let fields=field(art?"name":"title",art?"Nome":"Título","required maxlength=180");
 if(art)fields+=area("bio","Biografia",10000)+field("links","Links oficiais (separe por espaço)","maxlength=2000",(row.links||[]).join(" "));
 else if(track){
  fields+=options("album_id","Álbum e artista",data.albums.map(r=>[r.id,albumLabel(r)]))+field("subtitle","Subtítulo","maxlength=500");
  fields+='<div class="row">'+field("track_number","Nº no álbum","type=number min=1 required",row.track_number||1)+field("position","Ordem geral (inicia em 0)","type=number min=0 required",row.position??Math.max(-1,...data.tracks.map(r=>r.position))+1)+'</div>';
  fields+=area("lyrics","Letra",30000)+field("audio","Áudio MP3 · até 40 MiB",'type=file accept=".mp3,audio/mpeg" '+(row.id?"":"required"));
  if(row.audio_path)fields+='<audio controls preload="none" src="'+media(row.audio_path)+'"></audio>';
 }else fields+=options("artist_id","Artista",data.artists.map(r=>[r.id,r.name]))+options("release_type","Tipo",[["album","Álbum"],["ep","EP"],["single","Single"]])+field("release_date","Lançamento","type=date");
 const src=media(row.cover_display_path||row.cover_path||row.image_path);
 fields+=field("picture",art?"Imagem do artista":"Capa","type=file accept=image/png,image/jpeg,image/webp "+(track&&!src?"required":""))+'<img id="cover" alt="Prévia" '+(src?'src="'+src+'"':'hidden')+'>';
 fields+='<label><input type="checkbox" name="published" '+(row.published?"checked":"")+'> Publicar no catálogo DEV</label><p class="hint">Sem seleção de arquivo, a mídia atual é mantida. Rascunhos ficam fora da lista pública. Quem tiver o endereço de uma mídia poderá acessá-la.</p>';
 $("fields").innerHTML=fields;
 const el=$("edit").elements;
 el.picture.onchange=()=>{
  if(preview)URL.revokeObjectURL(preview);
  const f=el.picture.files[0];preview=f?URL.createObjectURL(f):"";
  $("cover").hidden=!(preview||src);$("cover").src=preview||src;
 };
 if(track&&!row.id)el.album_id.onchange=()=>{el.track_number.value=1+Math.max(0,...data.tracks.filter(t=>t.album_id===el.album_id.value).map(t=>t.track_number))};
}

function duration(file){
 return new Promise((resolve,reject)=>{
  const a=document.createElement("audio"),url=URL.createObjectURL(file);
  function finish(){
   clearTimeout(timer);URL.revokeObjectURL(url);
   if(Number.isFinite(a.duration)&&a.duration>0)resolve(+a.duration.toFixed(3));
   else reject(Error("Não foi possível ler a duração do MP3."));
  }
  const timer=setTimeout(finish,15000);
  a.onloadedmetadata=a.onerror=finish;a.preload="metadata";a.src=url;
 });
}
async function resize(bitmap,size,quality){
 const scale=Math.min(1,size/Math.max(bitmap.width,bitmap.height));
 const canvas=document.createElement("canvas");
 canvas.width=Math.max(1,Math.round(bitmap.width*scale));canvas.height=Math.max(1,Math.round(bitmap.height*scale));
 const ctx=canvas.getContext("2d");ctx.imageSmoothingQuality="high";ctx.drawImage(bitmap,0,0,canvas.width,canvas.height);
 return new Promise((ok,fail)=>canvas.toBlob(b=>b&&b.type==="image/webp"?ok(b):fail(Error("Use um navegador com suporte a WebP.")),"image/webp",quality));
}
$("edit").onsubmit=e=>{
 e.preventDefault();
 const f=new FormData(e.target);
 run(async()=>{
  const track=kind==="tracks",art=kind==="artists";
  const row={published:f.has("published")},files={};
  const title=f.get(art?"name":"title").trim();
  if(!title)throw Error("Informe o nome ou título.");
  let details="";
  if(art){
   row.name=title;row.bio=f.get("bio");row.links=f.get("links").trim().split(/\s+/).filter(Boolean);
   if(!row.links.every(s=>{try{return new URL(s).protocol==="https:"}catch{return false}}))throw Error("Use links completos com https://");
  }else{
   row.title=title;
   if(track){
    row.album_id=f.get("album_id");row.track_number=Number(f.get("track_number"));row.position=Number(f.get("position"));
    row.subtitle=f.get("subtitle");row.lyrics=f.get("lyrics");
    const a=album(row);details=albumLabel(a)+" · Faixa "+row.track_number;
    if(row.published&&(!a?.published||!artist(a)?.published))throw Error("Publique o artista e o álbum primeiro.");
    if(data.tracks.some(t=>t.id!==item.id&&t.album_id===row.album_id&&t.track_number===row.track_number))throw Error("O número da faixa já está em uso neste álbum.");
    const audio=f.get("audio");
    if(audio.size){
     if(audio.size>40*1024*1024||!audio.name.toLowerCase().endsWith(".mp3"))throw Error("Escolha um MP3 de até 40 MiB.");
     row.duration=await duration(audio);files.audio_path=audio;
    }else if(!item.audio_path)throw Error("Escolha o MP3.");
    row.media_ready=true;
   }else{
    row.artist_id=f.get("artist_id");row.release_type=f.get("release_type");row.release_date=f.get("release_date")||null;
    details=name(artist(row))+" · "+row.release_type;
    if(row.published&&!artist(row)?.published)throw Error("Publique o artista primeiro.");
   }
  }
  const pic=f.get("picture");
  if(pic.size){
   if(pic.size>15*1024*1024||!["image/png","image/jpeg","image/webp"].includes(pic.type))throw Error("Escolha PNG, JPEG ou WebP de até 15 MiB.");
   const bitmap=await createImageBitmap(pic);
   try{
    files[art?"image_path":"cover_path"]=await resize(bitmap,track?1600:800,.9);
    if(track){files.cover_thumb_path=await resize(bitmap,128,.82);files.cover_display_path=await resize(bitmap,800,.86)}
   }finally{bitmap.close()}
  }else if(track&&!item.cover_path)throw Error("Escolha a capa da música.");
  let warning="";
  if(!track&&item.id&&item.published!==row.published){
   const count=art?data.albums.filter(a=>a.artist_id===item.id&&a.published).length:data.tracks.filter(t=>t.album_id===item.id&&t.published).length;
   if(count)warning="A mudança de visibilidade também afeta "+count+(art?" álbum(ns) e suas faixas.":" faixa(s).");
  }
  staged={row,files,id:item.id,kind};
  $("review").textContent=[title,details,row.published?"Publicado no DEV":"Rascunho",warning,audioSummary(row),pic.size?pic.name:""].filter(Boolean).join("\n");
  note();$("confirm").showModal();
 });
};
function audioSummary(r){return r.duration?"Novo áudio · "+r.duration+" segundos":""}
$("return").onclick=()=>$("confirm").close();
$("apply").onclick=()=>{
 $("confirm").close();
 if(!staged)return;
 const {row,files,id,kind:table}=staged;
 run(async()=>{
  for(const [field,blob] of Object.entries(files)){
   if(row[field])continue;
   note("Enviando "+(field==="audio_path"?"áudio…":"imagem…"));
   const res=await request("/admin/upload","POST",blob);
   if(!media(res?.path))throw Error("Envio de mídia não confirmado.");
   row[field]=res.path;
  }
  note("Salvando…");
  const result=await request("/rest/v1/"+table+(id?"?id=eq."+id:""),id?"PATCH":"POST",row);
  if(!result?.[0])throw Error("O banco não confirmou o cadastro.");
  dirty=false;staged=null;
  form(result[0]);
  try{await reload();$("find").value="";openKind(table);form(result[0]);note("Cadastro salvo no DEV.")}
  catch{note("Cadastro salvo. Reabra o painel para atualizar a lista.",true)}
  $("note").scrollIntoView();
 });
};
