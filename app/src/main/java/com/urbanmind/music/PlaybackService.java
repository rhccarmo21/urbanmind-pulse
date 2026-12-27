package com.urbanmind.music;
import android.app.*;
import android.content.*;
import android.media.*;
import android.media.audiofx.Equalizer;
import android.media.session.*;
import android.os.*;
import java.util.*;

public class PlaybackService extends Service {
    public static final String PLAY="pulse.play", TOGGLE="pulse.toggle", NEXT="pulse.next", PREV="pulse.prev", STOP="pulse.stop";
    final IBinder binder=new LocalBinder(); final ArrayList<Track> tracks=new ArrayList<>();
    final Random random=new Random(); final ArrayDeque<Integer> history=new ArrayDeque<>();
    MediaPlayer player; MediaSession session; Equalizer equalizer; AudioManager audio; AudioFocusRequest focus;
    int index=-1,repeat=0; boolean shuffle=false,prepared=false,loading=false,foreground=false,resumeOnGain=false; String error="",preset="Normal";
    int[] custom=new int[0]; int generation=0;
    final BroadcastReceiver noisy=new BroadcastReceiver(){public void onReceive(Context c,Intent i){pause();}};
    public class LocalBinder extends Binder { PlaybackService service(){return PlaybackService.this;} }
    @Override public void onCreate(){
        super.onCreate();tracks.addAll(MusicLibrary.load(this));android.content.SharedPreferences p=getSharedPreferences("pulse",0);
        shuffle=p.getBoolean("shuffle",false);repeat=p.getInt("repeat",0);preset=p.getString("preset","Normal");try{String[] values=p.getString("manual","").split(",");if(!values[0].isEmpty()){custom=new int[values.length];for(int j=0;j<values.length;j++)custom[j]=Integer.parseInt(values[j]);}}catch(Exception ignored){custom=new int[0];}
        audio=(AudioManager)getSystemService(AUDIO_SERVICE);
        focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()).setOnAudioFocusChangeListener(change->{if(change==AudioManager.AUDIOFOCUS_LOSS){resumeOnGain=false;pause();}else if(change==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT){resumeOnGain=isPlaying();pauseInternal(false);}else if(change==AudioManager.AUDIOFOCUS_GAIN){if(resumeOnGain){resumeOnGain=false;resume();}}else if(change==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK&&player!=null){player.setVolume(.2f,.2f);}if(change==AudioManager.AUDIOFOCUS_GAIN&&player!=null)player.setVolume(1,1);}).build();
        session=new MediaSession(this,"UrbanMind Pulse");
        session.setCallback(new MediaSession.Callback(){public void onPlay(){ensureForeground();resume();}public void onPause(){pause();}public void onStop(){stopPlayback();}public void onSkipToNext(){next(false);}public void onSkipToPrevious(){previous();}public void onSeekTo(long pos){seek((int)pos);}});
        session.setSessionActivity(open());session.setActive(true);
        NotificationManager n=getSystemService(NotificationManager.class);n.createNotificationChannel(new NotificationChannel("playback","Reprodução musical",NotificationManager.IMPORTANCE_LOW));
        if(Build.VERSION.SDK_INT>=33)registerReceiver(noisy,new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),Context.RECEIVER_NOT_EXPORTED);else registerReceiver(noisy,new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY));
    }
    @Override public IBinder onBind(Intent i){return binder;}
    @Override public int onStartCommand(Intent i,int flags,int id){
        if(i==null)return START_NOT_STICKY;String action=i.getAction();
        if(PLAY.equals(action)){ensureForeground();play(i.getIntExtra("index",0),true);}
        else if(TOGGLE.equals(action)){if(isPlaying()||loading)pause();else{ensureForeground();resume();}}
        else if(NEXT.equals(action))next(false);else if(PREV.equals(action))previous();else if(STOP.equals(action))stopPlayback();
        return START_NOT_STICKY;
    }
    void replace(List<Track> list){stopPlayback();tracks.clear();tracks.addAll(list);history.clear();index=-1;MusicLibrary.save(this,list);publish();}
    Track current(){return index>=0&&index<tracks.size()?tracks.get(index):null;}
    boolean isPlaying(){try{return prepared&&player!=null&&player.isPlaying();}catch(Exception e){return false;}}
    int position(){try{return prepared?player.getCurrentPosition():0;}catch(Exception e){return 0;}}
    int duration(){try{return prepared?player.getDuration():current()==null?0:(int)current().duration;}catch(Exception e){return 0;}}
    void seek(int ms){if(prepared&&player!=null){player.seekTo(Math.max(0,Math.min(ms,duration())));publish();}}
    void play(int n,boolean remember){
        if(n<0||n>=tracks.size()){stopPlayback();return;}
        if(remember&&index>=0&&index!=n)history.push(index);
        releasePlayer();index=n;error="";loading=true;ensureForeground();
        final int token=++generation;
        try{
            MediaPlayer m=new MediaPlayer();player=m;
            m.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
            m.setWakeMode(this,PowerManager.PARTIAL_WAKE_LOCK);
            m.setDataSource(this,current().content());
            m.setOnPreparedListener(p->{if(token!=generation)return;prepared=true;loading=false;setupEqualizer();resume();});
            m.setOnCompletionListener(p->{if(token==generation)next(true);});
            m.setOnErrorListener((p,w,e)->{if(token==generation)fail("Não foi possível reproduzir este arquivo.");return true;});
            m.prepareAsync();publish();
        }catch(Exception ex){fail("Arquivo indisponível ou formato não suportado.");}
    }
    void fail(String msg){releasePlayer();error=msg;audio.abandonAudioFocusRequest(focus);leaveForeground();publish();}
    void resume(){if(loading)return;if(!prepared){if(!tracks.isEmpty())play(index<0?0:index,false);else leaveForeground();return;}ensureForeground();if(audio.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){error="Outro aplicativo está usando o áudio.";leaveForeground();publish();return;}try{player.start();error="";publish();}catch(Exception e){fail("Falha ao iniciar a reprodução.");}}
    void pause(){resumeOnGain=false;pauseInternal(true);}
    void pauseInternal(boolean abandon){if(loading)releasePlayer();if(isPlaying())player.pause();if(abandon)audio.abandonAudioFocusRequest(focus);publish();if(foreground){stopForeground(STOP_FOREGROUND_DETACH);foreground=false;}}
    void stopPlayback(){releasePlayer();audio.abandonAudioFocusRequest(focus);leaveForeground();publish();stopSelf();}
    void leaveForeground(){if(foreground){stopForeground(STOP_FOREGROUND_REMOVE);foreground=false;}getSystemService(NotificationManager.class).cancel(7);}
    void next(boolean completed){if(tracks.isEmpty())return;if(completed&&repeat==2){play(index,false);return;}int n=index+1;if(shuffle&&tracks.size()>1){n=random.nextInt(tracks.size()-1);if(n>=index&&index>=0)n++;}else if(n>=tracks.size()){if(repeat==1||!completed)n=0;else{stopPlayback();return;}}play(n,true);}
    void previous(){if(position()>3000){seek(0);return;}if(shuffle&&!history.isEmpty()){play(history.pop(),false);return;}if(!tracks.isEmpty())play(index<=0?tracks.size()-1:index-1,false);}
    void setShuffle(boolean v){shuffle=v;history.clear();getSharedPreferences("pulse",0).edit().putBoolean("shuffle",v).apply();publish();}
    void setRepeat(int v){repeat=v;getSharedPreferences("pulse",0).edit().putInt("repeat",v).apply();publish();}
    void releasePlayer(){generation++;prepared=false;loading=false;if(equalizer!=null){try{equalizer.release();}catch(Exception ignored){}equalizer=null;}if(player!=null){try{player.release();}catch(Exception ignored){}player=null;}}
    void setupEqualizer(){try{equalizer=new Equalizer(0,player.getAudioSessionId());equalizer.setEnabled(true);applyPreset(preset);}catch(Exception ignored){equalizer=null;}}
    static final String[] PRESETS={"Normal","Rock","Pop","Jazz","Clássica","Eletrônica","Graves","Manual"};
    static final int[][] CURVES={{0,0,0,0,0},{5,2,-2,3,5},{-1,3,4,2,-1},{4,1,-1,3,4},{4,2,0,2,4},{5,3,-2,2,4},{7,4,0,-1,-2}};
    int bands(){try{return equalizer==null?5:equalizer.getNumberOfBands();}catch(Exception e){return 5;}}
    int bandHz(int b){try{return equalizer==null?new int[]{60,230,910,3600,14000}[b]:equalizer.getCenterFreq((short)b)/1000;}catch(Exception e){return 0;}}
    int minLevel(){try{return equalizer==null?-1500:equalizer.getBandLevelRange()[0];}catch(Exception e){return -1500;}}
    int maxLevel(){try{return equalizer==null?1500:equalizer.getBandLevelRange()[1];}catch(Exception e){return 1500;}}
    int level(int i){try{if(equalizer!=null)return equalizer.getBandLevel((short)i);}catch(Exception ignored){}if("Manual".equals(preset)&&i<custom.length)return custom[i];return curve(preset,i,bands());}
    int curve(String name,int i,int count){int p=Arrays.asList(PRESETS).indexOf(name);if(p<0||p>=CURVES.length)return 0;return 100*CURVES[p][Math.round(i*4f/Math.max(1,count-1))];}
    void applyPreset(String name){preset=name;getSharedPreferences("pulse",0).edit().putString("preset",name).apply();if(equalizer!=null)try{for(int i=0;i<bands();i++)equalizer.setBandLevel((short)i,(short)Math.max(minLevel(),Math.min(maxLevel(),"Manual".equals(name)&&i<custom.length?custom[i]:curve(name,i,bands()))));}catch(Exception ignored){} }
    void setLevel(int i,int v){if(!"Manual".equals(preset)||custom.length!=bands()){int[] a=new int[bands()];for(int j=0;j<a.length;j++)a[j]=level(j);custom=a;}preset="Manual";custom[i]=v;StringBuilder values=new StringBuilder();for(int n:custom){if(values.length()>0)values.append(",");values.append(n);}getSharedPreferences("pulse",0).edit().putString("preset",preset).putString("manual",values.toString()).apply();if(equalizer!=null)try{equalizer.setBandLevel((short)i,(short)v);}catch(Exception ignored){}}
    PendingIntent open(){return PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);}
    PendingIntent action(String a){return PendingIntent.getService(this,a.hashCode(),new Intent(this,PlaybackService.class).setAction(a),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);}
    Notification notification(){Track t=current();return new Notification.Builder(this,"playback").setSmallIcon(com.urbanmind.music.R.drawable.ic_notification).setContentTitle(t==null?"UrbanMind Pulse":t.title).setContentText(t==null?"Sua biblioteca":t.artist).setContentIntent(open()).setOngoing(isPlaying()||loading).setVisibility(Notification.VISIBILITY_PUBLIC).addAction(new Notification.Action.Builder(android.R.drawable.ic_media_previous,"Anterior",action(PREV)).build()).addAction(new Notification.Action.Builder(isPlaying()?android.R.drawable.ic_media_pause:android.R.drawable.ic_media_play,isPlaying()?"Pausar":"Tocar",action(TOGGLE)).build()).addAction(new Notification.Action.Builder(android.R.drawable.ic_media_next,"Próxima",action(NEXT)).build()).addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel,"Parar",action(STOP)).build()).setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken()).setShowActionsInCompactView(0,1,2)).build();}
    void ensureForeground(){if(!foreground){startForeground(7,notification());foreground=true;}}
    void publish(){Track t=current();if(t!=null)session.setMetadata(new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE,t.title).putString(MediaMetadata.METADATA_KEY_ARTIST,t.artist).putString(MediaMetadata.METADATA_KEY_ALBUM,t.album).putLong(MediaMetadata.METADATA_KEY_DURATION,duration()).build());session.setPlaybackState(new PlaybackState.Builder().setActions(PlaybackState.ACTION_PLAY|PlaybackState.ACTION_PAUSE|PlaybackState.ACTION_PLAY_PAUSE|PlaybackState.ACTION_STOP|PlaybackState.ACTION_SKIP_TO_NEXT|PlaybackState.ACTION_SKIP_TO_PREVIOUS|PlaybackState.ACTION_SEEK_TO).setState(loading?PlaybackState.STATE_BUFFERING:isPlaying()?PlaybackState.STATE_PLAYING:prepared?PlaybackState.STATE_PAUSED:PlaybackState.STATE_STOPPED,position(),isPlaying()?1f:0f).build());if(foreground)getSystemService(NotificationManager.class).notify(7,notification());}
    @Override public void onDestroy(){releasePlayer();audio.abandonAudioFocusRequest(focus);unregisterReceiver(noisy);session.release();leaveForeground();super.onDestroy();}
}
