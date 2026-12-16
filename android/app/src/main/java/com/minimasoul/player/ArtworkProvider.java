package com.minimasoul.player;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.graphics.BitmapFactory;
import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.*;
import org.json.*;

public final class ArtworkProvider extends ContentProvider {
    private static final long LIMIT=64L*1024L*1024L;
    private static final long MAX_IMAGE=20L*1024L*1024L;
    private static final Object[] LOCKS=new Object[32];
    static {for(int i=0;i<LOCKS.length;i++)LOCKS[i]=new Object();}
    private static final Object TRIM_LOCK=new Object();

    static Uri uri(Context context,String path){
        if(path==null||path.isEmpty()||"null".equals(path))return null;
        return new Uri.Builder().scheme("content")
            .authority(context.getPackageName()+".artwork")
            .appendPath("cover").appendPath(path).build();
    }
    @Override public boolean onCreate(){return true;}
    // Only paths from the published catalog may be read. Never serve arbitrary
    // files, audio, or URLs, even when a caller constructs its own URI.
    private static boolean allowed(Context context,String path) throws Exception {
        SharedPreferences prefs=context.getSharedPreferences("ms_catalog_v4",Context.MODE_PRIVATE);
        long age=System.currentTimeMillis()-prefs.getLong("saved_at",0);
        if(age<0||age>24L*60*60*1000)return false;
        if(!path.matches("(?i)(local:assets/)?[a-z0-9_./ -]+\\.(webp|png|jpe?g)")||path.contains("..")||path.startsWith("/"))return false;
        JSONArray tracks=new JSONArray(prefs.getString("tracks","[]"));
        for(int i=0;i<tracks.length();i++){
            JSONObject t=tracks.getJSONObject(i);
            if(!t.optBoolean("published",false)||!t.optBoolean("media_ready",false))continue;
            for(String field:new String[]{"cover_path","cover_thumb_path","cover_display_path"})
                if(path.equals(t.optString(field,"")))return true;
            JSONObject album=t.optJSONObject("albums");
            if(album!=null){
                if(path.equals(album.optString("cover_path","")))return true;
                JSONObject artist=album.optJSONObject("artists");
                if(artist!=null&&path.equals(artist.optString("image_path","")))return true;
            }
        }
        return false;
    }
    private static String hash(String path) throws Exception {
        byte[] bytes=MessageDigest.getInstance("SHA-256").digest(path.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        StringBuilder result=new StringBuilder();
        for(byte b:bytes)result.append(String.format(Locale.ROOT,"%02x",b&255));
        return result.toString();
    }
    private static void trim(File dir,File keep){
        synchronized(TRIM_LOCK){
            File[] files=dir.listFiles(f->f.getName().endsWith(".image"));
            if(files==null)return;
            Arrays.sort(files,Comparator.comparingLong(File::lastModified));
            long size=0;for(File file:files)size+=file.length();
            for(File file:files){
                if(size<=LIMIT)break;
                if(file.equals(keep))continue;
                long bytes=file.length();if(file.delete())size-=bytes;
            }
        }
    }
    static File cached(Context context,String path) throws Exception {
        if(!allowed(context,path))throw new FileNotFoundException("Artwork not in published catalog");
        File dir=new File(context.getCacheDir(),"ms_artwork_v1");
        if(!dir.isDirectory()&&!dir.mkdirs()&&!dir.isDirectory())throw new IOException("Artwork cache unavailable");
        String name=hash(path);
        File file=new File(dir,name+".image");
        synchronized(LOCKS[(name.hashCode()&Integer.MAX_VALUE)%LOCKS.length]){
            if(file.isFile()&&file.length()>0){file.setLastModified(System.currentTimeMillis());return file;}
            Exception failure=null;
            for(int attempt=0;attempt<2;attempt++){
                File temp=File.createTempFile("cover-", ".part",dir);
                HttpURLConnection connection=null;
                try{
                    String source=Catalog.asset(path);
                    if(source==null)throw new IOException("No artwork URL");
                    connection=(HttpURLConnection)new URL(source).openConnection();
                    connection.setConnectTimeout(5000);connection.setReadTimeout(5000);
                    if(connection.getResponseCode()!=200)throw new IOException("Artwork download failed");
                    try(InputStream in=connection.getInputStream();OutputStream out=new FileOutputStream(temp)){
                        byte[] buffer=new byte[8192];long total=0;int count;
                        while((count=in.read(buffer))!=-1){
                            total+=count;if(total>MAX_IMAGE)throw new IOException("Artwork too large");
                            out.write(buffer,0,count);
                        }
                    }
                    BitmapFactory.Options options=new BitmapFactory.Options();options.inJustDecodeBounds=true;
                    BitmapFactory.decodeFile(temp.getAbsolutePath(),options);
                    if(options.outWidth<=0||options.outHeight<=0)throw new IOException("Invalid artwork");
                    if(!allowed(context,path))throw new FileNotFoundException("Artwork no longer published");
                    if(!temp.renameTo(file))throw new IOException("Could not cache artwork");
                    file.setLastModified(System.currentTimeMillis());trim(dir,file);return file;
                }catch(Exception e){failure=e;}
                finally{if(connection!=null)connection.disconnect();temp.delete();}
            }
            throw new IOException("Artwork unavailable",failure);
        }
    }
    @Override public ParcelFileDescriptor openFile(Uri uri,String mode) throws FileNotFoundException {
        Context context=getContext();List<String> parts=uri.getPathSegments();
        if(context==null||!"r".equals(mode)||parts.size()!=2||!"cover".equals(parts.get(0))
            ||!(context.getPackageName()+".artwork").equals(uri.getAuthority()))
            throw new FileNotFoundException("Invalid artwork request");
        try{return ParcelFileDescriptor.open(cached(context,parts.get(1)),ParcelFileDescriptor.MODE_READ_ONLY);}
        catch(Exception e){FileNotFoundException error=new FileNotFoundException("Artwork unavailable");error.initCause(e);throw error;}
    }
    @Override public String getType(Uri uri){
        String path=uri.getLastPathSegment();if(path==null)return null;
        path=path.toLowerCase(Locale.ROOT);
        if(path.endsWith(".webp"))return "image/webp";
        if(path.endsWith(".png"))return "image/png";
        return "image/jpeg";
    }
    @Override public Cursor query(Uri uri,String[] projection,String selection,String[] args,String order){return null;}
    @Override public Uri insert(Uri uri,ContentValues values){throw new UnsupportedOperationException();}
    @Override public int update(Uri uri,ContentValues values,String selection,String[] args){throw new UnsupportedOperationException();}
    @Override public int delete(Uri uri,String selection,String[] args){throw new UnsupportedOperationException();}
}
