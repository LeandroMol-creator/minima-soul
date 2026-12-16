// Minima Soul 1.0.1. Private R2 binding MEDIA_BUCKET and rate limiter MEDIA_RATE_LIMITER.
const files=new Set([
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
const types={mp3:"audio/mpeg",png:"image/png",webp:"image/webp",jpg:"image/jpeg",jpeg:"image/jpeg"};
export default {
  async fetch(req,env){
    const headers=new Headers({
      "Access-Control-Allow-Origin":"*","Access-Control-Allow-Methods":"GET, HEAD, OPTIONS",
      "Access-Control-Allow-Headers":"Range, If-Range",
      "Access-Control-Expose-Headers":"Content-Length, Content-Range, Accept-Ranges, ETag",
      "X-Content-Type-Options":"nosniff","Cache-Control":"no-store"
    });
    const reply=(status,body=null)=>new Response(req.method==="HEAD"?null:body,{status,headers});
    if(req.method==="OPTIONS")return reply(204);
    if(!["GET","HEAD"].includes(req.method))return reply(405);
    const key=new URL(req.url).pathname.slice(1);
    if(!env.MEDIA_BUCKET||!env.MEDIA_RATE_LIMITER)return reply(503,"Bindings unavailable");
    if(!key)return reply(200,"Minima Soul 1.0.1 - Media OK");
    if(!files.has(key))return reply(404);
    try {
      const ip=req.headers.get("CF-Connecting-IP")||"unknown";
      if(!(await env.MEDIA_RATE_LIMITER.limit({key:ip})).success){
        headers.set("Retry-After","60");return reply(429);
      }
      const range=req.headers.get("Range");
      const use=req.method==="GET"&&!req.headers.has("If-Range")&&range&&/^bytes=(\d+-\d*|-\d+)$/.test(range);
      const obj=req.method==="HEAD"?await env.MEDIA_BUCKET.head(key):
        await env.MEDIA_BUCKET.get(key,use?{range:new Headers({Range:range})}:{});
      if(!obj)return reply(404);
      headers.set("Content-Type",types[key.split('.').pop()]);
      headers.set("Accept-Ranges","bytes");
      headers.set("Content-Length",String(obj.size));
      headers.set("ETag",obj.httpEtag);
      let status=200;
      if(use&&obj.range){
        const {offset,length}=obj.range;
        if(!Number.isSafeInteger(offset)||!Number.isSafeInteger(length)||length<1||offset+length>obj.size){
          headers.delete("Content-Length");headers.set("Content-Range","bytes */"+obj.size);return reply(416);
        }
        headers.set("Content-Range","bytes "+offset+"-"+(offset+length-1)+"/"+obj.size);
        headers.set("Content-Length",String(length));status=206;
      }
      headers.set("Cache-Control","private, max-age=86400");
      return reply(status,obj.body);
    }catch(e){
      if(String(e.message).includes("(10039)")){
        const obj=await env.MEDIA_BUCKET.head(key).catch(()=>null);
        if(obj)headers.set("Content-Range","bytes */"+obj.size);
        return reply(416);
      }
      return reply(503);
    }
  }
};