import worker from './worker.mjs';
import assert from 'node:assert/strict';
const id="01234567-1234-1234-1234-012345678901";
const row={title:'Rain <x>',audio_path:'rain.mp3',cover_display_path:'test.webp',albums:{title:'Album',artists:{name:'Minima Soul'}}};
globalThis.fetch=async ()=>Response.json([row]);
const obj={size:20,httpEtag:'"abc"',range:{offset:1,length:2},body:'ab'};
const env={DEV_SHA256:Array(32).fill("AB").join(":"),MEDIA_BUCKET:{head:async()=>obj,get:async()=>obj},MEDIA_RATE_LIMITER:{limit:async()=>({success:true})}};
const call=(path,options)=>worker.fetch(new Request("https://example.com/"+path,options),env);
for(const type of ["artist","album","track"]){
 const path="s/"+type+"/"+id;
 const r=await call(path);
 assert.equal(r.status,200);
 const html=await r.text();
 assert(html.includes('og:image')&&html.includes('minimasouldev://open/'+path)&&html.includes('Rain &lt;x&gt;')&&!html.includes('<x>'));
 assert.equal((await call(path,{method:"HEAD"})).headers.get("X-Minima-Share"),"1");
}
assert.equal((await(await call('.well-known/assetlinks.json')).json())[0].target.package_name,'com.minimasoul.player.dev');
assert.equal((await call('rain.mp3',{method:'HEAD'})).headers.get("Content-Length"),"20");
assert.equal((await call('rain.mp3',{headers:{Range:'bytes=1-2'}})).status,206);
assert.equal((await call('test.webp')).headers.get("Content-Type"),'image/webp');
assert.equal((await call("s/track/invalid")).status,404);
env.MEDIA_RATE_LIMITER.limit=async()=>({success:false});
assert.equal((await call('rain.mp3')).status,429);
assert.equal((await call('s/track/'+id)).status,429);
console.log("worker tests passed");
