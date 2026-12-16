package com.minimasoul.player;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.media3.common.MediaItem;
import java.util.*;
import org.json.JSONArray;

final class MusicLibrary {
    static final String FAV="favorites", ALL="songs";
    private final SharedPreferences prefs;
    MusicLibrary(Context context){prefs=context.getSharedPreferences("local_library",Context.MODE_PRIVATE);}
    static String key(MediaItem m,String type){
        return type+":"+m.mediaMetadata.extras.getString(type,"");
    }
    Map<String,String> groups(String type,List<MediaItem> tracks){
        Map<String,String> result=new LinkedHashMap<>();
        if(type.equals("playlists")){
            for(String name:new TreeSet<>(prefs.getAll().keySet()))
                if(name.startsWith("list:"))result.put(name,name.substring(5));
        }else{
            for(MediaItem m:tracks){
                String label=type.equals("artist")?String.valueOf(m.mediaMetadata.artist):
                    m.mediaMetadata.albumTitle+" · "+m.mediaMetadata.artist;
                result.put(key(m,type),label);
            }
        }
        return result;
    }
    static String normalize(String s){
        return java.text.Normalizer.normalize(s,java.text.Normalizer.Form.NFD)
            .replaceAll("\\p{M}+","").toLowerCase(Locale.ROOT).trim();
    }
    private List<String> ids(String scope){
        List<String> result=new ArrayList<>();
        try{
            JSONArray data=new JSONArray(prefs.getString(scope,"[]"));
            for(int i=0;i<data.length();i++)result.add(data.getString(i));
        }catch(org.json.JSONException ignored){}
        return result;
    }
    boolean contains(String scope,String id){return ids(scope).contains(id);}
    boolean toggle(String scope,String id){
        List<String> current=ids(scope);
        boolean add=!current.remove(id);
        if(add)current.add(id);
        prefs.edit().putString(scope,new JSONArray(current).toString()).apply();
        return add;
    }
    boolean create(String name){
        if(name.isEmpty()||prefs.contains("list:"+name))return false;
        prefs.edit().putString("list:"+name,"[]").apply();
        return true;
    }
    void delete(String scope){
        if(scope.startsWith("list:"))prefs.edit().remove(scope).apply();
    }
    List<MediaItem> filter(List<MediaItem> tracks,String scope){
        if(ALL.equals(scope)||"root".equals(scope))return tracks;
        List<MediaItem> result=new ArrayList<>();
        if(FAV.equals(scope)||scope.startsWith("list:")){
            Map<String,MediaItem> byId=new HashMap<>();
            for(MediaItem m:tracks)byId.put(m.mediaId,m);
            for(String id:ids(scope))if(byId.containsKey(id))result.add(byId.get(id));
        }else for(MediaItem m:tracks){
            if(scope.startsWith("search:")){
                String words=m.mediaMetadata.title+" "+m.mediaMetadata.artist+" "+m.mediaMetadata.albumTitle;
                if(normalize(words).contains(normalize(scope.substring(7))))result.add(m);
            }else if(scope.equals(key(m,"artist"))||scope.equals(key(m,"album")))result.add(m);
        }
        return result;
    }
}
