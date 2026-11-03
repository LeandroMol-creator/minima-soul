window.MS = (() => {
 const url='https://tzgnmhrdbrygmmiubiso.supabase.co', key='sb_publishable_9uBjHNYGZGDgBn6DZF0qfw_9ARzelUh';
 let session;try{session=JSON.parse(sessionStorage.getItem('ms-session'));}catch{}
 function save(s){session=s;if(s)sessionStorage.setItem('ms-session',JSON.stringify(s));else sessionStorage.removeItem('ms-session');}
 async function call(path,{method='GET',body,auth=false,headers={}}={}){
  if(auth&&session&&session.expires_at*1000<Date.now()+60000){const r=await fetch(url+'/auth/v1/token?grant_type=refresh_token',{method:'POST',headers:{apikey:key,'Content-Type':'application/json'},body:JSON.stringify({refresh_token:session.refresh_token})});if(!r.ok){save(null);throw Error('Sua sessão expirou. Entre novamente.');}save(await r.json());}
  if(auth&&!session)throw Error('Entre no painel para continuar.');
  const h={apikey:key,...headers};if(auth)h.Authorization='Bearer '+session.access_token;
  if(body!==undefined&&!(body instanceof Blob))h['Content-Type']='application/json';
  const r=await fetch(url+path,{method,headers:h,body:body===undefined?undefined:body instanceof Blob?body:JSON.stringify(body)});
  const t=await r.text();let data;try{data=JSON.parse(t);}catch{data=t;}
  if(!r.ok)throw Error(data.message||data.msg||data.error_description||data.error||'Não foi possível concluir a operação.');return data;
 }
 async function login(email,password){const s=await call('/auth/v1/token?grant_type=password',{method:'POST',body:{email,password}});save(s);if(!await call('/rest/v1/rpc/is_site_admin',{method:'POST',body:{},auth:true})){save(null);throw Error('Este usuário não tem permissão de administrador.');}}
 async function logout(){try{await call('/auth/v1/logout',{method:'POST',auth:true});}finally{save(null);}}
 const rpc=(name,body)=>call('/rest/v1/rpc/'+name,{method:'POST',body});
 const encoded=p=>p.split('/').map(encodeURIComponent).join('/');
 async function asset(path,auth=false){if(!path)return null;if(path.startsWith('local:assets/'))return path.slice(6);const r=await call('/storage/v1/object/sign/music/'+encoded(path),{method:'POST',auth,body:{expiresIn:7200}});return url+'/storage/v1'+(r.signedURL||r.signedUrl);}
 async function upload(file){const ext=file.name.split('.').pop().toLowerCase();const types={mp3:'audio/mpeg',jpg:'image/jpeg',jpeg:'image/jpeg',png:'image/png',webp:'image/webp'};if(!types[ext])throw Error('Use MP3, JPG, PNG ou WebP.');if(file.size>20*1024*1024)throw Error('O arquivo deve ter até 20 MB.');const path=crypto.randomUUID()+'.'+ext;await call('/storage/v1/object/music/'+path,{method:'POST',auth:true,body:file,headers:{'Content-Type':types[ext]}});return path;}
 return {call,rpc,login,logout,asset,upload,hasSession:()=>!!session};
})();
