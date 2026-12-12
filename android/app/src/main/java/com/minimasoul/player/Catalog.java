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
    static String asset(String path) throws Exception {
        if(path==null||path.isEmpty()||path.equals("null"))return null;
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
