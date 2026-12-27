package com.urbanmind.music;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

public class MainActivity extends Activity {
    static final int BG=0xff101019, CARD=0xff1c1c29, PANEL=0xff242437, INK=0xfff7f7fa, SOFT=0xffa6a6ba, LIME=0xffc4ff70, VIOLET=0xff9b85ff;
    PlaybackService service; boolean bound=false, binding=false, scanning=false, dragging=false;
    LinearLayout root,body,mini,nav; TextView title,subtitle,elapsed,total,play,shuffle,repeat,miniTitle,miniPlay,scanStatus;
    SeekBar scrub; ArtView cover; int tab=0; String query="",group="Faixas",activeGroup="",artUri=""; Bitmap artwork; String lastTrack=""; int lastBands=-1; boolean lastEqAvailable=false;
    final Handler handler=new Handler(); final ExecutorService worker=Executors.newSingleThreadExecutor(), artWorker=Executors.newSingleThreadExecutor();
    final ArrayList<Integer> shown=new ArrayList<>();
    final ServiceConnection connection=new ServiceConnection(){public void onServiceConnected(ComponentName n,IBinder b){service=((PlaybackService.LocalBinder)b).service();bound=true;render();}public void onServiceDisconnected(ComponentName n){bound=false;service=null;}};
    final Runnable ticker=new Runnable(){public void run(){refresh();handler.postDelayed(this,350);}};
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        root=vertical();root.setBackgroundColor(BG);root.setClipToPadding(false);
        root.setOnApplyWindowInsetsListener((v,insets)->{android.graphics.Insets i=Build.VERSION.SDK_INT>=30?insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()):null;if(i!=null)v.setPadding(i.left,i.top,i.right,i.bottom);return insets;});
        setContentView(root);render();
        binding=bindService(new Intent(this,PlaybackService.class),connection,BIND_AUTO_CREATE);
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED&&!getPreferences(0).getBoolean("asked",false)){getPreferences(0).edit().putBoolean("asked",true).apply();requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},22);}
    }
    @Override protected void onResume(){super.onResume();handler.removeCallbacks(ticker);handler.post(ticker);}
    @Override protected void onPause(){handler.removeCallbacks(ticker);super.onPause();}
    @Override protected void onDestroy(){if(binding)unbindService(connection);worker.shutdown();artWorker.shutdown();handler.removeCallbacksAndMessages(null);super.onDestroy();}
    int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    LinearLayout vertical(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    LinearLayout horizontal(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    TextView text(String s,int sp,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextColor(color);t.setTextSize(sp);t.setFontFeatureSettings("kern");t.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));return t;}
    TextView label(String s,int sp,int color){TextView t=text(s,sp,color,false);t.setSingleLine(true);t.setEllipsize(TextUtils.TruncateAt.END);return t;}
    GradientDrawable shape(int color,float radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    LinearLayout.LayoutParams lp(int w,int h){return new LinearLayout.LayoutParams(w<0?w:dp(w),h<0?h:dp(h));}
    void add(LinearLayout parent,View child,int w,int h){parent.addView(child,lp(w,h));}
    void gap(LinearLayout l,int h){add(l,new View(this),1,h);}
    void hgap(LinearLayout l,int w){add(l,new View(this),w,1);}
    void weight(LinearLayout l,View v){l.addView(v,new LinearLayout.LayoutParams(0,-2,1));}
    void padding(View v,int l,int t,int r,int b){v.setPadding(dp(l),dp(t),dp(r),dp(b));}
    TextView button(String s,int sp,int fg,int bg,Runnable action){TextView t=text(s,sp,fg,true);t.setGravity(Gravity.CENTER);t.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff),shape(bg,18),null));padding(t,10,4,10,4);t.setOnClickListener(v->action.run());return t;}
    TextView icon(String s,String desc,int color,int bg,Runnable action){TextView t=button(s,23,color,bg,action);t.setContentDescription(desc);return t;}
    void start(String action,int index){if(service==null)return;Intent i=new Intent(this,PlaybackService.class).setAction(action).putExtra("index",index);startForegroundService(i);}
    void toggle(){if(service==null)return;if(service.isPlaying()||service.loading)service.pause();else if(service.tracks.isEmpty())chooseFolder();else start(PlaybackService.TOGGLE,0);refresh();}
    void playIndex(int i){if(service==null)return;start(PlaybackService.PLAY,i);tab=0;render();}
    void next(){if(service!=null&&!service.tracks.isEmpty())start(PlaybackService.NEXT,0);}
    void prev(){if(service!=null&&!service.tracks.isEmpty())start(PlaybackService.PREV,0);}
    void render(){
        root.removeAllViews();title=subtitle=elapsed=total=play=shuffle=repeat=miniTitle=miniPlay=scanStatus=null;scrub=null;cover=null;
        LinearLayout header=horizontal();padding(header,22,14,22,8);
        TextView brand=text("pulse.",32,LIME,true);brand.setLetterSpacing(-.06f);weight(header,brand);
        TextView folder=button("＋  Pasta",14,INK,CARD,this::chooseFolder);folder.setContentDescription("Selecionar pasta de músicas");add(header,folder,100,42);add(root,header,-1,-2);
        body=vertical();root.addView(body,new LinearLayout.LayoutParams(-1,0,1));
        if(tab==0)now();else if(tab==1)library();else equalizer();
        if(tab!=0)miniPlayer();
        nav=horizontal();padding(nav,14,6,14,10);String[] names={"Agora","Biblioteca","Equalizador"};String[] icons={"◉","☷","≋"};
        for(int i=0;i<3;i++){final int which=i;TextView t=button(icons[i]+"\n"+names[i],13,i==tab?LIME:SOFT,i==tab?CARD:BG,()->{tab=which;render();});t.setContentDescription(names[i]);nav.addView(t,new LinearLayout.LayoutParams(0,dp(54),1));}add(root,nav,-1,-2);refresh();
    }
    ScrollView scroll(LinearLayout parent){ScrollView s=new ScrollView(this);s.setFillViewport(false);s.setClipToPadding(false);s.setVerticalScrollBarEnabled(false);parent.addView(s,new LinearLayout.LayoutParams(-1,0,1));return s;}
    void now(){
        ScrollView s=scroll(body);LinearLayout c=vertical();padding(c,22,8,22,14);s.addView(c);
        LinearLayout kicker=horizontal();TextView k=text("EM REPRODUÇÃO",11,SOFT,true);k.setLetterSpacing(.14f);weight(kicker,k);add(kicker,text("LOCAL  ●",11,LIME,true),-2,-2);add(c,kicker,-1,-2);gap(c,14);
        cover=new ArtView();int coverSize=Math.min(340,Math.min((int)(getResources().getDisplayMetrics().widthPixels/getResources().getDisplayMetrics().density)-44, (int)(getResources().getDisplayMetrics().heightPixels/getResources().getDisplayMetrics().density)*40/100));coverSize=Math.max(160,coverSize);LinearLayout.LayoutParams a=lp(coverSize,coverSize);a.gravity=Gravity.CENTER_HORIZONTAL;c.addView(cover,a);gap(c,17);
        title=label("Sua música, seu ritmo.",25,INK);title.setTypeface(Typeface.create("sans-serif-medium",0));add(c,title,-1,-2);gap(c,4);
        subtitle=label("Escolha uma pasta para começar",14,SOFT);add(c,subtitle,-1,-2);gap(c,15);
        scrub=new SeekBar(this);scrub.setMax(1);scrub.setProgressTintList(ColorStateList.valueOf(LIME));scrub.setThumbTintList(ColorStateList.valueOf(LIME));scrub.setProgressBackgroundTintList(ColorStateList.valueOf(0xff363649));padding(scrub,8,0,8,0);
        scrub.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar s,int v,boolean user){if(user&&elapsed!=null)elapsed.setText(time(v));}public void onStartTrackingTouch(SeekBar s){dragging=true;}public void onStopTrackingTouch(SeekBar s){if(service!=null)service.seek(s.getProgress());dragging=false;}});add(c,scrub,-1,30);
        LinearLayout times=horizontal();elapsed=text("0:00",12,SOFT,false);weight(times,elapsed);total=text("0:00",12,SOFT,false);add(times,total,-2,-2);add(c,times,-1,-2);gap(c,12);
        LinearLayout controls=horizontal();controls.setGravity(Gravity.CENTER);
        shuffle=icon("⤨","Modo aleatório",SOFT,CARD,()->{if(service!=null){service.setShuffle(!service.shuffle);refresh();}});add(controls,shuffle,44,50);hgap(controls,4);
        add(controls,icon("⏮","Faixa anterior",INK,BG,this::prev),44,58);hgap(controls,4);
        play=icon("▶","Reproduzir ou pausar",BG,LIME,this::toggle);play.setTextSize(31);play.setBackground(new RippleDrawable(ColorStateList.valueOf(0x44000000),shape(LIME,40),null));add(controls,play,70,70);hgap(controls,4);
        add(controls,icon("⏭","Próxima faixa",INK,BG,this::next),44,58);hgap(controls,4);
        repeat=icon("↻","Modo de repetição",SOFT,CARD,()->{if(service!=null){service.setRepeat((service.repeat+1)%3);refresh();}});add(controls,repeat,44,50);add(c,controls,-1,-2);gap(c,15);
        LinearLayout actions=horizontal();TextView stop=button("■  Parar",13,SOFT,CARD,()->{if(service!=null)service.stopPlayback();refresh();});actions.addView(stop,new LinearLayout.LayoutParams(0,dp(44),1));hgap(actions,10);
        TextView library=button("☷  Biblioteca",13,INK,CARD,()->{tab=1;render();});actions.addView(library,new LinearLayout.LayoutParams(0,dp(44),1));add(c,actions,-1,-2);gap(c,8);
    }
    void library(){
        padding(body,22,10,22,0);add(body,text("Sua biblioteca",28,INK,true),-1,-2);gap(body,4);
        scanStatus=text(scanning?"Buscando músicas…":service==null?"Carregando…":service.tracks.size()+" faixas no dispositivo",13,SOFT,false);add(body,scanStatus,-1,-2);gap(body,15);
        EditText search=new EditText(this);search.setSingleLine(true);search.setTextSize(15);search.setTextColor(INK);search.setHintTextColor(SOFT);search.setHint("Buscar música, artista, álbum…");search.setBackground(shape(CARD,15));padding(search,14,10,14,10);search.setText(query);add(body,search,-1,48);gap(body,12);
        HorizontalScrollView chips=new HorizontalScrollView(this);chips.setHorizontalScrollBarEnabled(false);LinearLayout cats=horizontal();for(String cat:new String[]{"Faixas","Artistas","Álbuns","Pastas"}){add(cats,button(cat,13,cat.equals(group)?BG:SOFT,cat.equals(group)?LIME:CARD,()->{group=cat;activeGroup="";render();}),-2,38);hgap(cats,7);}chips.addView(cats);add(body,chips,-1,42);gap(body,10);
        if(!activeGroup.isEmpty()){add(body,button("‹  "+activeGroup,14,LIME,CARD,()->{activeGroup="";render();}),-1,40);gap(body,6);}
        ListView list=new ListView(this);list.setDivider(new android.graphics.drawable.ColorDrawable(0xff282836));list.setDividerHeight(dp(1));list.setSelector(shape(PANEL,12));list.setPadding(0,0,0,dp(8));list.setClipToPadding(false);
        body.addView(list,new LinearLayout.LayoutParams(-1,0,1));TextView empty=text("Nenhuma faixa.\nSelecione uma pasta com seus arquivos de áudio.",15,SOFT,false);empty.setGravity(Gravity.CENTER);padding(empty,12,18,12,18);body.addView(empty,new LinearLayout.LayoutParams(-1,0,1));list.setEmptyView(empty);
        ArrayList<String> groups=new ArrayList<>();
        BaseAdapter adapter=new BaseAdapter(){
            public int getCount(){return grouped()?groups.size():shown.size();}public Object getItem(int i){return grouped()?groups.get(i):service.tracks.get(shown.get(i));}public long getItemId(int i){return i;}
            public View getView(int pos,View old,android.view.ViewGroup parent){
                LinearLayout row=horizontal();padding(row,0,9,0,9);TextView tile=text(grouped()?"◈":"♫",22,pos%2==0?LIME:VIOLET,true);tile.setGravity(Gravity.CENTER);tile.setBackground(shape(pos%2==0?0xff30382d:0xff302842,12));add(row,tile,47,47);hgap(row,12);
                LinearLayout meta=vertical();if(grouped()){String g=groups.get(pos);add(meta,label(g,15,INK),-1,-2);add(meta,label("Abrir coleção",12,SOFT),-1,-2);}else{Track t=service.tracks.get(shown.get(pos));add(meta,label(t.title,15,service.index==shown.get(pos)?LIME:INK),-1,-2);gap(meta,4);add(meta,label(t.artist+"  ·  "+t.folder,12,SOFT),-1,-2);}weight(row,meta);hgap(row,8);add(row,text(grouped()?"›":time((int)service.tracks.get(shown.get(pos)).duration),12,SOFT,false),-2,-2);return row;
            }
        };
        Runnable filter=()->{shown.clear();groups.clear();if(service!=null){String q=query.toLowerCase(Locale.ROOT);TreeSet<String> g=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);for(int i=0;i<service.tracks.size();i++){Track t=service.tracks.get(i);String key=groupKey(t);if(!activeGroup.isEmpty()&&!activeGroup.equals(key))continue;if(!(t.title+" "+t.artist+" "+t.album+" "+t.folder).toLowerCase(Locale.ROOT).contains(q))continue;shown.add(i);if(grouped())g.add(key);}groups.addAll(g);}adapter.notifyDataSetChanged();};
        list.setAdapter(adapter);filter.run();list.setOnItemClickListener((p,v,pos,id)->{if(grouped()){activeGroup=groups.get(pos);render();}else playIndex(shown.get(pos));});
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int before,int count){query=s.toString();filter.run();}public void afterTextChanged(Editable e){}});
        body.setFocusableInTouchMode(true);body.requestFocus();
    }
    boolean grouped(){return !group.equals("Faixas")&&activeGroup.isEmpty();}
    String groupKey(Track t){switch(group){case "Artistas":return t.artist;case "Álbuns":return t.album;case "Pastas":return t.folder;default:return "";}}
    void equalizer(){
        ScrollView sc=scroll(body);LinearLayout c=vertical();padding(c,22,9,22,15);sc.addView(c);add(c,text("Equalizador",28,INK,true),-1,-2);gap(c,6);
        boolean available=service!=null&&service.equalizer!=null;lastEqAvailable=available;
        TextView note=text(available?"Ajuste o som ao seu estilo.":"Escolha um perfil. O efeito é ativado ao tocar uma faixa, se o aparelho oferecer suporte.",13,SOFT,false);add(c,note,-1,-2);gap(c,17);
        String preset=service==null?"Normal":service.preset;
        LinearLayout hero=vertical();hero.setBackground(shape(CARD,22));padding(hero,16,16,16,14);
        LinearLayout h=horizontal();weight(h,text("PERFIL DE SOM",11,SOFT,true));add(h,text(preset,14,LIME,true),-2,-2);add(hero,h,-1,-2);gap(hero,11);
        for(int i=0;i<PlaybackService.PRESETS.length;i+=2){LinearLayout row=horizontal();for(int j=i;j<i+2;j++){String p=PlaybackService.PRESETS[j];boolean selected=p.equals(preset);TextView b=button(p,14,selected?BG:INK,selected?LIME:PANEL,()->{if(service!=null){service.applyPreset(p);render();}});row.addView(b,new LinearLayout.LayoutParams(0,dp(42),1));if(j==i)hgap(row,8);}add(hero,row,-1,-2);gap(hero,8);}add(c,hero,-1,-2);gap(c,16);
        LinearLayout levels=vertical();levels.setBackground(shape(CARD,22));padding(levels,15,16,15,12);add(levels,text("Ajuste manual",17,INK,true),-1,-2);gap(levels,8);
        int bands=service==null?5:service.bands();lastBands=bands;
        for(int b=0;b<bands;b++){final int idx=b;int hz=service==null?new int[]{60,230,910,3600,14000}[b]:service.bandHz(b);int low=service==null?-1500:service.minLevel(),high=service==null?1500:service.maxLevel(),v=service==null?0:service.level(b);LinearLayout row=horizontal();TextView freq=text(hz>=1000?String.format(Locale.US,"%.1f kHz",hz/1000f):hz+" Hz",12,SOFT,true);add(row,freq,60,-2);SeekBar bar=new SeekBar(this);bar.setMax(high-low);bar.setProgress(v-low);bar.setProgressTintList(ColorStateList.valueOf(VIOLET));bar.setThumbTintList(ColorStateList.valueOf(LIME));row.addView(bar,new LinearLayout.LayoutParams(0,dp(38),1));TextView db=text(db(v),12,LIME,true);db.setGravity(Gravity.END);add(row,db,53,-2);bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int val,boolean user){if(user&&service!=null){service.setLevel(idx,val+low);db.setText(db(val+low));}}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){render();}});add(levels,row,-1,-2);}
        add(c,levels,-1,-2);gap(c,10);add(c,text("A disponibilidade e as frequências dependem do dispositivo Android.",12,SOFT,false),-1,-2);
    }
    String db(int v){return String.format(Locale.US,"%+.1f dB",v/100f);}
    void miniPlayer(){mini=horizontal();mini.setBackground(shape(PANEL,20));padding(mini,13,8,8,8);
        TextView art=text("♫",25,LIME,true);art.setGravity(Gravity.CENTER);add(mini,art,42,44);hgap(mini,9);miniTitle=label("Nenhuma faixa",14,INK);weight(mini,miniTitle);miniTitle.setOnClickListener(v->{tab=0;render();});miniPlay=icon("▶","Reproduzir ou pausar",BG,LIME,this::toggle);add(mini,miniPlay,46,44);hgap(mini,6);add(mini,icon("⏭","Próxima faixa",INK,PANEL,this::next),43,44);
        LinearLayout.LayoutParams p=lp(-1,60);p.setMargins(dp(16),dp(5),dp(16),dp(4));root.addView(mini,p);
    }
    void refresh(){
        if(service==null)return;Track t=service.current();String key=t==null?"":t.uri;
        if(title!=null){title.setText(t==null?"Sua música, seu ritmo.":t.title);subtitle.setText(!service.error.isEmpty()?service.error:t==null?"Escolha uma pasta para começar":t.artist+"  ·  "+t.album);}
        if(play!=null)play.setText(service.loading?"…":service.isPlaying()?"Ⅱ":"▶");
        if(miniTitle!=null)miniTitle.setText(t==null?"Nenhuma faixa":t.title+"  ·  "+t.artist);if(miniPlay!=null)miniPlay.setText(service.isPlaying()?"Ⅱ":"▶");
        if(shuffle!=null)shuffle.setTextColor(service.shuffle?LIME:SOFT);
        if(repeat!=null){repeat.setTextColor(service.repeat>0?LIME:SOFT);repeat.setText(service.repeat==2?"↻¹":"↻");}
        if(scrub!=null&&!dragging){scrub.setMax(Math.max(1,service.duration()));scrub.setProgress(service.position());elapsed.setText(time(service.position()));total.setText(time(service.duration()));}
        if(cover!=null){if(!key.equals(artUri)){artUri=key;artwork=null;cover.invalidate();if(t!=null){artWorker.execute(()->{Bitmap bmp=null;MediaMetadataRetriever m=new MediaMetadataRetriever();try{m.setDataSource(this,t.content());byte[] data=m.getEmbeddedPicture();if(data!=null){BitmapFactory.Options opt=new BitmapFactory.Options();opt.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(data,0,data.length,opt);opt.inSampleSize=Math.max(1,Math.max(opt.outWidth,opt.outHeight)/700);opt.inJustDecodeBounds=false;bmp=BitmapFactory.decodeByteArray(data,0,data.length,opt);}}catch(Exception ignored){}finally{try{m.release();}catch(Exception ignored){}}final Bitmap result=bmp;runOnUiThread(()->{if(!isDestroyed()&&artUri.equals(key)){artwork=result;if(cover!=null)cover.invalidate();}});});}}cover.invalidate();}
        if(tab==2&&(lastBands!=service.bands()||lastEqAvailable!=(service.equalizer!=null)))render();
        lastTrack=key;
    }
    String time(int ms){int sec=Math.max(0,ms/1000);return String.format(Locale.ROOT,"%d:%02d",sec/60,sec%60);}
    void chooseFolder(){if(scanning||service==null)return;Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION|Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);startActivityForResult(i,42);}
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request!=42||result!=RESULT_OK||data==null||data.getData()==null)return;Uri tree=data.getData();try{getContentResolver().takePersistableUriPermission(tree,data.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception e){Toast.makeText(this,"Não foi possível manter acesso à pasta.",Toast.LENGTH_LONG).show();return;}scanning=true;tab=1;render();worker.execute(()->{try{ArrayList<Track> items=MusicLibrary.scan(this,tree,n->{if(n%10==0)runOnUiThread(()->{if(scanStatus!=null)scanStatus.setText("Encontradas "+n+" faixas…");});});runOnUiThread(()->{if(isDestroyed())return;scanning=false;if(service!=null&&!items.isEmpty()){service.replace(items);query="";activeGroup="";}else Toast.makeText(this,"Nenhuma música encontrada. Biblioteca anterior preservada.",Toast.LENGTH_LONG).show();render();});}catch(Exception e){runOnUiThread(()->{if(isDestroyed())return;scanning=false;Toast.makeText(this,"Falha ao ler a pasta selecionada.",Toast.LENGTH_LONG).show();render();});}});}
    class ArtView extends View{
        final Paint p=new Paint(3);ArtView(){super(MainActivity.this);setContentDescription("Capa do álbum");}
        @Override protected void onDraw(Canvas c){float w=getWidth(),h=getHeight();if(w==0||h==0)return;Path mask=new Path();mask.addRoundRect(new RectF(0,0,w,h),dp(25),dp(25),Path.Direction.CW);c.save();c.clipPath(mask);
            if(artwork!=null){float scale=Math.max(w/artwork.getWidth(),h/artwork.getHeight());float bw=artwork.getWidth()*scale,bh=artwork.getHeight()*scale;c.drawBitmap(artwork,null,new RectF((w-bw)/2,(h-bh)/2,(w+bw)/2,(h+bh)/2),p);}
            else{p.setShader(new LinearGradient(0,0,w,h,new int[]{0xff232044,0xff34265b,0xff151521},null,Shader.TileMode.CLAMP));c.drawRect(0,0,w,h,p);p.setShader(null);
                float cx=w*.52f,cy=h*.48f;for(int j=0;j<23;j++){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(Math.max(1,w/350));p.setColor(j%5==0?0x999b85ff:0x329b85ff);c.drawCircle(cx,cy,w*(.10f+j*.018f),p);}p.setStyle(Paint.Style.FILL);
                p.setShader(new LinearGradient(cx-w*.2f,cy-w*.2f,cx+w*.2f,cy+w*.2f,LIME,0xff54d8be,Shader.TileMode.CLAMP));c.drawCircle(cx,cy,w*.213f,p);p.setShader(null);p.setColor(BG);c.drawCircle(cx,cy,w*.048f,p);
                p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(w*.015f);p.setStrokeCap(Paint.Cap.ROUND);p.setColor(LIME);Path line=new Path();line.moveTo(w*.10f,h*.78f);line.lineTo(w*.29f,h*.78f);line.lineTo(w*.35f,h*.67f);line.lineTo(w*.43f,h*.88f);line.lineTo(w*.52f,h*.72f);line.lineTo(w*.58f,h*.78f);line.lineTo(w*.90f,h*.78f);c.drawPath(line,p);p.setStyle(Paint.Style.FILL);p.setTypeface(Typeface.create("sans-serif-medium",0));p.setTextSize(w*.038f);p.setColor(0xffe3dfff);c.drawText("URBANMIND  /  PULSE",w*.08f,h*.12f,p);
            }c.restore();
        }
    }
}
