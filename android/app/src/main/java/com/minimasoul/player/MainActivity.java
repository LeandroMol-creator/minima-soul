package com.minimasoul.player;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.session.LibraryResult;
import androidx.media3.session.MediaBrowser;
import androidx.media3.session.MediaController;
import androidx.media3.session.SessionToken;
import com.google.common.collect.ImmutableList;
import com.google.common.util.concurrent.ListenableFuture;
import java.io.InputStream;
import java.net.URL;
import java.net.URLConnection;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final int BG=0xff181d1a, PAPER=0xffe6d7b9, MUTED=0xffacaa9d,
            LINE=0xff3b3d35, ACCENT=0xffbd754c, PANEL=0xff242b25;
    private ListenableFuture<MediaBrowser> future;
    private MediaBrowser browser;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final ExecutorService images=Executors.newFixedThreadPool(2);
    private final List<MediaItem> tracks=new ArrayList<>();
    private final ExecutorService countNetwork=Executors.newSingleThreadExecutor();
    private Map<String,Long> playCounts=new HashMap<>();
    private boolean showCounts=false;
    private final Runnable countClock=new Runnable(){
        @Override public void run(){if(active){refreshCounts();handler.postDelayed(this,5000);}}
    };
    private boolean countsPending=false;
    private LinearLayout list;
    private TextView now,subtitle,status,elapsed,total,section,placeholder;
    private ImageView cover;
    private Button play,previous,next,lyrics;
    private SeekBar progress;
    private ScrollView playerScreen;
    private LinearLayout loadingScreen;
    private TextView loadingMessage;
    private ProgressBar loadingIndicator;
    private Button retryLoading;
    private boolean catalogReady=false;
    private int connectionGeneration=0;
    private Runnable loadingTimeout;
    private boolean dragging=false, active=false;
    private String shownId="",artKey="",lyricText="";
    private final Runnable clock=new Runnable(){
        @Override public void run(){if(active){updateProgress();handler.postDelayed(this,500);}}
    };
    private final Player.Listener listener=new Player.Listener(){
        @Override public void onEvents(Player p,Player.Events events){refreshPlayer();}
        @Override public void onPlayerError(PlaybackException e){status.setText("Não foi possível reproduzir. Selecione a faixa novamente.");}
    };
    private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private TextView text(String value,float size,int color){
        TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);return t;
    }
    private GradientDrawable shape(int color,int stroke,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));
        if(stroke!=0)d.setStroke(dp(1),stroke);return d;
    }
    private Button button(String label,boolean accent){
        Button b=new Button(this);b.setAllCaps(false);b.setText(label);b.setTextSize(15);
        b.setTextColor(accent?BG:PAPER);b.setBackground(shape(accent?PAPER:PANEL,accent?0:LINE,8));
        b.setMinHeight(dp(48));b.setMinimumHeight(dp(48));b.setPadding(dp(8),0,dp(8),0);return b;
    }
    private void gap(LinearLayout target,int height){
        View v=new View(this);target.addView(v,new LinearLayout.LayoutParams(1,dp(height)));
    }
    private void line(LinearLayout target){
        View v=new View(this);v.setBackgroundColor(LINE);target.addView(v,new LinearLayout.LayoutParams(-1,dp(1)));
    }
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        LinearLayout shell=new LinearLayout(this);shell.setOrientation(1);shell.setBackgroundColor(BG);
        shell.setOnApplyWindowInsetsListener((v,insets)->{
            v.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),
                insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());return insets;
        });
        FrameLayout content=new FrameLayout(this);
        shell.addView(content,new LinearLayout.LayoutParams(-1,-1));
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);
        playerScreen=scroll;
        content.addView(scroll,new FrameLayout.LayoutParams(-1,-1));
        playerScreen.setVisibility(View.INVISIBLE);
        LinearLayout base=new LinearLayout(this);base.setOrientation(1);base.setPadding(dp(22),dp(20),dp(22),dp(30));
        scroll.addView(base,new ScrollView.LayoutParams(-1,-2));
        TextView brand=text("Minima Soul",32,PAPER);brand.setTypeface(Typeface.SERIF,Typeface.ITALIC);
        brand.setGravity(Gravity.CENTER);base.addView(brand);
        TextView credit=text("MÚSICA INDEPENDENTE  ·  LEANDRO MOL",10,MUTED);
        credit.setLetterSpacing(.12f);credit.setGravity(Gravity.CENTER);base.addView(credit);
        gap(base,18);line(base);gap(base,18);
        FrameLayout artwork=new FrameLayout(this);artwork.setBackground(shape(PANEL,LINE,4));
        int size=Math.min(dp(300),Math.max(dp(160),getResources().getDisplayMetrics().widthPixels-dp(72)));
        LinearLayout.LayoutParams a=new LinearLayout.LayoutParams(size,size);a.gravity=Gravity.CENTER_HORIZONTAL;
        base.addView(artwork,a);
        placeholder=text("ms.",64,PAPER);placeholder.setTypeface(Typeface.SERIF,Typeface.ITALIC);placeholder.setGravity(Gravity.CENTER);
        artwork.addView(placeholder,new FrameLayout.LayoutParams(-1,-1));
        cover=new ImageView(this);cover.setScaleType(ImageView.ScaleType.CENTER_CROP);cover.setVisibility(View.INVISIBLE);
        artwork.addView(cover,new FrameLayout.LayoutParams(-1,-1));
        gap(base,18);
        now=text("Escolha uma música",30,PAPER);now.setTypeface(Typeface.SERIF);now.setGravity(Gravity.CENTER);base.addView(now);
        subtitle=text("",14,MUTED);subtitle.setGravity(Gravity.CENTER);subtitle.setTypeface(Typeface.SERIF,Typeface.ITALIC);base.addView(subtitle);
        gap(base,8);
        progress=new SeekBar(this);progress.setMax(1000);progress.setProgressTintList(ColorStateList.valueOf(ACCENT));
        progress.setThumbTintList(ColorStateList.valueOf(PAPER));progress.setEnabled(false);base.addView(progress);
        progress.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            @Override public void onStartTrackingTouch(SeekBar s){dragging=true;}
            @Override public void onProgressChanged(SeekBar s,int p,boolean user){
                if(user&&browser!=null&&browser.getDuration()>0)elapsed.setText(time(browser.getDuration()*p/1000));
            }
            @Override public void onStopTrackingTouch(SeekBar s){
                if(browser!=null&&browser.getDuration()>0&&browser.isCurrentMediaItemSeekable())
                    browser.seekTo(browser.getDuration()*s.getProgress()/1000);
                dragging=false;updateProgress();
            }
        });
        LinearLayout times=new LinearLayout(this);elapsed=text("0:00",12,MUTED);total=text("0:00",12,MUTED);
        total.setGravity(Gravity.END);times.addView(elapsed,new LinearLayout.LayoutParams(0,-2,1));times.addView(total,new LinearLayout.LayoutParams(0,-2,1));base.addView(times);
        gap(base,12);
        LinearLayout controls=new LinearLayout(this);previous=button("⏮",false);play=button("▶",true);next=button("⏭",false);
        previous.setContentDescription("Faixa anterior");play.setContentDescription("Reproduzir");next.setContentDescription("Próxima faixa");
        for(Button control:new Button[]{previous,play,next}){
            control.setTextSize(23);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(54),1);p.setMargins(dp(3),0,dp(3),0);controls.addView(control,p);
        }
        base.addView(controls);
        previous.setOnClickListener(v->{if(browser!=null&&browser.hasPreviousMediaItem())browser.seekToPreviousMediaItem();});
        next.setOnClickListener(v->{if(browser!=null&&browser.hasNextMediaItem())browser.seekToNextMediaItem();});
        play.setOnClickListener(v->{if(browser==null)return;if(browser.getMediaItemCount()==0){if(!tracks.isEmpty())select(tracks.get(0));}
            else if(browser.getPlayWhenReady()&&browser.getPlaybackState()!=Player.STATE_ENDED)browser.pause();
            else{if(browser.getPlaybackState()==Player.STATE_ENDED)browser.seekTo(0);browser.prepare();browser.play();}});
        gap(base,10);
        lyrics=button("Acompanhar a letra",false);lyrics.setEnabled(false);base.addView(lyrics);
        lyrics.setOnClickListener(v->new AlertDialog.Builder(this).setTitle(now.getText()).setMessage(lyricText).setPositiveButton("Fechar",null).show());
        status=text("Carregando músicas…",12,MUTED);status.setGravity(Gravity.CENTER);base.addView(status);
        gap(base,20);line(base);gap(base,16);
        section=text("Lista de músicas",24,PAPER);section.setTypeface(Typeface.SERIF);base.addView(section);
        gap(base,8);list=new LinearLayout(this);list.setOrientation(1);base.addView(list);
        gap(base,20);TextView footer=text("Minima Soul · Projeto pessoal e experimental",12,MUTED);footer.setGravity(Gravity.CENTER);base.addView(footer);
        gap(base,8);
        TextView privacy=text("Política de privacidade",13,MUTED);
        privacy.setGravity(Gravity.CENTER);
        privacy.setPaintFlags(privacy.getPaintFlags()|android.graphics.Paint.UNDERLINE_TEXT_FLAG);
        privacy.setPadding(dp(8),dp(12),dp(8),dp(12));
        privacy.setFocusable(true);
        privacy.setOnClickListener(v->{
            try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://leandromol-creator.github.io/minima-soul/privacy.html")));}
            catch(android.content.ActivityNotFoundException e){
                new AlertDialog.Builder(this).setTitle("Política de privacidade")
                    .setMessage("https://leandromol-creator.github.io/minima-soul/privacy.html")
                    .setPositiveButton("Fechar",null).show();
            }
        });
        base.addView(privacy);
        createLoadingScreen(content);
        setContentView(shell);refreshPlayer();
    }
    private void createLoadingScreen(FrameLayout content){
        loadingScreen=new LinearLayout(this);
        loadingScreen.setOrientation(LinearLayout.VERTICAL);
        loadingScreen.setGravity(Gravity.CENTER);
        loadingScreen.setPadding(dp(28),dp(16),dp(28),dp(16));
        loadingScreen.setBackgroundColor(BG);
        loadingScreen.setClickable(true);
        ImageView logo=new ImageView(this);
        // Read the launcher icon from the installed application, including
        // the custom vinyl icon configured locally in AndroidManifest.xml.
        logo.setImageDrawable(getApplicationInfo().loadIcon(getPackageManager()));
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logo.setContentDescription("Minima Soul");
        loadingScreen.addView(logo,new LinearLayout.LayoutParams(dp(160),dp(160)));
        gap(loadingScreen,16);
        TextView brand=text("Minima Soul",32,PAPER);
        brand.setTypeface(Typeface.SERIF,Typeface.ITALIC);
        brand.setGravity(Gravity.CENTER);loadingScreen.addView(brand);
        gap(loadingScreen,24);
        loadingIndicator=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        loadingIndicator.setIndeterminate(true);
        loadingIndicator.setIndeterminateTintList(ColorStateList.valueOf(ACCENT));
        loadingScreen.addView(loadingIndicator,new LinearLayout.LayoutParams(dp(112),dp(4)));
        gap(loadingScreen,14);
        loadingMessage=text("Carregando músicas…",14,MUTED);
        loadingMessage.setGravity(Gravity.CENTER);
        loadingMessage.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        loadingScreen.addView(loadingMessage);
        gap(loadingScreen,16);
        retryLoading=button("Tentar novamente",false);
        retryLoading.setVisibility(View.GONE);
        retryLoading.setOnClickListener(v->{if(active)connectPlayer();});
        loadingScreen.addView(retryLoading,new LinearLayout.LayoutParams(dp(190),dp(48)));
        content.addView(loadingScreen,new FrameLayout.LayoutParams(-1,-1));
    }
    private void showLoading(){
        loadingScreen.animate().cancel();loadingScreen.setAlpha(1f);
        playerScreen.setVisibility(View.INVISIBLE);
        loadingScreen.setVisibility(View.VISIBLE);
        loadingMessage.setText("Carregando músicas…");
        loadingIndicator.setVisibility(View.VISIBLE);
        retryLoading.setVisibility(View.GONE);
    }
    private void showLoadingError(String message){
        loadingScreen.animate().cancel();loadingScreen.setAlpha(1f);
        playerScreen.setVisibility(View.INVISIBLE);
        loadingScreen.setVisibility(View.VISIBLE);
        loadingMessage.setText(message);
        loadingIndicator.setVisibility(View.GONE);
        retryLoading.setVisibility(View.VISIBLE);
    }
    private void revealPlayer(){
        playerScreen.setVisibility(View.VISIBLE);
        if(loadingScreen.getVisibility()!=View.VISIBLE)return;
        loadingIndicator.setVisibility(View.INVISIBLE);
        loadingScreen.animate().cancel();
        loadingScreen.animate().alpha(0f).setDuration(180)
            .withEndAction(()->{
                loadingScreen.setVisibility(View.GONE);
                loadingScreen.setAlpha(1f);
            }).start();
    }
    private void cancelLoadingTimeout(){
        if(loadingTimeout!=null){handler.removeCallbacks(loadingTimeout);loadingTimeout=null;}
    }
    private void disconnectPlayer(){
        cancelLoadingTimeout();
        if(browser!=null)browser.removeListener(listener);
        if(future!=null)MediaController.releaseFuture(future);
        future=null;browser=null;
    }
    private void loadingFailed(int generation,String message){
        if(!active||generation!=connectionGeneration)return;
        connectionGeneration++;
        disconnectPlayer();
        refreshPlayer();
        if(catalogReady){
            status.setText(message+" Reabra o aplicativo para tentar novamente.");
            revealPlayer();
        }else showLoadingError(message);
    }
    private static String time(long ms){
        if(ms==C.TIME_UNSET||ms<0)return "0:00";long s=ms/1000;
        return String.format(Locale.ROOT,"%d:%02d",s/60,s%60);
    }
    private void select(MediaItem item){
        if(browser==null)return;
        status.setText("Carregando faixa…");showTrack(item);
        for(int i=0;i<browser.getMediaItemCount();i++){
            if(browser.getMediaItemAt(i).mediaId.equals(item.mediaId)){
                browser.seekTo(i,0);browser.prepare();browser.play();return;
            }
        }
        browser.setMediaItem(item);browser.prepare();browser.play();
    }
    private void renderList(){
        list.removeAllViews();
        for(int i=0;i<tracks.size();i++){
            MediaItem item=tracks.get(i);boolean selected=item.mediaId.equals(shownId);
            LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(10),dp(12),dp(10),dp(12));row.setMinimumHeight(dp(52));
            row.setBackground(shape(selected?PANEL:BG,0,5));
            TextView number=text(selected?"♪":String.format(Locale.ROOT,"%02d",i+1),13,selected?ACCENT:MUTED);
            row.addView(number,new LinearLayout.LayoutParams(dp(34),-2));
            LinearLayout labels=new LinearLayout(this);labels.setOrientation(1);
            TextView name=text(String.valueOf(item.mediaMetadata.title),16,PAPER);labels.addView(name);
            if(showCounts){
                long count=playCounts.getOrDefault(item.mediaId,0L);
                labels.addView(text(count+(count==1?" play":" plays"),12,MUTED));
            }
            row.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
            Bundle info=item.mediaMetadata.extras;long duration=info==null?0:info.getLong("duration_ms");
            row.addView(text(duration>0?time(duration):"",12,MUTED));
            row.setContentDescription("Ouvir "+item.mediaMetadata.title);row.setFocusable(true);
            row.setOnClickListener(v->select(item));list.addView(row);line(list);
        }
        section.setText("Lista de músicas · "+tracks.size());
    }
    private void refreshCounts(){
        if(countsPending||!active)return;
        countsPending=true;
        countNetwork.execute(()->{
            try{
                JSONArray settings=new JSONArray(Catalog.request("/rest/v1/site_settings?id=eq.1&select=show_plays",null));
                boolean visible=settings.length()>0&&settings.getJSONObject(0).optBoolean("show_plays",true);
                Map<String,Long> values=new HashMap<>();
                if(visible){
                    JSONArray counts=new JSONArray(Catalog.request("/rest/v1/play_counts?select=track_id,plays",null));
                    for(int i=0;i<counts.length();i++){
                        JSONObject entry=counts.getJSONObject(i);values.put(entry.getString("track_id"),entry.getLong("plays"));
                    }
                }
                handler.post(()->{
                    countsPending=false;if(!active||isDestroyed())return;
                    if(showCounts!=visible||!playCounts.equals(values)){
                        showCounts=visible;playCounts=values;renderList();
                    }
                });
            }catch(Exception e){handler.post(()->countsPending=false);}
        });
    }
    private void showTrack(MediaItem item){
        if(item==null)return;
        MediaMetadata m=item.mediaMetadata;Bundle info=m.extras;
        now.setText(m.title==null?"Minima Soul":m.title);
        String sub=info==null?"":info.getString("subtitle","");
        subtitle.setText(sub);subtitle.setVisibility(sub.isEmpty()?View.GONE:View.VISIBLE);
        lyricText=info==null?"":info.getString("lyrics","");
        lyrics.setEnabled(!lyricText.trim().isEmpty());
        if(!shownId.equals(item.mediaId)){shownId=item.mediaId;renderList();}
        Uri uri=m.artworkUri;
        String display=info==null?"":info.getString("display_path","");
        if(display.isEmpty()||display.equals("null"))display=info==null?"":info.getString("cover_path","");
        final String displayPath=display;
        String key=displayPath.isEmpty()||displayPath.equals("null")?(uri==null?"":uri.toString()):"cover:"+displayPath;
        if(!key.equals(artKey)){
            artKey=key;cover.setImageDrawable(null);cover.setVisibility(View.INVISIBLE);
            if(!key.isEmpty())images.execute(()->{
                Bitmap bitmap=null;
                try{String source=key.startsWith("cover:")?Catalog.asset(displayPath):key;URLConnection c=new URL(source).openConnection();c.setConnectTimeout(10000);c.setReadTimeout(10000);
                    try(InputStream in=c.getInputStream()){bitmap=BitmapFactory.decodeStream(in);}}
                catch(Exception ignored){}
                final Bitmap ready=bitmap;
                runOnUiThread(()->{if(!isDestroyed()&&key.equals(artKey)&&ready!=null){cover.setImageBitmap(ready);cover.setVisibility(View.VISIBLE);}});
            });
        }
    }
    private void refreshPlayer(){
        if(browser==null){play.setEnabled(false);previous.setEnabled(false);next.setEnabled(false);return;}
        MediaItem item=browser.getCurrentMediaItem();if(item!=null)showTrack(item);
        boolean playing=browser.getPlayWhenReady()&&browser.getPlaybackState()!=Player.STATE_ENDED;
        play.setEnabled(item!=null||!tracks.isEmpty());play.setText(playing?"Ⅱ":"▶");play.setContentDescription(playing?"Pausar":"Reproduzir");
        previous.setEnabled(browser.hasPreviousMediaItem());next.setEnabled(browser.hasNextMediaItem());
        if(item!=null&&browser.getPlayerError()==null)status.setText(browser.getPlaybackState()==Player.STATE_BUFFERING?"Carregando áudio…":browser.isPlaying()?"Em escuta":browser.getPlaybackState()==Player.STATE_ENDED?"Fim da lista":"");
        updateProgress();
    }
    private void updateProgress(){
        if(browser==null||dragging)return;long d=browser.getDuration(),p=browser.getCurrentPosition();
        elapsed.setText(time(p));total.setText(time(d));progress.setEnabled(d>0&&browser.isCurrentMediaItemSeekable());
        progress.setProgress(d>0?(int)Math.min(1000,Math.max(0,p*1000/d)):0);
    }
    @Override public void onStart(){
        super.onStart();active=true;
        connectPlayer();
        handler.post(clock);handler.post(countClock);
    }
    private void connectPlayer(){
        disconnectPlayer();
        final int generation=++connectionGeneration;
        if(!catalogReady)showLoading();
        else status.setText("Conectando ao player…");
        loadingTimeout=()->loadingFailed(generation,"Não foi possível carregar as músicas. Verifique sua conexão.");
        handler.postDelayed(loadingTimeout,30000);
        try{
            ListenableFuture<MediaBrowser> connecting=new MediaBrowser.Builder(this,new SessionToken(this,new ComponentName(this,PlaybackService.class))).buildAsync();
            future=connecting;
            connecting.addListener(()->{
                if(!active||generation!=connectionGeneration||future!=connecting)return;
                try{
                    browser=connecting.get();
                    browser.addListener(listener);
                    load(generation);
                    refreshPlayer();
                }catch(Exception e){
                    loadingFailed(generation,"Não foi possível conectar ao player.");
                }
            },getMainExecutor());
        }catch(Exception e){
            loadingFailed(generation,"Não foi possível conectar ao player.");
        }
    }
    private void load(int generation){
        MediaBrowser current=browser;
        ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> result=current.getChildren("root",0,100,null);
        result.addListener(()->{
            if(!active||generation!=connectionGeneration||browser!=current)return;
            try{
                List<MediaItem> data=result.get().value;
                if(data==null)throw new Exception();
                tracks.clear();tracks.addAll(data);renderList();
                MediaItem item=current.getCurrentMediaItem();
                if(item!=null)showTrack(item);else if(!tracks.isEmpty())showTrack(tracks.get(0));
                status.setText(tracks.isEmpty()?"Novas músicas em breve.":"");
                refreshPlayer();
                cancelLoadingTimeout();
                catalogReady=true;
                revealPlayer();
            }catch(Exception e){
                loadingFailed(generation,"Não foi possível carregar as músicas. Verifique sua conexão.");
            }
        },getMainExecutor());
    }
    @Override public void onStop(){
        active=false;connectionGeneration++;
        handler.removeCallbacks(clock);handler.removeCallbacks(countClock);
        disconnectPlayer();
        super.onStop();
    }
    @Override public void onDestroy(){images.shutdownNow();countNetwork.shutdownNow();super.onDestroy();}
}
