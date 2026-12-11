package com.minimasoul.player;
import android.app.PendingIntent;
import android.content.Intent;
import androidx.media3.common.*;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.session.*;
import androidx.media3.session.MediaLibraryService.MediaLibrarySession;
import com.google.common.collect.ImmutableList;
import com.google.common.util.concurrent.*;
import java.util.*;
import java.util.concurrent.Executors;

public class PlaybackService extends MediaLibraryService {
    private ExoPlayer player;
    private MediaLibrarySession session;
    private final ListeningExecutorService io=MoreExecutors.listeningDecorator(Executors.newSingleThreadExecutor());
    private List<MediaItem> catalog=Collections.emptyList();
    private long loadedAt;
    private List<MediaItem> catalog() throws Exception {
        if(catalog.isEmpty() || System.currentTimeMillis()-loadedAt>300000){catalog=Catalog.load();loadedAt=System.currentTimeMillis();}
        return catalog;
    }
    private MediaItem root(){return new MediaItem.Builder().setMediaId("root").setMediaMetadata(new MediaMetadata.Builder().setTitle("Minima Soul").setIsBrowsable(true).setIsPlayable(false).build()).build();}
    @Override public void onCreate(){
        super.onCreate();
        player=new ExoPlayer.Builder(this).build();
        player.setAudioAttributes(new AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),true);
        player.setHandleAudioBecomingNoisy(true);
        PendingIntent pi=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        session=new MediaLibrarySession.Builder(this,player,new MediaLibrarySession.Callback(){
            @Override public ListenableFuture<LibraryResult<MediaItem>> onGetLibraryRoot(MediaLibrarySession s,MediaSession.ControllerInfo c,LibraryParams p){return Futures.immediateFuture(LibraryResult.ofItem(root(),p));}
            @Override public ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> onGetChildren(MediaLibrarySession s,MediaSession.ControllerInfo c,String parent,int page,int size,LibraryParams p){
                return io.submit(()->{if(!parent.equals("root"))return LibraryResult.ofItemList(ImmutableList.of(),p);List<MediaItem> all=catalog();long start=(long)page*size;int from=(int)Math.min(all.size(),Math.max(0,start));int to=(int)Math.min(all.size(),(long)from+size);return LibraryResult.ofItemList(ImmutableList.copyOf(all.subList(from,to)),p);});
            }
            @Override public ListenableFuture<LibraryResult<MediaItem>> onGetItem(MediaLibrarySession s,MediaSession.ControllerInfo c,String id){
                return io.submit(()->{if(id.equals("root"))return LibraryResult.ofItem(root(),null);for(MediaItem item:catalog())if(item.mediaId.equals(id))return LibraryResult.ofItem(item,null);return LibraryResult.ofError(SessionError.ERROR_BAD_VALUE);});
            }
            @Override public ListenableFuture<MediaSession.MediaItemsWithStartPosition> onSetMediaItems(MediaSession s,MediaSession.ControllerInfo c,List<MediaItem> requested,int index,long position){
                return io.submit(()->{List<MediaItem> all=catalog();List<MediaItem> queue=new ArrayList<>();int selected=0;String id=requested.isEmpty()?"":requested.get(Math.max(0,Math.min(index,requested.size()-1))).mediaId;for(MediaItem item:all){if(item.mediaId.equals(id))selected=queue.size();queue.add(Catalog.resolve(item));}return new MediaSession.MediaItemsWithStartPosition(queue,selected,position==C.TIME_UNSET?0:position);});
            }
        }).setSessionActivity(pi).build();
    }
    @Override public MediaLibrarySession onGetSession(MediaSession.ControllerInfo info){return session;}
    @Override public void onDestroy(){session.release();player.release();io.shutdownNow();super.onDestroy();}
}
