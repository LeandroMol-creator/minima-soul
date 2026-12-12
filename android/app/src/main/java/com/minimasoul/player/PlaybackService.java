package com.minimasoul.player;
import android.app.PendingIntent;
import android.content.Intent;
import android.net.Uri;
import java.io.File;
import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import androidx.media3.database.StandaloneDatabaseProvider;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DataSpec;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.datasource.ResolvingDataSource;
import androidx.media3.datasource.cache.CacheDataSource;
import androidx.media3.datasource.cache.SimpleCache;
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import android.os.Handler;
import android.os.Bundle;
import java.util.concurrent.Future;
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
    private final ListeningExecutorService artworkWorker=MoreExecutors.listeningDecorator(Executors.newSingleThreadExecutor());
    private List<MediaItem> catalog=Collections.emptyList();
    private volatile ListenableFuture<List<MediaItem>> artworkTask;
    private long loadedAt=-1;
    private SimpleCache audioCache;
    private boolean destroying;
    private final ExecutorService playbackArtworkWorker=Executors.newSingleThreadExecutor();
    private final Handler playbackArtworkHandler=new Handler(Looper.getMainLooper());
    private Future<?> playbackArtworkTask;
    private long playbackArtworkGeneration;

    // Browsing keeps the 128px images in the catalog. Only the current
    // playback item receives the larger cover, without changing its audio.
    private final Player.Listener playbackArtworkListener=new Player.Listener(){
        @Override public void onMediaItemTransition(MediaItem item,int reason){
            requestPlaybackArtwork(item);
        }
    };
    private void requestPlaybackArtwork(MediaItem item){
        long generation=++playbackArtworkGeneration;
        if(playbackArtworkTask!=null)playbackArtworkTask.cancel(true);
        if(destroying||item==null)return;
        Bundle extras=item.mediaMetadata.extras;
        if(extras==null)return;
        String display=extras.getString("display_path","");
        if(display.isEmpty()||display.equals("null"))return;
        if(display.equals(extras.getString("playback_artwork_path","")))return;
        final String path=display;
        final String id=item.mediaId;
        fetchPlaybackArtwork(id,path,generation,0);
    }
    private void fetchPlaybackArtwork(String id,String path,long generation,int attempt){
        if(destroying||generation!=playbackArtworkGeneration)return;
        playbackArtworkTask=playbackArtworkWorker.submit(()->{
            try{
                String url=Catalog.asset(path);
                if(url==null)throw new IOException("Missing display cover");
                playbackArtworkHandler.post(()->{
                    if(destroying||generation!=playbackArtworkGeneration)return;
                    MediaItem current=player.getCurrentMediaItem();
                    if(current==null||!id.equals(current.mediaId))return;
                    Bundle old=current.mediaMetadata.extras;
                    if(old==null||!path.equals(old.getString("display_path","")))return;
                    Bundle updated=new Bundle(old);
                    updated.putString("playback_artwork_path",path);
                    MediaMetadata metadata=current.mediaMetadata.buildUpon()
                        .setArtworkUri(Uri.parse(url)).setExtras(updated).build();
                    player.replaceMediaItem(player.getCurrentMediaItemIndex(),
                        current.buildUpon().setMediaMetadata(metadata).build());
                });
            }catch(Exception e){
                Log.w("MinimaSoul","Display artwork unavailable; keeping thumbnail",e);
                if(attempt<1)playbackArtworkHandler.postDelayed(
                    ()->fetchPlaybackArtwork(id,path,generation,attempt+1),2500);
            }
        });
    }

    // Called only from the catalog IO executor. The car can receive titles
    // immediately; the phone waits briefly for its artwork, in parallel.
    private List<MediaItem> catalog(boolean waitForArtwork) throws Exception {
        long now=SystemClock.elapsedRealtime();
        if(loadedAt<0||now-loadedAt>300000){
            if(artworkTask!=null)artworkTask.cancel(true);
            catalog=Catalog.loadTitles(this);
            loadedAt=SystemClock.elapsedRealtime();
            final List<MediaItem> titles=catalog;
            final ListenableFuture<List<MediaItem>> task=artworkWorker.submit(()->Catalog.withArtwork(titles));
            artworkTask=task;
            Futures.addCallback(task,new FutureCallback<List<MediaItem>>(){
                @Override public void onSuccess(List<MediaItem> enriched){
                    if(destroying||session==null||enriched==null||artworkTask!=task)return;
                    session.notifyChildrenChanged("songs",enriched.size(),null);
                    session.notifyChildrenChanged("root",enriched.size(),null);
                    Map<String,MediaItem> byId=new HashMap<>();
                    for(MediaItem item:enriched)byId.put(item.mediaId,item);
                    for(int i=0;i<player.getMediaItemCount();i++){
                        MediaItem old=player.getMediaItemAt(i),fresh=byId.get(old.mediaId);
                        if(fresh!=null&&fresh.mediaMetadata.artworkUri!=null
                            &&old.mediaMetadata.artworkUri==null
                            &&old.localConfiguration!=null&&fresh.localConfiguration!=null
                            &&old.localConfiguration.uri.equals(fresh.localConfiguration.uri)){
                            player.replaceMediaItem(i,old.buildUpon().setMediaMetadata(fresh.mediaMetadata).build());
                        }
                    }
                }
                @Override public void onFailure(Throwable error){
                    if(!destroying)Log.w("MinimaSoul","Artwork not available",error);
                }
            },getMainExecutor());
        }
        if(artworkTask!=null&&(waitForArtwork||artworkTask.isDone())){
            try{return artworkTask.get(5,TimeUnit.SECONDS);}
            catch(java.util.concurrent.ExecutionException|java.util.concurrent.TimeoutException|java.util.concurrent.CancellationException e){
                Log.w("MinimaSoul","Returning titles without all artwork");
            }
        }
        return catalog;
    }

    private DataSource.Factory audioSources(){
        DefaultHttpDataSource.Factory http=new DefaultHttpDataSource.Factory()
            .setConnectTimeoutMs(10000).setReadTimeoutMs(15000)
            .setUserAgent("MinimaSoul/1.0");
        Map<Uri,Uri> stableUris=new ConcurrentHashMap<>();
        ResolvingDataSource.Factory upstream=new ResolvingDataSource.Factory(http,new ResolvingDataSource.Resolver(){
            @Override public DataSpec resolveDataSpec(DataSpec spec) throws IOException {
                if(!"minimasoul".equals(spec.uri.getScheme()))return spec;
                try{
                    String url=Catalog.asset(spec.uri.getLastPathSegment());
                    if(url==null)throw new IOException("Missing audio source");
                    Uri resolved=Uri.parse(url);stableUris.put(resolved,spec.uri);
                    return spec.withUri(resolved);
                }catch(Exception e){throw new IOException("Unable to load audio",e);}
            }
            @Override public Uri resolveReportedUri(Uri uri){
                Uri stable=stableUris.get(uri);
                return stable==null?uri:stable;
            }
        });
        try{
            audioCache=new SimpleCache(new File(getCacheDir(),"ms_audio_v1"),
                new LeastRecentlyUsedCacheEvictor(200L*1024L*1024L),
                new StandaloneDatabaseProvider(getApplicationContext()));
            audioCache.checkInitialization();
            return new CacheDataSource.Factory().setCache(audioCache)
                .setUpstreamDataSourceFactory(upstream)
                .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR);
        }catch(Exception e){
            Log.w("MinimaSoul","Disk cache unavailable; using streaming",e);
            if(audioCache!=null){audioCache.release();audioCache=null;}
            return upstream;
        }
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
        DefaultLoadControl loadControl=new DefaultLoadControl.Builder()
            .setBufferDurationsMs(60000,120000,5000,10000)
            .setPrioritizeTimeOverSizeThresholds(true).build();
        player=new ExoPlayer.Builder(this)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(new DefaultMediaSourceFactory(this).setDataSourceFactory(audioSources()))
            .build();
        player.setPreloadConfiguration(new ExoPlayer.PreloadConfiguration(30_000_000L));
        player.setAudioAttributes(new AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),true);
        player.setHandleAudioBecomingNoisy(true);
        player.addListener(playbackArtworkListener);
        tracker=new PlayTracker(player);
        tracker.start();
        PendingIntent pi=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        session=new MediaLibrarySession.Builder(this,player,new MediaLibrarySession.Callback(){
            @Override public ListenableFuture<LibraryResult<MediaItem>> onGetLibraryRoot(MediaLibrarySession s,MediaSession.ControllerInfo c,LibraryParams p){return Futures.immediateFuture(LibraryResult.ofItem(folder(localBrowser(c)?"root":"car-root","Minima Soul"),p));}
            @Override public ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> onGetChildren(MediaLibrarySession s,MediaSession.ControllerInfo c,String parent,int page,int size,LibraryParams p){
                // Car hosts require browsable root children and do not paginate.
                if("car-root".equals(parent)){
                    return Futures.immediateFuture(LibraryResult.ofItemList(
                        ImmutableList.of(folder("songs","Minima Soul")),p));
                }
                if(!"songs".equals(parent)&&!"root".equals(parent)){
                    return Futures.immediateFuture(LibraryResult.ofItemList(ImmutableList.of(),p));
                }
                return io.submit(()->{
                    try{
                        List<MediaItem> all=catalog(localBrowser(c));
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
                return io.submit(()->{if(id.equals("root")||id.equals("car-root"))return LibraryResult.ofItem(folder(id,"Minima Soul"),null);if(id.equals("songs"))return LibraryResult.ofItem(folder(id,"Minima Soul"),null);for(MediaItem item:catalog(localBrowser(c)))if(item.mediaId.equals(id))return LibraryResult.ofItem(item,null);return LibraryResult.ofError(SessionError.ERROR_BAD_VALUE);});
            }
            @Override public ListenableFuture<MediaSession.MediaItemsWithStartPosition> onSetMediaItems(MediaSession s,MediaSession.ControllerInfo c,List<MediaItem> requested,int index,long position){
                return io.submit(()->{List<MediaItem> all=catalog(localBrowser(c));List<MediaItem> queue=new ArrayList<>();int selected=0;String id=requested.isEmpty()?"":requested.get(Math.max(0,Math.min(index,requested.size()-1))).mediaId;for(MediaItem item:all){if(item.mediaId.equals(id))selected=queue.size();queue.add(item);}return new MediaSession.MediaItemsWithStartPosition(queue,selected,position==C.TIME_UNSET?0:position);});
            }
        }).setSessionActivity(pi).build();
    }
    @Override public MediaLibrarySession onGetSession(MediaSession.ControllerInfo info){return session;}
    @Override public void onDestroy(){destroying=true;playbackArtworkGeneration++;player.removeListener(playbackArtworkListener);playbackArtworkHandler.removeCallbacksAndMessages(null);if(playbackArtworkTask!=null)playbackArtworkTask.cancel(true);playbackArtworkWorker.shutdownNow();tracker.close();session.release();player.release();io.shutdownNow();artworkWorker.shutdownNow();if(audioCache!=null)audioCache.release();super.onDestroy();}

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
