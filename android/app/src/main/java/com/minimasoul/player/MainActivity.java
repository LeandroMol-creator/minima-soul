package com.minimasoul.player;
import android.app.Activity;
import android.os.Bundle;
import android.content.ComponentName;
import android.graphics.Color;
import android.widget.*;
import androidx.media3.common.*;
import androidx.media3.session.*;
import com.google.common.util.concurrent.*;
import java.util.*;

public class MainActivity extends Activity {
    private ListenableFuture<MediaBrowser> future;
    private MediaBrowser browser;
    private LinearLayout list;
    private TextView now;
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        LinearLayout base=new LinearLayout(this);base.setOrientation(1);base.setPadding(24,32,24,24);base.setBackgroundColor(Color.rgb(24,29,26));
        TextView title=new TextView(this);title.setText("MINIMA SOUL");title.setTextSize(28);title.setTextColor(0xffe6d7b9);base.addView(title);
        now=new TextView(this);now.setText("Carregando músicas…");now.setTextColor(0xffe6d7b9);base.addView(now);
        LinearLayout controls=new LinearLayout(this);String[] labels={"Anterior","Play / pause","Próxima"};for(int i=0;i<3;i++){final int action=i;Button btn=new Button(this);btn.setText(labels[i]);controls.addView(btn,new LinearLayout.LayoutParams(0,-2,1));btn.setOnClickListener(v->{if(browser==null)return;if(action==0)browser.seekToPreviousMediaItem();else if(action==2)browser.seekToNextMediaItem();else if(browser.isPlaying())browser.pause();else browser.play();});}base.addView(controls);
        ScrollView scroll=new ScrollView(this);list=new LinearLayout(this);list.setOrientation(1);scroll.addView(list);base.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));setContentView(base);
    }
    @Override public void onStart(){super.onStart();future=new MediaBrowser.Builder(this,new SessionToken(this,new ComponentName(this,PlaybackService.class))).buildAsync();future.addListener(()->{try{browser=future.get();browser.addListener(new Player.Listener(){@Override public void onMediaMetadataChanged(MediaMetadata m){now.setText(m.title==null?"Escolha uma música":m.title);}});load();}catch(Exception e){now.setText("Não foi possível conectar ao player.");}},getMainExecutor());}
    private void load(){ListenableFuture<LibraryResult<com.google.common.collect.ImmutableList<MediaItem>>> f=browser.getChildren("root",0,100,null);f.addListener(()->{try{List<MediaItem> tracks=f.get().value;if(tracks==null)throw new Exception();list.removeAllViews();now.setText("Escolha uma música");for(MediaItem item:tracks){Button btn=new Button(this);btn.setText(item.mediaMetadata.title);list.addView(btn);btn.setOnClickListener(v->{browser.setMediaItem(item);browser.prepare();browser.play();});}}catch(Exception e){now.setText("Não foi possível carregar as músicas.");}},getMainExecutor());}
    @Override public void onStop(){if(future!=null)MediaController.releaseFuture(future);browser=null;super.onStop();}
}
