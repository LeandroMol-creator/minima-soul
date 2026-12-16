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
        if(b==null)pendingLink=getIntent().getData();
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
        TextView credit=text("MÚSICA INDEPENDENTE",10,MUTED);
        credit.setLetterSpacing(.12f);credit.setGravity(Gravity.CENTER);base.addView(credit);
        gap(base,18);line(base);gap(base,18);
        LinearLayout root=base;
        back=button("‹  Minha biblioteca",false);
        back.setOnClickListener(v->goBack());
        root.addView(back);
        mini=button("",false);
        mini.setOnClickListener(v->screen(2));
        root.addView(mini);
        home=new LinearLayout(this);home.setOrientation(1);root.addView(home);
        playerPanel=new LinearLayout(this);playerPanel.setOrientation(1);root.addView(playerPanel);
        base=playerPanel;
        gap(base,12);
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
        setupLibrary(base);
        previous.setOnClickListener(v->{if(browser!=null&&browser.hasPreviousMediaItem())browser.seekToPreviousMediaItem();});
        next.setOnClickListener(v->advance());
        play.setOnClickListener(v->{if(browser==null)return;if(browser.getMediaItemCount()==0){List<MediaItem> view=library.filter(tracks,scope);if(!view.isEmpty())select(view.get(0));}
            else if(browser.getPlayWhenReady()&&browser.getPlaybackState()!=Player.STATE_ENDED)browser.pause();
            else{if(browser.getPlaybackState()==Player.STATE_ENDED)browser.seekTo(0);browser.prepare();browser.play();}});
        gap(base,10);
        lyrics=button("Acompanhar a letra",false);lyrics.setEnabled(false);base.addView(lyrics);
        lyrics.setOnClickListener(v->new AlertDialog.Builder(this).setTitle(now.getText()).setMessage(lyricText).setPositiveButton("Fechar",null).show());
        status=text("Carregando músicas…",12,MUTED);status.setGravity(Gravity.CENTER);base.addView(status);
        gap(base,20);line(base);gap(base,16);
        ImageView mark=new ImageView(this);
        mark.setImageResource(R.drawable.ic_logo);
        LinearLayout.LayoutParams markSize=new LinearLayout.LayoutParams(dp(90),dp(90));
        markSize.gravity=Gravity.CENTER_HORIZONTAL;
        home.addView(mark,markSize);
        navigation(home);
        examples=button("Simular outros artistas e álbuns",false);
        examples.setTextSize(12);
        examples.setOnClickListener(v->toggleDemo());
        gap(home,28);
        home.addView(examples);
        results=new LinearLayout(this);results.setOrientation(1);root.addView(results);
        base=results;
        gap(base,16);
        section=text("Lista de músicas",24,PAPER);section.setTypeface(Typeface.SERIF);base.addView(section);
        gap(base,8);list=new LinearLayout(this);list.setOrientation(1);base.addView(list);
        base=root;
        gap(base,20);TextView footer=text("Minima Soul · Criado por Leandro Mol",12,MUTED);footer.setGravity(Gravity.CENTER);base.addView(footer);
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
        setContentView(shell);screen(0);refreshPlayer();
        if(android.os.Build.VERSION.SDK_INT>=33)
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0,this::goBack);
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
    private LinearLayout home,playerPanel,results;
    private Button mini,back,examples;
    private int page=0;
    private boolean demo=false;
    private final List<MediaItem> originals=new ArrayList<>();
    private void screen(int target){
        page=target;
        home.setVisibility(page==0?View.VISIBLE:View.GONE);
        results.setVisibility(page==1?View.VISIBLE:View.GONE);
        playerPanel.setVisibility(page==2?View.VISIBLE:View.GONE);
        back.setVisibility(page==0?View.GONE:View.VISIBLE);
        back.setText(page==2?"‹  "+heading:"‹  Minha biblioteca");
        updateMini();
        playerScreen.post(()->playerScreen.scrollTo(0,0));
    }
    private void updateMini(){
        mini.setVisibility(page!=2&&!shownId.isEmpty()?View.VISIBLE:View.GONE);
        mini.setText("♫  "+now.getText()+"   ›");
    }
    private void goBack(){
        if(page==0)finish();
        else screen(page-1);
    }
    @Override public void onBackPressed(){goBack();}
    private void rebuild(){
        tracks.clear();
        for(int i=0;i<originals.size();i++){
            MediaItem m=originals.get(i);
            if(demo && i%3!=0){
                Bundle info=new Bundle(m.mediaMetadata.extras);
                info.putString("artist","demo"+i%3);
                info.putString("album","demo"+i%3);
                m=m.buildUpon().setMediaMetadata(m.mediaMetadata.buildUpon().setExtras(info)
                    .setArtist(i%3==1?"Artista teste A":"Artista teste B")
                    .setAlbumTitle(i%3==1?"Céu de cobre":"Jardim noturno").build()).build();
            }
            tracks.add(m);
        }
        examples.setText(demo?"Encerrar simulação":"Simular outros artistas e álbuns");
        renderList();
    }
    private void toggleDemo(){
        demo=!demo;
        scope="songs";heading="Músicas";
        rebuild();
        notifyUser(demo?"Simulação local. O áudio e os créditos reais foram mantidos.":"Catálogo original restaurado");
    }
    private void advance(){
        if(browser==null)return;
        if(browser.hasNextMediaItem()){browser.seekToNextMediaItem();return;}
        int count=browser.getMediaItemCount();
        if(!browser.getShuffleModeEnabled()||count<2)return;
        browser.sendCustomCommand(new androidx.media3.session.SessionCommand("ms.reshuffle",Bundle.EMPTY),Bundle.EMPTY);
    }
    private MusicLibrary library;
    private String scope="songs", heading="Músicas";
    private Button favorite, random, repeat;
    private Button action(LinearLayout row,String label,Runnable task){
        Button b=button(label,false);
        b.setTextSize(13);
        b.setOnClickListener(v->task.run());
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,-2,1);
        params.setMargins(dp(2),dp(3),dp(2),dp(3));
        row.addView(b,params);
        return b;
    }
    private LinearLayout bar(LinearLayout parent){
        LinearLayout row=new LinearLayout(this);
        parent.addView(row,new LinearLayout.LayoutParams(-1,-2));
        return row;
    }
    private void setupLibrary(LinearLayout base){
        library=new MusicLibrary(this);
        LinearLayout modes=bar(base);
        random=action(modes,"Aleatório",()->{
            if(browser!=null)browser.setShuffleModeEnabled(!browser.getShuffleModeEnabled());
        });
        repeat=action(modes,"Repetir",()->{
            if(browser!=null)browser.setRepeatMode((browser.getRepeatMode()+1)%3);
        });
        favorite=action(modes,"♡ Favoritar",()->{
            if(!shownId.isEmpty()){
                library.toggle("favorites",shownId);
                renderList();
            }
        });
        LinearLayout tools=bar(base);
        action(tools,"+ Playlist",()->choosePlaylist(shownId));
        action(tools,"Compartilhar",this::share);
    }
    private void navigation(LinearLayout base){
        gap(base,12);
        TextView title=text("Minha biblioteca",26,PAPER);
        title.setTypeface(Typeface.SERIF);
        title.setGravity(Gravity.CENTER);base.addView(title);gap(base,16);
        LinearLayout first=bar(base);
        action(first,"Músicas",()->browse("songs","Músicas"));
        LinearLayout artists=bar(base);
        action(artists,"Artistas",()->chooseGroup("artist","Artistas"));
        action(artists,"Álbuns",()->chooseGroup("album","Álbuns"));
        LinearLayout second=bar(base);
        action(second,"Favoritos",()->browse("favorites","Favoritos"));
        action(second,"Playlists",()->choosePlaylist(null));
        action(bar(base),"Buscar",()->input("Buscar música, artista ou álbum",q->browse("search:"+q,"Busca · "+q)));
    }
    private void input(String title,java.util.function.Consumer<String> accept){
        android.widget.EditText field=new android.widget.EditText(this);
        field.setSingleLine(true);
        field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(80)});
        new AlertDialog.Builder(this).setTitle(title).setView(field)
            .setNegativeButton("Cancelar",null).setPositiveButton("OK",(dialog,i)->{
                String value=field.getText().toString().trim();
                if(!value.isEmpty())accept.accept(value);
            }).show();
    }
    private void browse(String key,String label){
        scope=key;heading=label;renderList();screen(1);
    }
    private void chooseGroup(String type,String title){
        Map<String,String> groups=library.groups(type,tracks);
        List<String> keys=new ArrayList<>(groups.keySet());
        new AlertDialog.Builder(this).setTitle(title).setItems(groups.values().toArray(new String[0]),
            (dialog,i)->browse(keys.get(i),groups.get(keys.get(i)))).show();
    }
    private void notifyUser(String message){
        android.widget.Toast.makeText(this,message,android.widget.Toast.LENGTH_SHORT).show();
    }
    private void choosePlaylist(String id){
        if(id!=null&&id.isEmpty())return;
        Map<String,String> groups=library.groups("playlists",tracks);
        List<String> keys=new ArrayList<>(groups.keySet());
        List<String> labels=new ArrayList<>();
        labels.add("+ Nova playlist");
        for(String key:keys)labels.add((id!=null&&library.contains(key,id)?"Remover de · ":"")+groups.get(key));
        new AlertDialog.Builder(this).setTitle(id==null?"Playlists":"Adicionar ou remover faixa")
            .setItems(labels.toArray(new String[0]),(dialog,i)->{
                if(i==0){
                    input("Nome da playlist",name->{
                        if(!library.create(name)){notifyUser("Essa playlist já existe");return;}
                        if(id!=null)library.toggle("list:"+name,id);
                        browse("list:"+name,name);
                    });
                }else{
                    String key=keys.get(i-1);
                    if(id==null)browse(key,groups.get(key));
                    else{
                        notifyUser(library.toggle(key,id)?"Faixa adicionada":"Faixa removida");
                        renderList();
                    }
                }
            }).show();
    }
    private static final String SHARE_HOST="minima-soul-dev-media.minimasoul-music.workers.dev";
    private Uri pendingLink;
    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);
        setIntent(intent);
        pendingLink=intent.getData();
        if(catalogReady&&browser!=null)openShared();
    }
    private void openShared(){
        Uri link=pendingLink;
        pendingLink=null;
        if(link==null)return;
        List<String> parts=link.getPathSegments();
        boolean web="https".equals(link.getScheme())&&SHARE_HOST.equals(link.getHost());
        boolean custom="minimasouldev".equals(link.getScheme())&&"open".equals(link.getHost());
        if(!(web||custom)||parts.size()!=3||!"s".equals(parts.get(0)))return;
        String type=parts.get(1),id=parts.get(2);
        if(!id.matches("[0-9a-fA-F-]{36}"))return;
        if(demo)toggleDemo();
        if(type.equals("track")){
            for(int i=0;i<tracks.size();i++)if(tracks.get(i).mediaId.equals(id)){
                scope="songs";heading="Músicas";
                browser.pause();browser.setMediaItems(tracks,i,0);browser.prepare();
                showTrack(tracks.get(i));screen(2);return;
            }
        }else if(type.equals("artist")||type.equals("album")){
            String key=type+":"+id;
            String label=library.groups(type,tracks).get(key);
            if(label!=null){browse(key,label);return;}
        }
        notifyUser("Este item não está disponível no catálogo atual.");
    }
    private void sendShare(String title,String route,String fallback){
        String url="https://"+SHARE_HOST+"/s/"+route;
        images.execute(()->{
            java.net.HttpURLConnection connection=null;
            boolean ready=false;
            try{
                connection=(java.net.HttpURLConnection)new URL(url).openConnection();
                connection.setRequestMethod("HEAD");
                connection.setConnectTimeout(4000);connection.setReadTimeout(5000);
                ready=connection.getResponseCode()==200&&"1".equals(connection.getHeaderField("X-Minima-Share"));
            }catch(Exception ignored){}
            finally{if(connection!=null)connection.disconnect();}
            String text=ready?title+"\n"+url:fallback;
            runOnUiThread(()->{
                if(active&&!isFinishing()&&!isDestroyed())startActivity(Intent.createChooser(
                    new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,text),"Compartilhar"));
            });
        });
    }
    private void share(){
        for(MediaItem item:originals)if(item.mediaId.equals(shownId)){
            MediaMetadata m=item.mediaMetadata;
            new AlertDialog.Builder(this).setTitle("Compartilhar").setItems(
                new String[]{"Música · "+m.title,"Álbum · "+m.albumTitle,"Artista · "+m.artist},
                (dialog,i)->{
                    String title=i==0?m.title+" — "+m.artist:i==1?m.albumTitle+" — "+m.artist:m.artist.toString();
                    StringBuilder message=new StringBuilder(title);
                    if(i==0){
                        try{message.append("\n").append(Catalog.asset(m.extras.getString("audio_path")));}
                        catch(Exception e){notifyUser("Link indisponível");return;}
                    }else{
                        for(MediaItem t:library.filter(originals,MusicLibrary.key(item,i==1?"album":"artist"))){
                            message.append("\n\n").append(t.mediaMetadata.title);
                            try{message.append("\n").append(Catalog.asset(t.mediaMetadata.extras.getString("audio_path")));}
                            catch(Exception ignored){}
                        }
                    }
                    String route=i==0?"track/"+item.mediaId:i==1?"album/"+m.extras.getString("album"):"artist/"+m.extras.getString("artist");
                    sendShare(title,route,message.toString());
                }).show();
            return;
        }
    }
    private void select(MediaItem item){
        if(browser==null)return;
        List<MediaItem> queue=library.filter(tracks,scope);
        int index=queue.indexOf(item);
        if(index<0)return;
        screen(2);status.setText("Carregando faixa…");showTrack(item);
        browser.setMediaItems(queue,index,0);
        browser.prepare();browser.play();
    }
    private void renderList(){
        list.removeAllViews();
        favorite.setText(library.contains("favorites",shownId)?"♥ Favorita":"♡ Favoritar");
        List<MediaItem> visible=library.filter(tracks,scope);
        if(!demo&&!visible.isEmpty()&&(scope.startsWith("album:")||scope.startsWith("artist:"))){
            boolean album=scope.startsWith("album:");
            Button send=button(album?"Compartilhar álbum":"Compartilhar artista",false);
            String route=scope.replace(':','/'),label=heading;
            send.setOnClickListener(v->{
                StringBuilder fallback=new StringBuilder(label);
                for(MediaItem track:visible){
                    try{fallback.append("\n").append(track.mediaMetadata.title).append("  ")
                        .append(Catalog.asset(track.mediaMetadata.extras.getString("audio_path")));}
                    catch(Exception ignored){}
                }
                sendShare(label,route,fallback.toString());
            });
            list.addView(send);
        }
        if(scope.startsWith("list:")){
            Button delete=button("Excluir playlist",false);
            String target=scope;
            delete.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Excluir "+heading+"?")
                .setNegativeButton("Cancelar",null).setPositiveButton("Excluir",(d,j)->{
                    library.delete(target);browse("songs","Músicas");
                }).show());
            list.addView(delete);
        }
        if(visible.isEmpty())list.addView(text(scope.startsWith("search:")?"Nenhum resultado":"Nenhuma música aqui ainda",15,MUTED));
        for(int i=0;i<visible.size();i++){
            MediaItem item=visible.get(i);boolean selected=item.mediaId.equals(shownId);
            LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(10),dp(12),dp(10),dp(12));row.setMinimumHeight(dp(52));
            row.setBackground(shape(selected?PANEL:BG,0,5));
            TextView number=text(selected?"♪":String.format(Locale.ROOT,"%02d",i+1),13,selected?ACCENT:MUTED);
            row.addView(number,new LinearLayout.LayoutParams(dp(34),-2));
            LinearLayout labels=new LinearLayout(this);labels.setOrientation(1);
            TextView name=text(String.valueOf(item.mediaMetadata.title),16,PAPER);labels.addView(name);
            labels.addView(text(item.mediaMetadata.artist+" · "+item.mediaMetadata.albumTitle,12,MUTED));
            if(showCounts){
                long count=playCounts.getOrDefault(item.mediaId,0L);
                labels.addView(text(count+(count==1?" play":" plays"),12,MUTED));
            }
            row.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
            Bundle info=item.mediaMetadata.extras;long duration=info==null?0:info.getLong("duration_ms");
            row.addView(text(duration>0?time(duration):"",12,MUTED));
            row.setContentDescription("Ouvir "+item.mediaMetadata.title);row.setFocusable(true);
            row.setOnLongClickListener(v->{choosePlaylist(item.mediaId);return true;});
            row.setOnClickListener(v->select(item));list.addView(row);line(list);
        }
        section.setText((demo?"Teste · ":"")+heading+" · "+visible.size());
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
        sub=m.artist+" · "+m.albumTitle+(sub.isEmpty()?"":"\n"+sub);
        subtitle.setText(sub);subtitle.setVisibility(sub.isEmpty()?View.GONE:View.VISIBLE);
        lyricText=info==null?"":info.getString("lyrics","");
        lyrics.setEnabled(!lyricText.trim().isEmpty());
        if(!shownId.equals(item.mediaId)){shownId=item.mediaId;renderList();updateMini();}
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
        random.setText(browser.getShuffleModeEnabled()?"Aleatório ✓":"Aleatório");
        repeat.setText(browser.getRepeatMode()==Player.REPEAT_MODE_ONE?"✓ Uma faixa":browser.getRepeatMode()==Player.REPEAT_MODE_ALL?"✓ Todas":"Repetir");
        boolean playing=browser.getPlayWhenReady()&&browser.getPlaybackState()!=Player.STATE_ENDED;
        play.setEnabled(item!=null||!tracks.isEmpty());play.setText(playing?"Ⅱ":"▶");play.setContentDescription(playing?"Pausar":"Reproduzir");
        previous.setEnabled(browser.hasPreviousMediaItem());next.setEnabled(browser.hasNextMediaItem()||(browser.getShuffleModeEnabled()&&browser.getMediaItemCount()>1));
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
        ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> result=current.getChildren("root",0,1000,null);
        result.addListener(()->{
            if(!active||generation!=connectionGeneration||browser!=current)return;
            try{
                List<MediaItem> data=result.get().value;
                if(data==null)throw new Exception();
                originals.clear();originals.addAll(data);rebuild();
                MediaItem item=current.getCurrentMediaItem();
                if(item!=null)showTrack(item);
                status.setText(tracks.isEmpty()?"Novas músicas em breve.":"");
                refreshPlayer();
                cancelLoadingTimeout();
                catalogReady=true;
                openShared();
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
