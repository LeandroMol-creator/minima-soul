package com.minimasoul.player;

import android.net.Uri;
import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import androidx.media3.common.MimeTypes;
import android.os.Bundle;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import org.json.*;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

final class Catalog {
    private static final String BASE="https://tjfsmxzygsuulqcrbrwf.supabase.co";
    private static final String KEY="sb_publishable_JPScwkurMEBYHUKFMgkUWw_huDL9q_s";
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
    private static final String MEDIA = "https://minima-soul-dev-media.minimasoul-music.workers.dev/";
    static String asset(String path) throws IOException {
        if (path == null || path.isEmpty() || "null".equals(path)) return null;
        if (!path.matches("(?i)[a-z0-9_-]+\\.(mp3|webp|png|jpe?g)"))
            throw new IOException("Invalid media filename");
        return MEDIA + path;
    }
    // Store only catalog metadata, privately on the phone. The network remains
    // authoritative; a recent snapshot avoids repeated requests and a bounded
    // stale snapshot is available during temporary outages.
    static List<MediaItem> loadTitles(Context context) throws Exception {
        SharedPreferences prefs=context.getSharedPreferences("ms_catalog_v4",Context.MODE_PRIVATE);
        long age=System.currentTimeMillis()-prefs.getLong("saved_at",0);
        String saved=prefs.getString("tracks",null),raw=null;
        if(saved!=null&&age>=0&&age<5*60*1000L)raw=saved;
        if(raw==null){
            try{
                raw=request("/rest/v1/tracks?select=id,published,media_ready,album_id,albums(title,cover_path,artist_id,artists(name,image_path)),title,subtitle,lyrics,duration,audio_path,cover_path,cover_thumb_path,cover_display_path&published=eq.true&media_ready=eq.true&order=position.asc,created_at.asc,id.asc",null,6000);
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
            if(!t.optBoolean("published") || !t.optBoolean("media_ready")) continue;
            JSONObject album=t.optJSONObject("albums");
            JSONObject artist=album==null?null:album.optJSONObject("artists");
            String artistName=artist==null?"Minima Soul":artist.optString("name","Minima Soul");
            String albumTitle=album==null?"Sem álbum":album.optString("title","Sem álbum");
            MediaMetadata.Builder m=new MediaMetadata.Builder().setTitle(t.getString("title")).setArtist(artistName).setAlbumTitle(albumTitle).setIsPlayable(true).setIsBrowsable(false);
            Bundle info=new Bundle();
            info.putString("album",t.optString("album_id",""));
            info.putString("artist",album==null?"":album.optString("artist_id",""));
            info.putString("audio_path",t.getString("audio_path"));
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
            info.putString("album_art",firstPath(album==null?"":album.optString("cover_path",""),thumb));
            info.putString("artist_art",firstPath(artist==null?"":artist.optString("image_path",""),thumb));
            m.setExtras(info);
            Uri artwork=ArtworkProvider.uri(context,thumb);
            if(artwork!=null)m.setArtworkUri(artwork);
            String audio=t.getString("audio_path");
            // A stable URI is used as the cache key. The actual HTTPS URL is
            // resolved only when a network read is required.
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
