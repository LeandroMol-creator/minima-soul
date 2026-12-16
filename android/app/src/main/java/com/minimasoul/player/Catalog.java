package com.minimasoul.player;

import android.net.Uri;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.util.Log;
import androidx.media3.common.MimeTypes;
import java.util.concurrent.*;
import android.os.Bundle;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import org.json.*;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

final class Catalog {
    private static final String BASE="https://tzgnmhrdbrygmmiubiso.supabase.co";
    private static final String KEY="sb_publishable_9uBjHNYGZGDgBn6DZF0qfw_9ARzelUh";
    static String request(String path, JSONObject body) throws Exception {
        return request(path,body,15000);
    }
    private static String request(String path, JSONObject body,int timeout) throws Exception {
        HttpURLConnection c=(HttpURLConnection)new URL(BASE+path).openConnection();
        try {
            c.setConnectTimeout(timeout); c.setReadTimeout(timeout);
            c.setRequestProperty("apikey",KEY);
            if(body!=null){c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json");try(OutputStream o=c.getOutputStream()){o.write(body.toString().getBytes(StandardCharsets.UTF_8));}}
            if(c.getResponseCode()/100!=2)throw new IOException("HTTP "+c.getResponseCode());
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)out.write(b,0,n);return out.toString("UTF-8");}
        } finally {c.disconnect();}
    }
    private static final class SignedLink {
        final String url;final long until;
        SignedLink(String url){this.url=url;until=SystemClock.elapsedRealtime()+90*60*1000L;}
    }
    private static final Map<String,SignedLink> links=new ConcurrentHashMap<>();
    private static final java.util.Set<String> MIRRORED = new java.util.HashSet<>(java.util.Arrays.asList(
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
    ));
    private static String mirroredUrl(String path){
        String key="local:assets/rain.mp3".equals(path)?"rain.mp3":path;
        return MIRRORED.contains(key)?"https://minima-soul-media.minimasoul-music.workers.dev/"+key:null;
    }
    static String asset(String path) throws Exception {
        if(path==null||path.isEmpty()||path.equals("null"))return null;
        String mirror=mirroredUrl(path);
        if(mirror!=null)return mirror;
        if(path.startsWith("local:assets/"))return "https://leandromol-creator.github.io/minima-soul/"+path.substring(6);
        SignedLink cached=links.get(path);
        if(cached!=null&&cached.until>SystemClock.elapsedRealtime())return cached.url;
        StringBuilder p=new StringBuilder();
        for(String part:path.split("/")){if(p.length()>0)p.append('/');p.append(Uri.encode(part));}
        JSONObject response=new JSONObject(request("/storage/v1/object/sign/music/"+p,new JSONObject().put("expiresIn",7200),6000));
        String relative=response.optString("signedURL",response.optString("signedUrl"));
        if(relative.isEmpty())throw new IOException("Missing signed URL");
        String url=BASE+"/storage/v1"+relative;
        links.put(path,new SignedLink(url));return url;
    }
    // Store only catalog metadata, privately on the phone. The network remains
    // authoritative; a recent snapshot avoids repeated requests and a bounded
    // stale snapshot is available during temporary outages.
    static List<MediaItem> loadTitles(Context context) throws Exception {
        SharedPreferences prefs=context.getSharedPreferences("ms_catalog_v2",Context.MODE_PRIVATE);
        long age=System.currentTimeMillis()-prefs.getLong("saved_at",0);
        String saved=prefs.getString("tracks",null),raw=null;
        if(saved!=null&&age>=0&&age<5*60*1000L)raw=saved;
        if(raw==null){
            try{
                raw=request("/rest/v1/tracks?select=*&published=eq.true&order=position.asc,created_at.asc",null,6000);
                new JSONArray(raw);
                prefs.edit().putString("tracks",raw).putLong("saved_at",System.currentTimeMillis()).apply();
            }catch(Exception e){
                if(saved==null||age<0||age>24*60*60*1000L)throw e;
                raw=saved;Log.w("MinimaSoul","Using cached catalog");
            }
        }
        JSONArray arr=new JSONArray(raw);
        List<MediaItem> items=new ArrayList<>();
        for(int i=0;i<arr.length();i++){
            JSONObject t=arr.getJSONObject(i);
            MediaMetadata.Builder m=new MediaMetadata.Builder().setTitle(t.getString("title")).setArtist("Minima Soul").setIsPlayable(true).setIsBrowsable(false);
            Bundle info=new Bundle();
            info.putString("lyrics",t.isNull("lyrics")?"":t.optString("lyrics",""));
            info.putString("subtitle",t.isNull("subtitle")?"":t.optString("subtitle",""));
            info.putLong("duration_ms",Math.max(0,Math.round(t.optDouble("duration",0)*1000)));
            info.putString("cover_path",t.isNull("cover_path")?"":t.optString("cover_path",""));
            info.putString("thumb_path",t.optString("cover_thumb_path",""));
            info.putString("display_path",t.optString("cover_display_path",""));
            String thumb=firstPath(info.getString("thumb_path"),info.getString("cover_path"));
            String display=firstPath(info.getString("display_path"),info.getString("cover_path"),thumb);
            info.putString("thumb_path",thumb);
            info.putString("display_path",display);
            m.setExtras(info);
            Uri artwork=ArtworkProvider.uri(context,thumb);
            if(artwork!=null)m.setArtworkUri(artwork);
            String audio=t.getString("audio_path");
            // A stable URI is used as the cache key. The actual HTTPS URL is
            // requested only when a network read is required.
            items.add(new MediaItem.Builder().setMediaId(t.getString("id")).setMediaMetadata(m.build())
                .setUri(trackUri(audio)).setMimeType(MimeTypes.AUDIO_MPEG).build());
        }
        return items;
    }
    static Uri trackUri(String path){return Uri.parse("minimasoul://track/"+Uri.encode(path));}
    private static String firstPath(String... paths){
        for(String path:paths)if(path!=null&&!path.isEmpty()&&!"null".equals(path))return path;
        return "";
    }
    static MediaItem forPlayback(Context context,MediaItem item){
        Bundle info=item.mediaMetadata.extras;
        if(info==null)return item;
        Uri artwork=ArtworkProvider.uri(context,info.getString("display_path",""));
        if(artwork==null)return item;
        return item.buildUpon().setMediaMetadata(item.mediaMetadata.buildUpon()
            .setArtworkUri(artwork).build()).build();
    }
}
