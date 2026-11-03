// Counts only progressing playback. Seeking, pauses and stalls reset the sample,
// not the accumulated listening time. Each playback owns one server ticket.
class PlayCounter {
 constructor(audio,begin,finish,onCount){this.audio=audio;this.begin=begin;this.finish=finish;this.onCount=onCount;this.reset(null);
  audio.addEventListener('playing',()=>{this.sample();this.tick();});
  ['pause','waiting','seeking','ratechange'].forEach(e=>audio.addEventListener(e,()=>{this.last=null}));
  audio.addEventListener('seeked',()=>{this.last=null});
  audio.addEventListener('timeupdate',()=>this.tick());
 }
 reset(id){this.generation=(this.generation||0)+1;this.id=id;this.heard=0;this.last=null;this.ticket=null;this.pending=null;this.counted=false;this.sending=false;this.retryAt=0;}
 sample(){if(!this.audio.paused&&!this.audio.seeking)this.last={wall:performance.now(),media:this.audio.currentTime};}
 async tick(){const a=this.audio;if(!this.id||a.paused||a.seeking||a.readyState<3){this.last=null;return;}
  const now=performance.now(),m=a.currentTime;
  if(this.last){const wall=(now-this.last.wall)/1000,delta=m-this.last.media,rate=a.playbackRate||1;
   if(wall>0&&delta>0&&delta<=wall*rate+.35)this.heard+=Math.min(wall,delta/rate);
  }this.last={wall:now,media:m};
  const generation=this.generation;
  if(!this.ticket&&!this.pending&&now>=this.retryAt){this.pending=this.begin(this.id);try{const t=await this.pending;if(this.generation===generation)this.ticket=t;}catch{if(this.generation===generation)this.retryAt=performance.now()+3000;}finally{if(this.generation===generation)this.pending=null;}}
  if(generation!==this.generation||this.heard<2||!this.ticket||this.counted||this.sending||performance.now()<this.retryAt)return;
  this.sending=true;try{const total=await this.finish(this.ticket);if(generation===this.generation){this.counted=true;this.onCount(this.id,total);}}catch{if(generation===this.generation)this.retryAt=performance.now()+300;}finally{if(generation===this.generation)this.sending=false;}
 }
}
if(typeof module!=='undefined')module.exports=PlayCounter;
