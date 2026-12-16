const origin="https://minima-soul-dev-media.minimasoul-music.workers.dev";
const api="https://tjfsmxzygsuulqcrbrwf.supabase.co/rest/v1/tracks";
const apikey="sb_publishable_JPScwkurMEBYHUKFMgkUWw_huDL9q_s";
const escapeHtml=s=>String(s).replace(/[&<>"']/g,c=>({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c]));
const image=p=>typeof p==="string"&&/^[a-z0-9_-]+\.(png|webp|jpe?g)$/i.test(p)?origin+"/"+p:null;
async function sharePage(request,env){
  const path=new URL(request.url).pathname;
  if(path==="/.well-known/assetlinks.json"){
    const cert=(env.DEV_SHA256||"").trim().toUpperCase();
    return Response.json(/^(?:[A-F0-9]{2}:){31}[A-F0-9]{2}$/.test(cert)?[{
      relation:["delegate_permission/common.handle_all_urls"],
      target:{namespace:"android_app",package_name:"com.minimasoul.player.dev",sha256_cert_fingerprints:[cert]}
    }]:[],{headers:{"Cache-Control":"no-store"}});
  }
  if(!path.startsWith("/s/"))return null;
  const match=path.match(/^\/s\/(track|artist|album)\/([0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12})$/i);
  if(!match)return new Response("Not found",{status:404});
  const [,kind,id]=match;
  try{
    const {success}=await env.MEDIA_RATE_LIMITER.limit({key:request.headers.get("CF-Connecting-IP")||"unknown"});
    if(!success)return new Response(null,{status:429});
    const params=new URLSearchParams({
      select:"id,title,cover_display_path,cover_path,audio_path,albums!inner(title,cover_path,artists!inner(name,image_path))",
      published:"eq.true",media_ready:"eq.true",order:"position.asc,created_at.asc,id.asc"
    });
    params.set(kind==="artist"?"albums.artist_id":kind==="album"?"album_id":"id","eq."+id);
    const res=await fetch(api+"?"+params,{headers:{apikey}});
    if(!res.ok)throw Error();
    const tracks=await res.json(),t=tracks[0];
    if(!t)return new Response("Not found",{status:404});
    const a=t.albums,artist=a.artists;
    const title=escapeHtml(kind==="artist"?artist.name:kind==="album"?a.title:t.title);
    const desc=escapeHtml(kind==="track"?artist.name+" · "+a.title:artist.name+" · "+tracks.length+" faixa(s)");
    const cover=(kind==="artist"&&image(artist.image_path))||(kind==="album"&&image(a.cover_path))||image(t.cover_display_path)||image(t.cover_path);
    if(!cover)throw Error();
    const items=tracks.map(row=>/^[a-z0-9_-]+\.mp3$/i.test(row.audio_path)?
      '<p>'+escapeHtml(row.title)+'</p><audio controls preload="none" src="'+origin+'/'+row.audio_path+'"></audio>':"").join("");
    const html=`<!doctype html><html lang="pt-BR"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>${title} · Minima Soul</title><meta property="og:title" content="${title}">
<meta property="og:description" content="${desc}"><meta property="og:type" content="website">
<meta property="og:url" content="${origin+path}"><meta property="og:image" content="${cover}">
<meta property="og:image:alt" content="${title}"><style>body{background:#181d1a;color:#e6d7b9;font:18px Georgia;margin:38px auto;width:min(88%,440px)}img,audio{width:100%}h1{margin-bottom:8px}a{display:block;background:#e6d7b9;color:#181d1a;text-align:center;padding:14px;text-decoration:none;border-radius:8px;margin:24px 0}small{letter-spacing:3px}</style></head>
<body><small>MINIMA SOUL</small><p><img src="${cover}" alt="${title}"></p><h1>${title}</h1>${desc}
<a href="minimasouldev://open${path}">Abrir no Minima Soul DEV</a>${items}</body></html>`;
    return new Response(request.method==="HEAD"?null:html,{headers:{"Content-Type":"text/html; charset=utf-8","X-Minima-Share":"1","Cache-Control":"no-store","X-Robots-Tag":"noindex","Content-Security-Policy":"default-src 'none'; img-src 'self'; media-src 'self'; style-src 'unsafe-inline'; base-uri 'none'; frame-ancestors 'none'"}});
  }catch{return new Response("Temporariamente indisponível",{status:503});}
}

export default {
  async fetch(request,env){
    const headers=new Headers({
      "Access-Control-Allow-Origin":"*",
      "Access-Control-Allow-Methods":"GET, HEAD, OPTIONS",
      "Access-Control-Allow-Headers":"Range, If-Range",
      "Access-Control-Expose-Headers":"Content-Length, Content-Range, Accept-Ranges, ETag",
      "Cache-Control":"no-store","X-Content-Type-Options":"nosniff"
    });
    const method=request.method,path=new URL(request.url).pathname;
    if(path==="/admin"||path.startsWith("/admin/"))return admin(request,env,path);
    if(method==="OPTIONS")return new Response(null,{status:204,headers});
    if(!["GET","HEAD"].includes(method))return new Response("Method not allowed",{status:405,headers});
    if(!env.MEDIA_BUCKET||!env.MEDIA_RATE_LIMITER)return new Response("Bindings unavailable",{status:503,headers});
    if(path==="/")return new Response("Minima Soul DEV - Media Worker v4 OK",{headers});
    const page=await sharePage(request,env);
    if(page)return page;
    const file=path.slice(1);
    const match=file.match(/^[a-z0-9_-]+\.(mp3|webp|jpg|jpeg|png)$/i);
    if(!match)return new Response("Not found",{status:404,headers});
    try{
      const {success}=await env.MEDIA_RATE_LIMITER.limit({key:request.headers.get("CF-Connecting-IP")||"unknown"});
      if(!success){
        headers.set("Retry-After","60");
        return new Response("Too many requests",{status:429,headers});
      }
      const range=request.headers.get("Range");
      const partial=method==="GET"&&range&&!request.headers.has("If-Range")&&/^bytes=(\d+-\d*|-\d+)$/.test(range);
      const object=method==="HEAD"?await env.MEDIA_BUCKET.head(file):
        await env.MEDIA_BUCKET.get(file,partial?{range:new Headers({Range:range})}:{});
      if(!object)return new Response("File not found",{status:404,headers});
      const types={mp3:"audio/mpeg",png:"image/png",webp:"image/webp",jpg:"image/jpeg",jpeg:"image/jpeg"};
      headers.set("Content-Type",types[match[1].toLowerCase()]);
      headers.set("Accept-Ranges","bytes");
      headers.set("Content-Length",String(object.size));
      headers.set("ETag",object.httpEtag);
      headers.set("Content-Disposition","inline");
      let status=200;
      if(partial&&object.range){
        const {offset,length}=object.range;
        headers.set("Content-Range",`bytes ${offset}-${offset+length-1}/${object.size}`);
        headers.set("Content-Length",String(length));
        status=206;
      }
      return new Response(method==="HEAD"?null:object.body,{status,headers});
    }catch(error){
      if(String(error.message).endsWith("(10039)"))return new Response(null,{status:416,headers});
      return new Response("Media unavailable",{status:503,headers});
    }
  }
};

async function admin(request,env,path){
  const headers={"Cache-Control":"private, no-store","X-Content-Type-Options":"nosniff","X-Frame-Options":"DENY","Referrer-Policy":"no-referrer","X-Robots-Tag":"noindex","Content-Security-Policy":"default-src 'none'; base-uri 'none'; frame-ancestors 'none'; form-action 'none'; script-src 'self'; style-src 'unsafe-inline'; img-src 'self' blob:; media-src 'self' blob:; connect-src 'self' https://tjfsmxzygsuulqcrbrwf.supabase.co"};
  const reply=(message,status)=>Response.json({message},{status,headers});
  if(path!=="/admin/upload"){
    if(request.method!=="GET")return reply("Método inválido",405);
    const code=path==="/admin/app.js";
    if(!code&&path!=="/admin"&&path!=="/admin/")return reply("Não encontrado",404);
    return new Response(code?client:panel,{headers:{...headers,"Content-Type":code?"text/javascript; charset=utf-8":"text/html; charset=utf-8"}});
  }
  if(request.method!=="POST")return reply("Método inválido",405);
  if(request.headers.get("Origin")!==origin)return reply("Origem inválida",403);
  const auth=request.headers.get("Authorization")||"";
  if(!/^Bearer [A-Za-z0-9_.-]+$/.test(auth))return reply("Entre novamente",401);
  try{
    if(!(await env.MEDIA_RATE_LIMITER.limit({key:request.headers.get("CF-Connecting-IP")||"unknown"})).success)return reply("Tente novamente em um minuto",429);
    const access=await fetch(new URL("/rest/v1/site_admins?select=user_id&limit=1",api),{headers:{apikey,Authorization:auth,"Cache-Control":"no-store"},cache:"no-store"});
    if(!access.ok)return reply("Acesso indisponível",access.status===401?401:403);
    const users=await access.json();
    if(!Array.isArray(users)||users.length!==1||!users[0].user_id)return reply("Sem autorização",403);
    const size=Number(request.headers.get("Content-Length")),mime=request.headers.get("Content-Type");
    const image=mime==="image/webp";
    if(!image&&!["audio/mpeg","audio/mp3","application/octet-stream"].includes(mime||""))return reply("Formato inválido",415);
    if(!Number.isInteger(size)||size<12||size>(image?8:40)*1024*1024)return reply("Tamanho inválido",413);
    const bytes=new Uint8Array(await request.arrayBuffer());
    const sig=(i,n)=>String.fromCharCode(...bytes.subarray(i,i+n));
    if(bytes.length!==size||!(image?sig(0,4)==="RIFF"&&sig(8,4)==="WEBP":sig(0,3)==="ID3"||(bytes[0]===255&&(bytes[1]&224)===224)))return reply("Arquivo inválido",415);
    const name=crypto.randomUUID()+(image?".webp":".mp3");
    const result=await env.MEDIA_BUCKET.put(name,bytes,{onlyIf:{etagDoesNotMatch:"*"},httpMetadata:{contentType:image?"image/webp":"audio/mpeg"}});
    if(!result)return reply("Tente enviar novamente",409);
    return Response.json({path:name},{status:201,headers});
  }catch{return reply("Falha ao verificar acesso ou enviar arquivo",503)}
}
