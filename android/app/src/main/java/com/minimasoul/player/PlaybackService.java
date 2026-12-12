package com.minimasoul.player;
import android.app.PendingIntent;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import org.json.JSONObject;
import org.json.JSONTokener;
import java.util.concurrent.ExecutorService;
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
    private PlayTracker tracker;
    private final ListeningExecutorService io=MoreExecutors.listeningDecorator(Executors.newSingleThreadExecutor());
    private List<MediaItem> catalog=Collections.emptyList();
    private long loadedAt;
    private List<MediaItem> catalog() throws Exception {
        if(catalog.isEmpty() || System.currentTimeMillis()-loadedAt>300000){catalog=Catalog.load();loadedAt=System.currentTimeMillis();}
        return catalog;
    }
    private MediaItem folder(String id,String title){
        return new MediaItem.Builder().setMediaId(id)
            .setMediaMetadata(new MediaMetadata.Builder().setTitle(title)
                .setIsBrowsable(true).setIsPlayable(false).build()).build();
    }
    private boolean localBrowser(MediaSession.ControllerInfo c){
        return getPackageName().equals(c.getPackageName());
    }
    @Override public void onCreate(){
        super.onCreate();
        player=new ExoPlayer.Builder(this).build();
        player.setAudioAttributes(new AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),true);
        player.setHandleAudioBecomingNoisy(true);
        tracker=new PlayTracker(player);
        tracker.start();
        PendingIntent pi=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        session=new MediaLibrarySession.Builder(this,player,new MediaLibrarySession.Callback(){
            @Override public ListenableFuture<LibraryResult<MediaItem>> onGetLibraryRoot(MediaLibrarySession s,MediaSession.ControllerInfo c,LibraryParams p){return Futures.immediateFuture(LibraryResult.ofItem(folder(localBrowser(c)?"root":"car-root","Minima Soul"),p));}
            @Override public ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> onGetChildren(MediaLibrarySession s,MediaSession.ControllerInfo c,String parent,int page,int size,LibraryParams p){
                // Car hosts require browsable root children and do not paginate.
                if("car-root".equals(parent)){
                    return Futures.immediateFuture(LibraryResult.ofItemList(
                        ImmutableList.of(folder("songs","Músicas")),p));
                }
                if(!"songs".equals(parent)&&!"root".equals(parent)){
                    return Futures.immediateFuture(LibraryResult.ofItemList(ImmutableList.of(),p));
                }
                return io.submit(()->{
                    try{
                        List<MediaItem> all=catalog();
                        if("songs".equals(parent)||!localBrowser(c)){
                            return LibraryResult.ofItemList(ImmutableList.copyOf(all),p);
                        }
                        long start=(long)page*size;
                        int from=(int)Math.min(all.size(),Math.max(0,start));
                        int to=(int)Math.min(all.size(),(long)from+size);
                        return LibraryResult.ofItemList(ImmutableList.copyOf(all.subList(from,to)),p);
                    }catch(Exception e){
                        Log.w("MinimaSoul","Catalog loading failed: "+parent,e);
                        return LibraryResult.ofError(SessionError.ERROR_UNKNOWN);
                    }
                });
            }
            @Override public ListenableFuture<LibraryResult<MediaItem>> onGetItem(MediaLibrarySession s,MediaSession.ControllerInfo c,String id){
                return io.submit(()->{if(id.equals("root")||id.equals("car-root"))return LibraryResult.ofItem(folder(id,"Minima Soul"),null);if(id.equals("songs"))return LibraryResult.ofItem(folder(id,"Músicas"),null);for(MediaItem item:catalog())if(item.mediaId.equals(id))return LibraryResult.ofItem(item,null);return LibraryResult.ofError(SessionError.ERROR_BAD_VALUE);});
            }
            @Override public ListenableFuture<MediaSession.MediaItemsWithStartPosition> onSetMediaItems(MediaSession s,MediaSession.ControllerInfo c,List<MediaItem> requested,int index,long position){
                return io.submit(()->{List<MediaItem> all=catalog();List<MediaItem> queue=new ArrayList<>();int selected=0;String id=requested.isEmpty()?"":requested.get(Math.max(0,Math.min(index,requested.size()-1))).mediaId;for(MediaItem item:all){if(item.mediaId.equals(id))selected=queue.size();queue.add(Catalog.resolve(item));}return new MediaSession.MediaItemsWithStartPosition(queue,selected,position==C.TIME_UNSET?0:position);});
            }
        }).setSessionActivity(pi).build();
    }
    @Override public MediaLibrarySession onGetSession(MediaSession.ControllerInfo info){return session;}
    @Override public void onDestroy(){tracker.close();session.release();player.release();io.shutdownNow();super.onDestroy();}

    // Track actual playback progress here, not in the Activity, so car playback
    // and playback with the phone screen off use the same server tickets.
    private static final class PlayTracker implements Player.Listener {
        private final Player player;
        private final Handler main=new Handler(Looper.getMainLooper());
        private final ExecutorService network=Executors.newSingleThreadExecutor();
        private boolean closed, ended;
        private Attempt current;
        private long lastWall=-1,lastPosition;
        private static final class Attempt {
            final String id;
            double heard;
            String ticket;
            boolean pending, counted;
            int failures;
            long retryAt;
            Attempt(String id){this.id=id;}
        }
        PlayTracker(Player p){player=p;}
        void start(){player.addListener(this);main.post(tick);}
        private void clearSample(){lastWall=-1;}
        private void syncTrack(){
            MediaItem item=player.getCurrentMediaItem();
            String id=item==null?null:item.mediaId;
            if(id==null||id.isEmpty()){current=null;clearSample();return;}
            if(current==null||!id.equals(current.id)){
                current=new Attempt(id);ended=false;clearSample();
            }
        }
        @Override public void onMediaItemTransition(MediaItem item,int reason){
            if(reason==Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT){current=null;ended=false;}
            syncTrack();clearSample();
        }
        @Override public void onPositionDiscontinuity(Player.PositionInfo oldPosition,Player.PositionInfo newPosition,int reason){clearSample();}
        @Override public void onPlaybackParametersChanged(PlaybackParameters parameters){clearSample();}
        @Override public void onPlaybackStateChanged(int state){
            if(state==Player.STATE_ENDED)ended=true;
            if(state!=Player.STATE_READY)clearSample();
        }
        @Override public void onIsPlayingChanged(boolean playing){
            clearSample();syncTrack();
            if(playing){
                if(ended&&current!=null){current=new Attempt(current.id);ended=false;}
                lastWall=SystemClock.elapsedRealtime();lastPosition=player.getCurrentPosition();
                submit(current);
            }
        }
        private final Runnable tick=new Runnable(){
            @Override public void run(){
                if(closed)return;
                syncTrack();
                if(current!=null&&player.isPlaying()){
                    long now=SystemClock.elapsedRealtime(),pos=player.getCurrentPosition();
                    double speed=player.getPlaybackParameters().speed;
                    if(lastWall>=0){
                        long wall=now-lastWall,delta=pos-lastPosition;
                        if(wall>0&&delta>0&&speed>0&&delta<=wall*speed+100)
                            current.heard+=Math.min(wall,delta/speed);
                    }
                    lastWall=now;lastPosition=pos;
                    submit(current);
                }else{
                    clearSample();
                    if(current!=null&&current.heard>=2000)submit(current);
                }
                main.postDelayed(this,200);
            }
        };
        private void submit(Attempt a){
            if(closed||a==null||a.counted||a.pending||a.failures>=6||SystemClock.elapsedRealtime()<a.retryAt)return;
            if(a!=current&&a.heard<2000)return;
            boolean begin=a.ticket==null;
            if(!begin&&a.heard<2000)return;
            a.pending=true;
            final String ticket=a.ticket;
            network.execute(()->{
                try{
                    String result=begin?Catalog.request("/rest/v1/rpc/begin_play",new JSONObject().put("p_track",a.id))
                        :Catalog.request("/rest/v1/rpc/finish_play",new JSONObject().put("p_ticket",ticket));
                    if(begin){
                        Object parsed=new JSONTokener(result).nextValue();
                        if(!(parsed instanceof String))throw new IllegalStateException("Invalid ticket");
                        String newTicket=java.util.UUID.fromString((String)parsed).toString();
                        main.post(()->{
                            if(closed)return;
                            a.ticket=newTicket;a.pending=false;a.failures=0;
                            // The server also requires two seconds since ticket creation.
                            a.retryAt=SystemClock.elapsedRealtime()+2100;
                            if(a.heard>=2000)main.postDelayed(()->submit(a),2100);
                        });
                    }else{
                        if(!(new JSONTokener(result).nextValue() instanceof Number))throw new IllegalStateException("Invalid play count");
                        main.post(()->{a.pending=false;a.counted=true;});
                    }
                }catch(Exception e){
                    Log.w("MinimaSoul","Could not register play",e);
                    main.post(()->{
                        if(closed)return;
                        a.pending=false;a.failures++;a.retryAt=SystemClock.elapsedRealtime()+3000;
                        if(a.heard>=2000)main.postDelayed(()->submit(a),3100);
                    });
                }
            });
        }
        void close(){
            closed=true;player.removeListener(this);main.removeCallbacksAndMessages(null);
            network.shutdown();
        }
    }
}
