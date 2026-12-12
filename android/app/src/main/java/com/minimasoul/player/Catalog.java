package com.minimasoul.player;

import android.net.Uri;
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
        HttpURLConnection c=(HttpURLConnection)new URL(BASE+path).openConnection();
        try {
            c.setConnectTimeout(15000); c.setReadTimeout(15000);
            c.setRequestProperty("apikey",KEY);
            if(body!=null){c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json");try(OutputStream o=c.getOutputStream()){o.write(body.toString().getBytes(StandardCharsets.UTF_8));}}
            if(c.getResponseCode()/100!=2)throw new IOException("HTTP "+c.getResponseCode());
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)out.write(b,0,n);return out.toString("UTF-8");}
        } finally {c.disconnect();}
    }
    static String asset(String path) throws Exception {
        if(path==null||path.isEmpty()||path.equals("null"))return null;
        if(path.startsWith("local:assets/"))return "https://leandromol-creator.github.io/minima-soul/"+path.substring(6);
        StringBuilder p=new StringBuilder();for(String part:path.split("/")){if(p.length()>0)p.append('/');p.append(Uri.encode(part));}
        JSONObject response=new JSONObject(request("/storage/v1/object/sign/music/"+p,new JSONObject().put("expiresIn",7200)));
        return BASE+"/storage/v1"+response.optString("signedURL",response.optString("signedUrl"));
    }
    static List<MediaItem> load() throws Exception {
        JSONArray arr=new JSONArray(request("/rest/v1/tracks?select=*&published=eq.true&order=position.asc,created_at.asc",null));
        List<MediaItem> items=new ArrayList<>();
        for(int i=0;i<arr.length();i++){
            JSONObject t=arr.getJSONObject(i);
            MediaMetadata.Builder m=new MediaMetadata.Builder().setTitle(t.getString("title")).setArtist("Minima Soul").setIsPlayable(true).setIsBrowsable(false);
            Bundle info=new Bundle();
            info.putString("lyrics",t.isNull("lyrics")?"":t.optString("lyrics",""));
            info.putString("subtitle",t.isNull("subtitle")?"":t.optString("subtitle",""));
            info.putLong("duration_ms",Math.max(0,Math.round(t.optDouble("duration",0)*1000)));
            m.setExtras(info);
            try{String cover=asset(t.optString("cover_path"));if(cover!=null)m.setArtworkUri(Uri.parse(cover));}catch(Exception ignored){}
            // Keep the storage path, not an expiring signed URL, in the item until playback.
            String audio=t.getString("audio_path");
            items.add(new MediaItem.Builder().setMediaId(t.getString("id")).setMediaMetadata(m.build()).setUri("minimasoul://track/"+Uri.encode(audio)).build());
        }
        return items;
    }
    static MediaItem resolve(MediaItem item) throws Exception {
        String path=item.localConfiguration.uri.getLastPathSegment();
        return item.buildUpon().setUri(asset(path)).build();
    }
}
