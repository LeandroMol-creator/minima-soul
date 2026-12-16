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
 const mirrored=new Set([
  "rain.mp3",
  "eb86b6d2-d66a-42fd-b3cb-d94e41420195.png",
  "db5126a0-dcfb-4239-9ab3-092623bc66d4.webp",
  "0a0d4258-8cd3-4c88-b9b0-9ccdc8b921f1.webp",
  "7d7feea5-ee35-4314-938c-5cc4bfc722a2.mp3",
  "86cc4bd3-cb88-499a-b5ef-99910c5b4e27.png",
  "928b994b-7cf5-4d24-9024-f00c5f1bc7f7.webp",
  "43bb7927-af84-4c0e-a29a-dbea06c257b4.webp",
  "091ae400-fc6a-474c-bc84-e1b590ec325d.mp3",
  "d43df5ff-b4af-4687-8b48-6e89bbfb9a45.png",
  "a248f7bf-e048-4323-8131-2e2352a58dcb.webp",
  "f9792f11-55be-4235-8bd9-369e0ad21633.webp",
  "06fdb69c-ed1e-47ec-b02c-c6af03b920de.mp3",
  "3cb2e4fe-85b6-466a-b676-f0da5be80382.png",
  "cb76ef7b-380c-4f5c-9732-d89702b4dd13.webp",
  "635efe7f-fc56-41e7-a28b-c80d7f5a9695.webp",
  "d19cff1e-fc8e-484d-9a7a-84788c58c938.mp3",
  "50edc319-cabc-4bab-b84a-78ab990df30b.png",
  "c0b87a2e-baf8-4a6b-8530-ee9dc3195485.webp",
  "59011898-5cbb-450f-beeb-22f17b16ca0c.webp",
  "91b916c9-0181-44ec-a8e5-2990f7c82ee3.mp3",
  "80ac8d2c-0552-4195-96be-f4488414b8ae.png",
  "1f418963-a571-4bef-b239-614962f3af18.webp",
  "be56abff-b055-4459-aaea-6f70019d2d00.webp",
  "926a38f1-19a0-4615-87c3-4f99fd301d4a.mp3",
  "31bc76d0-515f-4771-9fd9-48aa9dc63484.png",
  "d4a0b1e4-fd09-4f9c-bbb6-99529cd5bd42.webp",
  "9551b7ff-eb5f-41c9-a186-e434ff1b9894.webp",
  "e5183624-8aa6-41e5-b553-586af28f6bbd.mp3",
  "cf5b54ff-9e81-456c-80b8-1551ca2e0724.png",
  "a0d56ca3-acb5-4878-aa95-1d0edfa46286.webp",
  "1c6af625-5aab-4f8f-b60c-cd5c854d2be4.webp",
  "41333483-87a3-46d2-b0ca-39b3803242f3.mp3",
  "21dbe591-e74d-4a24-85b6-a9c2c6596313.png",
  "9a9e6fdd-c6f0-4a2d-a96c-b8bcc6ebc341.webp",
  "f7b9709f-d0c2-415a-bad7-3574eba25497.webp",
  "8b89bdc8-63d4-4e2e-b937-fcd033a509a4.mp3",
  "c2d64e8e-f3a7-48b9-ae9d-e3658a3cf108.png",
  "81a783fd-25a8-4e8d-be5a-461f56004496.webp",
  "7e641d94-6eca-4270-99fb-3d6397c9149f.webp",
  "8fb2b6cd-dc72-431f-aa61-4d163a28fc4b.mp3",
  "a35d031c-5c5b-4cd4-b76c-860f84d08def.png",
  "726ae574-6fe3-4fb2-9a60-a143a0a12afe.webp",
  "f705dd86-462d-47e6-bd45-e925f9345aa5.webp",
  "060742ba-4773-4bda-b6e7-947fc5683227.mp3",
  "64d7b69d-91e2-4a8d-b454-d5eff9c13450.png",
  "44f3e0cf-697d-4263-ad81-a5574869a711.webp",
  "60c3640c-dd90-427a-8778-3217a9417f03.webp"
]);
 async function asset(path,auth=false){
  if(!path)return null;
  const filename=path==='local:assets/rain.mp3'?'rain.mp3':path;
  if(!auth&&mirrored.has(filename))return 'https://minima-soul-media.minimasoul-music.workers.dev/'+filename;
  if(path.startsWith('local:assets/'))return path.slice(6);const r=await call('/storage/v1/object/sign/music/'+encoded(path),{method:'POST',auth,body:{expiresIn:7200}});return url+'/storage/v1'+(r.signedURL||r.signedUrl);}
 async function upload(file){const ext=file.name.split('.').pop().toLowerCase();const types={mp3:'audio/mpeg',jpg:'image/jpeg',jpeg:'image/jpeg',png:'image/png',webp:'image/webp'};if(!types[ext])throw Error('Use MP3, JPG, PNG ou WebP.');if(file.size>20*1024*1024)throw Error('O arquivo deve ter até 20 MB.');const path=crypto.randomUUID()+'.'+ext;await call('/storage/v1/object/music/'+path,{method:'POST',auth:true,body:file,headers:{'Content-Type':types[ext]}});return path;}
 return {call,rpc,login,logout,asset,upload,hasSession:()=>!!session};
})();
