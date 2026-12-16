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
    private MusicLibrary library;
    private final SessionCommand again=new SessionCommand("ms.reshuffle",Bundle.EMPTY);
    private void reshuffle(boolean advance){
        int n=player.getMediaItemCount(),index=player.getCurrentMediaItemIndex();
        if(n<2||index<0||index>=n||!player.getShuffleModeEnabled())return;
        List<Integer> order=new ArrayList<>();
        for(int i=0;i<n;i++)if(i!=index)order.add(i);
        Collections.shuffle(order);
        if(advance)order.add(new Random().nextInt(n-1)+1,index);
        else order.add(0,index);
        int[] values=new int[n];
        for(int i=0;i<n;i++)values[i]=order.get(i);
        player.setShuffleOrder(new androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder(values,new Random().nextLong()));
        if(advance){player.seekTo(values[0],0);player.prepare();player.play();}
    }
    private final SessionCommand mix=new SessionCommand("ms.shuffle",Bundle.EMPTY);
    private final SessionCommand loop=new SessionCommand("ms.repeat",Bundle.EMPTY);
    private List<CommandButton> modes(){
        int mode=player.getRepeatMode();
        return ImmutableList.of(
            new CommandButton.Builder(player.getShuffleModeEnabled()?CommandButton.ICON_SHUFFLE_ON:CommandButton.ICON_SHUFFLE_OFF)
                .setSessionCommand(mix).setDisplayName("Aleatório").build(),
            new CommandButton.Builder(mode==Player.REPEAT_MODE_ONE?CommandButton.ICON_REPEAT_ONE:
                mode==Player.REPEAT_MODE_ALL?CommandButton.ICON_REPEAT_ALL:CommandButton.ICON_REPEAT_OFF)
                .setSessionCommand(loop).setDisplayName("Repetir").build());
    }
    private List<MediaItem> children(String parent,List<MediaItem> all){
        if(parent.equals("artist")||parent.equals("album")||parent.equals("playlists")){
            List<MediaItem> folders=new ArrayList<>();
            for(Map.Entry<String,String> entry:library.groups(parent,all).entrySet())
                folders.add(groupFolder(entry.getKey(),entry.getValue(),all));
            return folders;
        }
        List<MediaItem> filtered=library.filter(all,parent);
        if(parent.equals("root")||parent.equals("songs"))return filtered;
        List<MediaItem> scoped=new ArrayList<>();
        for(MediaItem item:filtered)scoped.add(item.buildUpon()
            .setMediaId(Uri.encode(parent)+"|"+item.mediaId).build());
        return scoped;
    }
    private MediaLibrarySession session;
    private PlayTracker tracker;
    private final ListeningExecutorService io=MoreExecutors.listeningDecorator(Executors.newSingleThreadExecutor());
    private volatile List<MediaItem> catalog=Collections.emptyList();
    private long loadedAt=-1;
    private SimpleCache audioCache;
    private final ExecutorService artworkPrefetch=Executors.newFixedThreadPool(3);
    // The catalog contains local artwork URIs immediately. The provider
    // fetches only the requested image, without delaying the browse response.
    private List<MediaItem> catalog(boolean local) throws Exception {
        long now=SystemClock.elapsedRealtime();
        if(loadedAt<0||now-loadedAt>300000){
            catalog=Catalog.loadTitles(this);
            loadedAt=SystemClock.elapsedRealtime();
            for(MediaItem item:catalog){
                Bundle info=item.mediaMetadata.extras;
                String path=info==null?"":info.getString("thumb_path","");
                if(path.isEmpty())continue;
                artworkPrefetch.submit(()->{
                    try{ArtworkProvider.cached(getApplicationContext(),path);}
                    catch(Exception e){Log.d("MinimaSoul","Thumbnail prefetch unavailable");}
                });
            }
        }
        return catalog;
    }

    private DataSource.Factory audioSources(){
        DefaultHttpDataSource.Factory http=new DefaultHttpDataSource.Factory()
            .setConnectTimeoutMs(10000).setReadTimeoutMs(15000)
            .setUserAgent("MinimaSoul/1.1.0-dev");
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
    private MediaItem groupFolder(String id,String title,List<MediaItem> all){
        MediaItem result=folder(id,title);
        String type=id.startsWith("artist:")?"artist":id.startsWith("album:")?"album":null;
        if(type==null)return result;
        for(MediaItem m:all)if(id.equals(MusicLibrary.key(m,type))){
            Uri art=ArtworkProvider.uri(this,m.mediaMetadata.extras.getString(type+"_art"));
            if(art!=null)return result.buildUpon().setMediaMetadata(result.mediaMetadata.buildUpon().setArtworkUri(art).build()).build();
        }
        return result;
    }
    private MediaItem folder(String id,String title){
        MediaMetadata.Builder meta=new MediaMetadata.Builder().setTitle(title)
            .setIsBrowsable(true).setIsPlayable(false);
        if(id.equals("artist")||id.equals("album")){
            List<MediaItem> cached=catalog;
            Uri icon=Uri.parse("android.resource://"+getPackageName()+"/"+R.drawable.ic_logo);
            if(!cached.isEmpty()){
                String path=cached.get(0).mediaMetadata.extras.getString(id+"_art","");
                if(!path.isEmpty())icon=ArtworkProvider.uri(this,path);
            }
            meta.setArtworkUri(icon);
        }
        return new MediaItem.Builder().setMediaId(id).setMediaMetadata(meta.build()).build();
    }
    private boolean localBrowser(MediaSession.ControllerInfo c){
        return getPackageName().equals(c.getPackageName());
    }
    @Override public void onCreate(){
        super.onCreate();
        library=new MusicLibrary(this);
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
        tracker=new PlayTracker(player);
        tracker.start();
        PendingIntent pi=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        session=new MediaLibrarySession.Builder(this,player,new MediaLibrarySession.Callback(){
            @Override public MediaSession.ConnectionResult onConnect(MediaSession s,MediaSession.ControllerInfo controller){
                return new MediaSession.ConnectionResult.AcceptedResultBuilder(s)
                    .setAvailableSessionCommands(MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS
                        .buildUpon().add(mix).add(loop).add(again).build())
                    .setMediaButtonPreferences(modes()).build();
            }
            @Override public ListenableFuture<SessionResult> onCustomCommand(MediaSession s,MediaSession.ControllerInfo c,SessionCommand cmd,Bundle args){
                if(cmd.equals(again))reshuffle(true);
                else if(cmd.equals(mix))player.setShuffleModeEnabled(!player.getShuffleModeEnabled());
                else if(cmd.equals(loop))player.setRepeatMode((player.getRepeatMode()+1)%3);
                else return Futures.immediateFuture(new SessionResult(SessionError.ERROR_BAD_VALUE));
                return Futures.immediateFuture(new SessionResult(SessionResult.RESULT_SUCCESS));
            }
            @Override public ListenableFuture<LibraryResult<MediaItem>> onGetLibraryRoot(MediaLibrarySession s,MediaSession.ControllerInfo c,LibraryParams p){
                return Futures.immediateFuture(LibraryResult.ofItem(folder(localBrowser(c)?"root":"car-root","Minima Soul"),p));
            }
            @Override public ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> onGetChildren(MediaLibrarySession s,MediaSession.ControllerInfo c,String parent,int page,int size,LibraryParams p){
                if("car-root".equals(parent))return Futures.immediateFuture(LibraryResult.ofItemList(
                    ImmutableList.of(folder("songs","Músicas"),folder("artist","Artistas"),
                        folder("album","Álbuns"),folder("library","Biblioteca")),p));
                if("library".equals(parent))return Futures.immediateFuture(LibraryResult.ofItemList(
                    ImmutableList.of(folder("favorites","Favoritos"),folder("playlists","Playlists")),p));
                return io.submit(()->{
                    try{
                        List<MediaItem> items=children(parent,catalog(localBrowser(c)));
                        int from=localBrowser(c)?(int)Math.min(items.size(),Math.max(0L,(long)page*size)):0;
                        int to=localBrowser(c)?(int)Math.min(items.size(),(long)from+size):items.size();
                        return LibraryResult.ofItemList(ImmutableList.copyOf(items.subList(from,to)),p);
                    }catch(Exception e){
                        Log.w("MinimaSoul","Catalog loading failed",e);
                        return LibraryResult.ofError(SessionError.ERROR_UNKNOWN);
                    }
                });
            }
            @Override public ListenableFuture<LibraryResult<MediaItem>> onGetItem(MediaLibrarySession s,MediaSession.ControllerInfo c,String id){
                return io.submit(()->{
                    if(Arrays.asList("root","car-root","songs","artist","album","library","favorites","playlists").contains(id))
                        return LibraryResult.ofItem(folder(id,"Minima Soul"),null);
                    List<MediaItem> all=catalog(localBrowser(c));
                    int split=id.indexOf('|');
                    String parent=split<0?"songs":Uri.decode(id.substring(0,split));
                    for(MediaItem item:children(parent,all))if(item.mediaId.equals(id))return LibraryResult.ofItem(item,null);
                    for(String type:new String[]{"artist","album","playlists"}){
                        String name=library.groups(type,all).get(id);
                        if(name!=null)return LibraryResult.ofItem(groupFolder(id,name,all),null);
                    }
                    return LibraryResult.ofError(SessionError.ERROR_BAD_VALUE);
                });
            }
            @Override public ListenableFuture<MediaSession.MediaItemsWithStartPosition> onSetMediaItems(MediaSession s,MediaSession.ControllerInfo c,List<MediaItem> requested,int index,long position){
                return io.submit(()->{
                    List<MediaItem> all=catalog(localBrowser(c));
                    if(requested.isEmpty())return new MediaSession.MediaItemsWithStartPosition(Collections.emptyList(),C.INDEX_UNSET,C.TIME_UNSET);
                    String id=requested.get(Math.max(0,Math.min(index,requested.size()-1))).mediaId;
                    int split=id.indexOf('|');
                    List<MediaItem> source=all;
                    if(split>=0){
                        source=library.filter(all,Uri.decode(id.substring(0,split)));
                        id=id.substring(split+1);
                    }else if(localBrowser(c)||requested.size()>1){
                        Map<String,MediaItem> known=new HashMap<>();
                        for(MediaItem m:all)known.put(m.mediaId,m);
                        source=new ArrayList<>();
                        for(MediaItem m:requested){
                            MediaItem track=known.get(m.mediaId);
                            if(track!=null)source.add(track);
                        }
                    }
                    int selected=-1;
                    List<MediaItem> queue=new ArrayList<>();
                    for(MediaItem item:source){
                        if(item.mediaId.equals(id))selected=queue.size();
                        queue.add(Catalog.forPlayback(PlaybackService.this,item));
                    }
                    if(selected<0)throw new IllegalArgumentException("Unknown track");
                    return new MediaSession.MediaItemsWithStartPosition(queue,selected,position==C.TIME_UNSET?0:position);
                });
            }
        }).setSessionActivity(pi).build();
        player.addListener(new Player.Listener(){
            @Override public void onShuffleModeEnabledChanged(boolean enabled){if(enabled)reshuffle(false);session.setMediaButtonPreferences(modes());}
            @Override public void onMediaItemTransition(MediaItem item,int reason){
                if(reason==Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED&&item!=null)reshuffle(false);
            }
            @Override public void onRepeatModeChanged(int mode){session.setMediaButtonPreferences(modes());}
        });
    }
    @Override public MediaLibrarySession onGetSession(MediaSession.ControllerInfo info){return session;}
    @Override public void onDestroy(){tracker.close();session.release();player.release();io.shutdownNow();artworkPrefetch.shutdownNow();if(audioCache!=null)audioCache.release();super.onDestroy();}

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
