package com.systechno.aeroify;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import org.json.*;
import javax.net.ssl.HttpsURLConnection;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

public final class MainActivity extends Activity {
    private static final String[] PKG={"com.spotify.music","com.google.android.apps.youtube.music","com.apple.android.music","deezer.android.app","com.aspiro.tidal","com.amazon.mp3"};
    private static final String[] SERVICES={"Spotify","YouTube Music","Apple Music","Deezer","TIDAL","Amazon Music"};
    private static final String MANIFEST="https://raw.githubusercontent.com/spicetify/spicetify-themes/master/manifest.json";
    private static final int OPEN_IMAGE=10, OPEN_PALETTE=11, EXPORT_PALETTE=12;
    private final Handler clock=new Handler(Looper.getMainLooper());
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private SharedPreferences prefs;
    private SpotifyLibrary spotify;
    private int libraryCategory=0, librarySeq=0;
    private boolean libraryBusy=false,libraryGrid=true;
    private String libraryUrl="",libraryFilter="",libraryError="";
    private SpotifyLibrary.Page libraryData;
    private final ArrayList<String> libraryHistory=new ArrayList<>();
    private LinearLayout libraryResults;
    private final ExecutorService artExecutor=Executors.newFixedThreadPool(3);
    private final android.util.LruCache<String,Bitmap> imageCache=new android.util.LruCache<String,Bitmap>(8*1024*1024){@Override protected int sizeOf(String k,Bitmap b){return b.getByteCount();}};
    private ThemeEngine.Palette palette;
    private String wallpaper="aero", selectedPkg="";
    private int dim=33, glass=87, radius=24, neon=65, page=0;
    private boolean seeking=false, active=false;
    private FrameLayout root;
    private LinearLayout body;
    private TextView status, track, artist, times;
    private ImageView artwork;
    private Button play, previous, next, source, connect;
    private SeekBar seek;
    private Object lastTrackKey;
    private MediaSessionManager media;
    private MediaController selected;
    private List<MediaController> sessions=new ArrayList<>();
    private Bitmap wallpaperBitmap;
    private final Runnable tick=new Runnable(){public void run(){if(!active)return; refreshSessions(); clock.postDelayed(this,700);}};
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs=getSharedPreferences("aeroify",MODE_PRIVATE);
        spotify=new SpotifyLibrary(this);libraryGrid=prefs.getBoolean("library_grid",true);
        media=(MediaSessionManager)getSystemService(MEDIA_SESSION_SERVICE);
        load();
        render();onSpotifyCallback(getIntent());
    }
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);onSpotifyCallback(intent);}
    @Override protected void onResume(){super.onResume();active=true;clock.removeCallbacks(tick);clock.post(tick);}
    @Override protected void onPause(){active=false;clock.removeCallbacks(tick);super.onPause();}
    @Override protected void onDestroy(){clock.removeCallbacks(tick);io.shutdownNow();artExecutor.shutdownNow();imageCache.evictAll();super.onDestroy();}
    private void load() {
        palette=new ThemeEngine.Palette(prefs.getString("theme",ThemeEngine.AQUA.name),prefs.getInt("bg",ThemeEngine.AQUA.background),prefs.getInt("surface",ThemeEngine.AQUA.surface),prefs.getInt("accent",ThemeEngine.AQUA.accent),prefs.getInt("text",ThemeEngine.AQUA.text),prefs.getInt("subtext",ThemeEngine.AQUA.subtext));
        wallpaper=prefs.getString("wallpaper","aero"); selectedPkg=prefs.getString("session","");
        dim=prefs.getInt("dim",33);glass=prefs.getInt("glass",87);radius=prefs.getInt("radius",24);neon=prefs.getInt("neon",65);
        readWallpaper();
    }
    private void save(){prefs.edit().putString("theme",palette.name).putInt("bg",palette.background).putInt("surface",palette.surface).putInt("accent",palette.accent).putInt("text",palette.text).putInt("subtext",palette.subtext).putString("wallpaper",wallpaper).putString("session",selectedPkg).putInt("dim",dim).putInt("glass",glass).putInt("radius",radius).putInt("neon",neon).apply();}
    private void readWallpaper(){
        wallpaperBitmap=null;
        try {
            if("aero".equals(wallpaper)){
                try(InputStream in=new android.util.Base64InputStream(getAssets().open("aero-lagoona.b64"),android.util.Base64.DEFAULT)){wallpaperBitmap=BitmapFactory.decodeStream(in);}
            }else if("custom".equals(wallpaper)){wallpaperBitmap=BitmapFactory.decodeFile(new File(getFilesDir(),"wallpaper.jpg").getAbsolutePath());}
        }catch(Exception ignored){}
    }
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private int withAlpha(int c,int a){return (Math.max(0,Math.min(a,255))<<24)|(c&0xffffff);}
    private GradientDrawable shape(int color,int rad,int stroke,int width){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(rad));if(width>0)d.setStroke(dp(width),stroke);return d;
    }
    private LinearLayout vertical(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout horizontal(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private TextView label(String text,int sp,int color,boolean bold){TextView t=new TextView(this);t.setText(text);t.setTextSize(sp);t.setTextColor(color);t.setIncludeFontPadding(true);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
    private Button button(String text,boolean primary,Runnable click){
        Button b=new Button(this);b.setText(text);b.setTextSize(14);b.setAllCaps(false);b.setMinHeight(dp(48));b.setPadding(dp(10),dp(8),dp(10),dp(8));b.setTextColor(primary?ThemeEngine.foreground(palette.accent):ThemeEngine.foreground(palette.surface));
        b.setBackground(shape(primary?palette.accent:palette.surface,Math.max(12,radius),withAlpha(palette.accent,primary?255:100),1));b.setOnClickListener(v->click.run());return b;
    }
    private void add(LinearLayout l,View v,int h){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,h<0?h:dp(h));p.bottomMargin=dp(10);l.addView(v,p);}
    private void weighted(LinearLayout l,View v){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(48),1);p.setMargins(dp(3),0,dp(3),0);l.addView(v,p);}
    private LinearLayout card(){
        LinearLayout outer=vertical();outer.setPadding(dp(14),dp(14),dp(14),dp(14));outer.setBackground(shape(withAlpha(palette.surface,Math.max(180,glass*255/100)),radius,withAlpha(palette.accent,Math.max(20,neon*2)),neon>0?1:0));return outer;
    }
    private void title(LinearLayout parent,String text){add(parent,label(text,19,palette.text,true),-2);}
    private void desc(LinearLayout parent,String text){add(parent,label(text,14,palette.subtext,false),-2);}
    private void render(){
        if(isFinishing())return;
        getWindow().setStatusBarColor(palette.background);getWindow().setNavigationBarColor(palette.background);
        int flags=0;if(ThemeEngine.foreground(palette.background)==0xff101010){flags=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;}
        getWindow().getDecorView().setSystemUiVisibility(flags);
        root=new FrameLayout(this);root.setBackgroundColor(palette.background);
        if(wallpaperBitmap!=null){ImageView bg=new ImageView(this);bg.setImageBitmap(wallpaperBitmap);bg.setScaleType(ImageView.ScaleType.CENTER_CROP);root.addView(bg,new FrameLayout.LayoutParams(-1,-1));
            View tint=new View(this);tint.setBackgroundColor(withAlpha(palette.background,Math.max(90,dim*255/100)));root.addView(tint,new FrameLayout.LayoutParams(-1,-1));}
        if(neon>0){for(int i=4;i>=0;i--){View glow=new View(this);glow.setBackground(shape(0x00000000,radius+11+i*2,withAlpha(palette.accent,(int)(neon*(i==0?1.9:(5-i)*.11))),i==0?1:2));FrameLayout.LayoutParams g=new FrameLayout.LayoutParams(-1,-1);int pad=dp(8+i);g.setMargins(pad,pad,pad,pad);root.addView(glow,g);}}
        LinearLayout column=vertical();column.setPadding(dp(20),dp(17),dp(20),dp(12));root.addView(column,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout header=horizontal();
        LinearLayout brand=vertical();TextView name=label("Aeroify",31,palette.text,true);brand.addView(name);brand.addView(label("MUSIC HUB  /  "+palette.name,11,palette.subtext,false));
        header.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
        add(column,header,-2);
        LinearLayout nav=horizontal();String[] tabs={"Escuchar","Studio","Temas","Biblioteca"};for(int i=0;i<tabs.length;i++){final int idx=i;Button tab=button(tabs[i],page==i,()->{page=idx;render();});tab.setTextSize(12);tab.setPadding(dp(2),dp(6),dp(2),dp(6));weighted(nav,tab);}
        add(column,nav,48);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(false);scroll.setClipToPadding(false);body=vertical();body.setPadding(0,dp(6),0,dp(6));scroll.addView(body,new ScrollView.LayoutParams(-1,-2));column.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        lastTrackKey=null;track=null;artist=null;artwork=null;times=null;seek=null;play=null;previous=null;next=null;status=null;source=null;connect=null;seeking=false;
        libraryResults=null;
        if(page==0) playerPage();else if(page==1) studioPage();else if(page==2) themesPage();else libraryPage();
        setContentView(root);refreshSessions();
    }
    private boolean allowed(){try{return ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).isNotificationListenerAccessGranted(new ComponentName(this,MediaAccessService.class));}catch(Exception e){return false;}}
    private void permission(){
        new AlertDialog.Builder(this).setTitle("Conectar reproductores").setMessage("Android requiere acceso a notificaciones para encontrar sesiones multimedia de otras apps. Aeroify solo consulta el estado y los metadatos de reproducción; no lee el contenido de tus mensajes, no solicita contraseñas y no sube las notificaciones. Puedes revocar el acceso en cualquier momento.").setNegativeButton("Cancelar",null).setPositiveButton("Abrir ajustes",(d,w)->startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))).show();
    }
    private void playerPage(){
        LinearLayout connection=card();status=label("Comprobando sesión…",13,palette.subtext,false);add(connection,status,-2);
        connect=button("Conectar reproductores",true,this::permission);add(connection,connect,-2);
        source=button("Elegir sesión",false,this::sessionPicker);add(connection,source,-2);
        add(connection,button("Abrir aplicación musical",false,this::providerPicker),-2);
        add(body,connection,-2);
        LinearLayout now=card();
        TextView tag=label("ESCUCHANDO AHORA",11,palette.subtext,true);add(now,tag,-2);
        artwork=new ImageView(this);artwork.setContentDescription("Portada de la canción o icono de Aeroify");artwork.setScaleType(ImageView.ScaleType.FIT_CENTER);artwork.setBackground(shape(withAlpha(palette.background,195),radius,withAlpha(palette.accent,80),1));artwork.setClipToOutline(true);
        int available=Math.min(340,Math.max(150,(int)(getResources().getDisplayMetrics().widthPixels/getResources().getDisplayMetrics().density)-75));LinearLayout.LayoutParams square=new LinearLayout.LayoutParams(dp(available),dp(available));square.gravity=Gravity.CENTER_HORIZONTAL;square.bottomMargin=dp(14);now.addView(artwork,square);
        track=label("Sin reproducción",28,palette.text,true);track.setMaxLines(3);add(now,track,-2);
        artist=label("Abre tu aplicación de música",15,palette.subtext,false);add(now,artist,-2);
        seek=new SeekBar(this);seek.setMax(1000);seek.setProgressTintList(ColorStateList.valueOf(palette.accent));seek.setThumbTintList(ColorStateList.valueOf(palette.accent));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar b){seeking=true;}
            public void onProgressChanged(SeekBar b,int v,boolean u){if(u&&selected!=null){long dur=duration();times.setText(fmt(dur*v/1000)+"  /  "+fmt(dur));}}
            public void onStopTrackingTouch(SeekBar b){seeking=false;long dur=duration();if(dur>0&&supports(PlaybackState.ACTION_SEEK_TO))send(()->selected.getTransportControls().seekTo(dur*b.getProgress()/1000));}
        });add(now,seek,40);
        times=label("0:00  /  0:00",12,palette.subtext,false);times.setGravity(Gravity.END);add(now,times,-2);
        LinearLayout controls=horizontal();previous=button("⏮",false,()->send(()->selected.getTransportControls().skipToPrevious()));play=button("▶  Reproducir",true,()->send(()->{if(isPlaying())selected.getTransportControls().pause();else selected.getTransportControls().play();}));next=button("⏭",false,()->send(()->selected.getTransportControls().skipToNext()));
        previous.setContentDescription("Canción anterior");next.setContentDescription("Canción siguiente");controls.addView(previous,new LinearLayout.LayoutParams(dp(58),dp(56)));LinearLayout.LayoutParams middle=new LinearLayout.LayoutParams(0,dp(56),1);middle.setMargins(dp(8),0,dp(8),0);controls.addView(play,middle);controls.addView(next,new LinearLayout.LayoutParams(dp(58),dp(56)));add(now,controls,56);
        add(now,button("Buscar música en la app elegida",false,this::searchDialog),-2);
        desc(now,"La música y las condiciones de acceso pertenecen a tu aplicación musical. Aeroify no descarga ni transmite audio.");
        add(body,now,-2);
    }
    private void refreshSessions(){
        if(!allowed()){sessions=new ArrayList<>();selected=null;updatePlayer();return;}
        try{
            sessions=media.getActiveSessions(new ComponentName(this,MediaAccessService.class));
            MediaController found=null;
            if(!selectedPkg.isEmpty()) for(MediaController c:sessions) if(c.getPackageName().equals(selectedPkg)){found=c;break;}
            if(found==null&&selectedPkg.isEmpty())for(MediaController c:sessions){PlaybackState s=c.getPlaybackState();if(s!=null&&s.getState()==PlaybackState.STATE_PLAYING){found=c;break;}}
            if(found==null&&selectedPkg.isEmpty()&&!sessions.isEmpty())found=sessions.get(0);
            selected=found;
        }catch(SecurityException e){selected=null;sessions=new ArrayList<>();}catch(Exception ignored){}
        updatePlayer();
    }
    private String serviceName(String pkg){for(int i=0;i<PKG.length;i++)if(PKG[i].equals(pkg))return SERVICES[i];try{return getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg,0)).toString();}catch(Exception e){return pkg;}}
    private boolean isPlaying(){try{return selected!=null&&selected.getPlaybackState()!=null&&selected.getPlaybackState().getState()==PlaybackState.STATE_PLAYING;}catch(Exception e){return false;}}
    private boolean supports(long action){try{return selected!=null&&selected.getPlaybackState()!=null&&(selected.getPlaybackState().getActions()&action)!=0;}catch(Exception e){return false;}}
    private long duration(){try{return Math.max(0,selected.getMetadata().getLong(MediaMetadata.METADATA_KEY_DURATION));}catch(Exception e){return 0;}}
    private void send(Runnable r){if(!allowed()||selected==null){toast("No hay una sesión activa");return;}try{r.run();clock.postDelayed(this::refreshSessions,120);}catch(Exception e){toast("La aplicación no aceptó ese control");}}
    private String fmt(long ms){long s=Math.max(0,ms/1000);return String.format(Locale.ROOT,"%d:%02d",s/60,s%60);}
    private void enabled(View v,boolean ok){v.setEnabled(ok);v.setAlpha(ok?1f:.48f);}
    private void updatePlayer(){
        if(track==null)return;
        boolean grant=allowed();
        connect.setVisibility(grant?View.GONE:View.VISIBLE);
        status.setText(!grant?"Permiso de conexión pendiente":selected==null?"Listo · abre una app e inicia una canción":"Conectado · "+serviceName(selected.getPackageName()));
        source.setText(selected==null?"Elegir sesión":serviceName(selected.getPackageName())+"  ▾");enabled(source,grant);
        if(selected==null){track.setText("Sin reproducción");artist.setText(grant?"Inicia música desde una app oficial.":"Concede acceso para ver el reproductor.");artwork.setImageResource(R.drawable.ic_aeroify);lastTrackKey=null;seek.setProgress(0);times.setText("0:00  /  0:00");}
        else try{
            MediaMetadata m=selected.getMetadata();PlaybackState p=selected.getPlaybackState();
            String title=m==null?null:m.getString(MediaMetadata.METADATA_KEY_TITLE), by=m==null?null:m.getString(MediaMetadata.METADATA_KEY_ARTIST);
            track.setText(title==null||title.isEmpty()?"Sin título":title);artist.setText(by==null?"Sesión multimedia":by);
            Object key=selected.getPackageName()+"|"+title+"|"+by+"|"+(m==null?"":m.getString(MediaMetadata.METADATA_KEY_MEDIA_ID));
            Bitmap art=null;if(m!=null){art=m.getBitmap(MediaMetadata.METADATA_KEY_ART);if(art==null)art=m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);if(art==null)art=m.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);}
            if(!Objects.equals(key,lastTrackKey)||artwork.getDrawable()==null){if(art!=null)artwork.setImageBitmap(art);else artwork.setImageResource(R.drawable.ic_aeroify);lastTrackKey=key;}
            long dur=duration(),pos=p==null?0:p.getPosition();if(p!=null&&p.getState()==PlaybackState.STATE_PLAYING&&p.getLastPositionUpdateTime()>0)pos+=(long)((SystemClock.elapsedRealtime()-p.getLastPositionUpdateTime())*p.getPlaybackSpeed());pos=Math.max(0,Math.min(dur>0?dur:Long.MAX_VALUE,pos));
            if(!seeking){seek.setProgress(dur>0?(int)Math.round(pos*1000.0/dur):0);times.setText(fmt(pos)+"  /  "+(dur>0?fmt(dur):"—"));}
        }catch(Exception ignored){}
        play.setText(isPlaying()?"Ⅱ  Pausar":"▶  Reproducir");enabled(play,supports(PlaybackState.ACTION_PLAY_PAUSE)||supports(isPlaying()?PlaybackState.ACTION_PAUSE:PlaybackState.ACTION_PLAY));enabled(previous,supports(PlaybackState.ACTION_SKIP_TO_PREVIOUS));enabled(next,supports(PlaybackState.ACTION_SKIP_TO_NEXT));enabled(seek,duration()>0&&supports(PlaybackState.ACTION_SEEK_TO));
    }
    private void sessionPicker(){if(sessions.isEmpty()){new AlertDialog.Builder(this).setTitle("No hay sesiones activas").setMessage("Inicia una canción en el reproductor oficial.").setNeutralButton("Automático",(d,w)->{selectedPkg="";save();refreshSessions();}).setPositiveButton("Abrir una app",(d,w)->providerPicker()).show();return;}List<MediaController> copy=new ArrayList<>(sessions);String[] names=new String[copy.size()];for(int i=0;i<names.length;i++)names[i]=serviceName(copy.get(i).getPackageName());new AlertDialog.Builder(this).setTitle("Sesiones activas").setItems(names,(d,i)->{selectedPkg=copy.get(i).getPackageName();save();refreshSessions();}).setNeutralButton("Automático",(d,w)->{selectedPkg="";save();refreshSessions();}).show();}
    private void providerPicker(){new AlertDialog.Builder(this).setTitle("Abrir reproductor oficial").setItems(SERVICES,(d,i)->{Intent launch=getPackageManager().getLaunchIntentForPackage(PKG[i]);if(launch==null){toast("Instala "+SERVICES[i]+" desde Google Play");return;}selectedPkg=PKG[i];save();startActivity(launch);}).show();}
    private void searchDialog(){
        if(selected==null||!supports(PlaybackState.ACTION_PLAY_FROM_SEARCH)){providerPicker();return;}
        EditText q=styledField("Artista, álbum o canción","",true);q.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        new AlertDialog.Builder(this).setTitle("Buscar y reproducir").setView(q).setNegativeButton("Cancelar",null).setPositiveButton("Buscar",(d,w)->{String s=q.getText().toString().trim();if(!s.isEmpty())send(()->selected.getTransportControls().playFromSearch(s,null));}).show();
    }
    /** Dedicated Spotify read-only collection; not a streaming client. */
    private void libraryPage(){
        LinearLayout head=card();
        LinearLayout brandRow=horizontal();
        try{ImageView logo=new ImageView(this);logo.setImageDrawable(getPackageManager().getApplicationIcon("com.spotify.music"));logo.setContentDescription("Spotify");LinearLayout.LayoutParams logoLp=new LinearLayout.LayoutParams(dp(32),dp(32));logoLp.rightMargin=dp(10);brandRow.addView(logo,logoLp);}catch(Exception ignored){}
        LinearLayout words=vertical();words.addView(label("Colección personal",22,palette.text,true));
        words.addView(label(spotify.connected()?"Spotify · biblioteca vinculada":"Spotify · conectar biblioteca",12,palette.subtext,false));brandRow.addView(words,new LinearLayout.LayoutParams(0,-2,1));add(head,brandRow,-2);
        if(!spotify.connected()){
            desc(head,"Consulta tus playlists, canciones guardadas, álbumes, artistas y podcasts con autorización de Spotify. La reproducción continúa en su aplicación oficial.");
            Button link=button(libraryBusy?"Conectando…":"Vincular Spotify",true,this::spotifySetup);enabled(link,!libraryBusy);add(head,link,-2);
            add(head,button("Abrir biblioteca en Spotify",false,()->openSpotify("spotify:collection","https://open.spotify.com/collection")), -2);
            if(!libraryError.isEmpty())desc(head,libraryError);
            add(body,head,-2);return;
        }
        LinearLayout actions=horizontal();
        weighted(actions,button("Actualizar",false,()->loadLibrary(spotify.first(libraryCategory),true)));
        weighted(actions,button("Desvincular",false,()->new AlertDialog.Builder(this).setTitle("Desvincular Spotify").setMessage("Se borrará la sesión de Aeroify. Tu biblioteca original no cambiará.").setNegativeButton("Cancelar",null).setPositiveButton("Desvincular",(d,w)->{if(libraryBusy){toast("Espera a que termine la consulta.");return;}spotify.disconnect();resetLibrary();render();}).show()));
        add(head,actions,48);add(body,head,-2);
        HorizontalScrollView chips=new HorizontalScrollView(this);chips.setHorizontalScrollBarEnabled(false);LinearLayout categories=horizontal();chips.addView(categories);
        for(int i=0;i<SpotifyLibrary.CATEGORIES.length;i++){final int k=i;Button b=button(SpotifyLibrary.CATEGORIES[i],libraryCategory==i,()->{if(libraryBusy)return;libraryCategory=k;libraryFilter="";libraryData=null;libraryHistory.clear();libraryUrl="";libraryError="";loadLibrary(spotify.first(k),true);render();});LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,dp(43));p.rightMargin=dp(7);categories.addView(b,p);}
        add(body,chips,46);
        LinearLayout tools=card();LinearLayout row=horizontal();
        EditText filter=styledField("Filtrar esta página",libraryFilter,true);filter.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);row.addView(filter,new LinearLayout.LayoutParams(0,dp(48),1));
        Button clear=button("×",false,()->filter.setText(""));clear.setContentDescription("Borrar filtro");LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(dp(48),dp(48));cp.leftMargin=dp(6);row.addView(clear,cp);
        add(tools,row,48);LinearLayout viewOptions=horizontal();
        weighted(viewOptions,button("▤  Lista",!libraryGrid,()->{libraryGrid=false;prefs.edit().putBoolean("library_grid",false).apply();render();}));
        weighted(viewOptions,button("▦  Mosaico",libraryGrid,()->{libraryGrid=true;prefs.edit().putBoolean("library_grid",true).apply();render();}));
        add(tools,viewOptions,48);add(body,tools,-2);
        libraryResults=vertical();add(body,libraryResults,-2);
        filter.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int b,int c){libraryFilter=s.toString();paintLibraryResults();}public void afterTextChanged(android.text.Editable e){}});
        if(libraryData==null&&!libraryBusy&&libraryError.isEmpty()&&libraryUrl.isEmpty()){loadLibrary(spotify.first(libraryCategory),true);return;}
        paintLibraryResults();
    }
    private void resetLibrary(){librarySeq++;libraryData=null;libraryUrl="";libraryFilter="";libraryError="";libraryHistory.clear();libraryBusy=false;imageCache.evictAll();}
    private void spotifySetup(){
        LinearLayout l=vertical();l.setPadding(dp(18),dp(8),dp(18),dp(8));
        desc(l,"Crea una app en Spotify for Developers. Añade exactamente esta URI a Redirect URIs:");
        TextView redirect=label(SpotifyLibrary.REDIRECT,14,palette.text,true);redirect.setTextIsSelectable(true);add(l,redirect,-2);
        add(l,button("Copiar URI",false,()->{((ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Redirect URI",SpotifyLibrary.REDIRECT));toast("URI copiada");}),-2);
        add(l,button("Abrir Spotify Developer Dashboard",false,()->launchUrl(SpotifyLibrary.DASHBOARD)), -2);
        EditText id=styledField("Client ID (32 caracteres)",spotify.clientId(),true);id.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);add(l,id,52);
        desc(l,"No necesitas ni debes pegar el Client Secret o tu contraseña. La autorización se hace en Spotify y solo solicita permisos de lectura. El acceso personal está limitado a usuarios autorizados.");
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Conexión de biblioteca").setView(l).setNegativeButton("Cancelar",null).setPositiveButton("Autorizar",null).create();
        dialog.setOnShowListener(v->dialog.getButton(-1).setOnClickListener(b->{String client=id.getText().toString().trim();if(!SpotifyLibrary.validClientId(client)){id.setError("Introduce un Client ID válido");return;}try{Uri uri=spotify.begin(client);startActivity(new Intent(Intent.ACTION_VIEW,uri));dialog.dismiss();}catch(Exception err){id.setError("No se pudo iniciar la conexión.");}}));dialog.show();
    }
    private void onSpotifyCallback(Intent intent){
        Uri data=intent==null?null:intent.getData();if(!SpotifyLibrary.isCallback(data))return;
        intent.setData(null);
        resetLibrary();page=3;libraryBusy=true;render();final int ticket=++librarySeq;
        io.execute(()->{try{spotify.finish(data);runOnUiThread(()->{if(ticket!=librarySeq||isFinishing())return;libraryBusy=false;libraryError="";libraryUrl="";if(page==3)render();});}
        catch(Exception e){runOnUiThread(()->{if(ticket!=librarySeq||isFinishing())return;libraryBusy=false;libraryError=safeError(e);if(page==3)render();toast(libraryError);});}});
    }
    private String safeError(Exception e){return e instanceof IOException&&e.getMessage()!=null?e.getMessage():"No se pudo consultar Spotify. Revisa la conexión y vuelve a intentar.";}
    private void launchUrl(String url){try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}catch(Exception e){toast("No hay aplicación para abrir el enlace.");}}
    private void openSpotify(String uri,String web){
        try{Intent i=new Intent(Intent.ACTION_VIEW,Uri.parse(uri));i.setPackage("com.spotify.music");startActivity(i);}
        catch(Exception e){launchUrl(web);}
    }
    private void loadLibrary(String url,boolean reset){
        if(libraryBusy||!spotify.connected())return;
        if(reset){libraryHistory.clear();libraryData=null;libraryUrl="";libraryFilter="";}
        libraryBusy=true;libraryError="";libraryUrl=url;final int ticket=++librarySeq, cat=libraryCategory;
        if(page==3&&libraryResults!=null)paintLibraryResults();
        io.execute(()->{try{SpotifyLibrary.Page result=spotify.fetch(cat,url);runOnUiThread(()->{if(ticket!=librarySeq||isFinishing())return;libraryBusy=false;libraryData=result;libraryUrl=url;libraryError="";if(page==3)paintLibraryResults();});}
        catch(Exception e){runOnUiThread(()->{if(ticket!=librarySeq||isFinishing())return;libraryBusy=false;libraryError=safeError(e);if(page==3){if(!spotify.connected())render();else paintLibraryResults();}});}});
    }
    private void paintLibraryResults(){
        if(page!=3||libraryResults==null||!spotify.connected())return;
        libraryResults.removeAllViews();
        LinearLayout panel=card();
        if(libraryBusy){LinearLayout loading=horizontal();ProgressBar p=new ProgressBar(this);p.setIndeterminateTintList(ColorStateList.valueOf(palette.accent));loading.addView(p,new LinearLayout.LayoutParams(dp(32),dp(32)));TextView t=label("  Cargando tu colección…",15,palette.text,false);loading.addView(t);add(panel,loading,-2);add(libraryResults,panel,-2);return;}
        if(!libraryError.isEmpty()){title(panel,"No se pudo cargar");desc(panel,libraryError);add(panel,button("Reintentar",true,()->loadLibrary(libraryUrl.isEmpty()?spotify.first(libraryCategory):libraryUrl,false)), -2);add(libraryResults,panel,-2);return;}
        if(libraryData==null)return;
        String q=libraryFilter.trim().toLowerCase(Locale.ROOT);List<SpotifyLibrary.Item> filtered=new ArrayList<>();
        for(SpotifyLibrary.Item i:libraryData.items)if(q.isEmpty()||(i.title+" "+i.detail).toLowerCase(Locale.ROOT).contains(q))filtered.add(i);
        title(panel,SpotifyLibrary.CATEGORIES[libraryCategory]);
        desc(panel,"Página "+(libraryHistory.size()+1)+" · "+filtered.size()+" elementos"+(libraryData.total>=0?" · "+libraryData.total+" guardados":""));
        if(filtered.isEmpty())desc(panel,q.isEmpty()?"No hay elementos guardados en esta sección.":"No hay coincidencias en esta página.");
        if(libraryGrid){for(int i=0;i<filtered.size();i+=2){LinearLayout r=horizontal();r.setGravity(Gravity.TOP);for(int n=i;n<Math.min(i+2,filtered.size());n++){LinearLayout item=libraryItem(filtered.get(n),true);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMargins(dp(3),dp(5),dp(3),dp(5));r.addView(item,p);}if(i+1==filtered.size())r.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));add(panel,r,-2);}}
        else for(SpotifyLibrary.Item i:filtered)add(panel,libraryItem(i,false),-2);
        add(libraryResults,panel,-2);
        LinearLayout navigation=horizontal();
        Button prev=button("‹  Anterior",false,()->{if(libraryHistory.isEmpty()||libraryBusy)return;String u=libraryHistory.remove(libraryHistory.size()-1);libraryFilter="";loadLibrary(u,false);render();});enabled(prev,!libraryHistory.isEmpty());weighted(navigation,prev);
        Button more=button("Siguiente  ›",true,()->{if(libraryData.next.isEmpty()||libraryBusy)return;libraryHistory.add(libraryUrl);libraryFilter="";loadLibrary(libraryData.next,false);render();});enabled(more,!libraryData.next.isEmpty());weighted(navigation,more);
        add(libraryResults,navigation,48);
        add(libraryResults,button("Abrir Spotify para explorar más",false,()->openSpotify("spotify:collection","https://open.spotify.com/collection")), -2);
        desc(libraryResults,"Los metadatos y las portadas provienen de Spotify; la música se reproduce en Spotify.");
    }
    private LinearLayout libraryItem(SpotifyLibrary.Item i,boolean grid){
        LinearLayout tile=grid?vertical():horizontal();tile.setPadding(dp(9),dp(9),dp(9),dp(9));tile.setBackground(shape(withAlpha(palette.background,170),Math.max(12,radius-6),withAlpha(palette.accent,75),1));
        ImageView img=new ImageView(this);img.setContentDescription("Portada de "+i.title);img.setImageResource(R.drawable.ic_aeroify);img.setScaleType(ImageView.ScaleType.FIT_CENTER);img.setBackground(shape(palette.surface,4,0,0));img.setClipToOutline(true);
        int size=grid?Math.min(145,Math.max(88,(int)(getResources().getDisplayMetrics().widthPixels/getResources().getDisplayMetrics().density/2)-74)):64;
        LinearLayout.LayoutParams pic=new LinearLayout.LayoutParams(dp(size),dp(size));if(grid){pic.gravity=Gravity.CENTER_HORIZONTAL;pic.bottomMargin=dp(8);}else pic.rightMargin=dp(12);tile.addView(img,pic);
        LinearLayout txt=vertical();TextView name=label(i.title,grid?14:16,palette.text,true);txt.addView(name);TextView by=label(i.detail,12,palette.subtext,false);txt.addView(by);txt.addView(label("Abrir en Spotify ↗",11,palette.accent,true));
        if(grid)tile.addView(txt,new LinearLayout.LayoutParams(-1,-2));else tile.addView(txt,new LinearLayout.LayoutParams(0,-2,1));
        tile.setOnClickListener(v->openSpotify("spotify:"+i.type+":"+i.id,i.link));tile.setContentDescription(i.title+", "+i.detail+", abrir en Spotify");
        if(!i.image.isEmpty()){Bitmap cached=imageCache.get(i.image);if(cached!=null)img.setImageBitmap(cached);
            else{final int ticket=librarySeq;artExecutor.execute(()->{try{Bitmap b=SpotifyLibrary.artwork(i.image);if(b!=null)runOnUiThread(()->{if(ticket==librarySeq&&!isFinishing()&&spotify.connected()){imageCache.put(i.image,b);if(img.isAttachedToWindow())img.setImageBitmap(b);}});}catch(Exception ignored){}});}}
        return tile;
    }
    private EditText styledField(String hint,String value,boolean single){
        EditText e=new EditText(this);e.setHint(hint);e.setText(value);e.setSingleLine(single);e.setTextSize(15);e.setTextColor(palette.text);e.setHintTextColor(palette.subtext);e.setPadding(dp(14),dp(10),dp(14),dp(10));e.setBackground(shape(withAlpha(palette.background,230),15,withAlpha(palette.accent,100),1));e.setBackgroundTintList(null);
        e.setOnFocusChangeListener((v,focused)->e.setBackground(shape(withAlpha(palette.background,240),15,focused?palette.accent:withAlpha(palette.accent,100),focused?2:1)));return e;
    }

    private void selectPalette(ThemeEngine.Palette p,boolean aero){palette=p;if(aero){wallpaper="aero";readWallpaper();}save();render();}
    private void studioPage(){
        LinearLayout panel=card();title(panel,"Tu estilo, tus reglas");desc(panel,"Configura la apariencia de Aeroify. Los cambios se guardan en este teléfono.");
        LinearLayout swatches=horizontal();for(int c:new int[]{palette.background,palette.surface,palette.accent}){View v=new View(this);v.setBackground(shape(c,14,withAlpha(palette.text,100),1));weighted(swatches,v);}add(panel,swatches,48);
        add(panel,button("Editar colores",false,this::editColors),-2);
        add(panel,button("Elegir fondo de mi galería",true,()->openDocument("image/*",OPEN_IMAGE)), -2);
        LinearLayout bg=horizontal();weighted(bg,button("Fondo Aero",false,()->{wallpaper="aero";readWallpaper();save();render();}));weighted(bg,button("Sin imagen",false,()->{wallpaper="none";readWallpaper();save();render();}));add(panel,bg,48);
        slider(panel,"Oscurecer imagen",dim,0,90,v->dim=v);
        slider(panel,"Opacidad de tarjetas",glass,71,100,v->glass=v);
        slider(panel,"Redondeado",radius,10,40,v->radius=v);
        slider(panel,"Intensidad neón",neon,0,100,v->neon=v);
        add(panel,button("Exportar paleta compatible",false,this::exportPalette),-2);
        add(panel,button("Restablecer Aero Lagoona",false,()->{dim=33;glass=87;radius=24;neon=65;selectPalette(ThemeEngine.AQUA,true);}),-2);
        add(body,panel,-2);
    }
    private interface Value{void set(int n);}
    private void slider(LinearLayout panel,String caption,int value,int min,int max,Value setter){TextView text=label(caption+" · "+value,14,palette.text,false);add(panel,text,-2);SeekBar s=new SeekBar(this);s.setMax(max-min);s.setProgress(value-min);s.setProgressTintList(ColorStateList.valueOf(palette.accent));s.setThumbTintList(ColorStateList.valueOf(palette.accent));s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int v,boolean user){text.setText(caption+" · "+(v+min));if(user)setter.set(v+min);}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){save();render();}});add(panel,s,42);}
    private void editColors(){
        ScrollView sc=new ScrollView(this);LinearLayout l=vertical();l.setPadding(dp(20),dp(10),dp(20),dp(5));sc.addView(l);
        String[] names={"Fondo","Tarjetas","Acento","Texto","Texto secundario"};int[] current={palette.background,palette.surface,palette.accent,palette.text,palette.subtext};EditText[] inputs=new EditText[5];
        for(int i=0;i<5;i++){
            LinearLayout group=card();group.addView(label(names[i],14,palette.text,true));
            LinearLayout row=horizontal();final EditText entry=styledField("#RRGGBB",ThemeEngine.hex(current[i]),true);inputs[i]=entry;
            final View sample=new View(this);sample.setBackground(shape(current[i],14,withAlpha(palette.text,150),1));sample.setContentDescription("Elegir color "+names[i]);
            LinearLayout.LayoutParams sw=new LinearLayout.LayoutParams(dp(48),dp(48));sw.rightMargin=dp(10);row.addView(sample,sw);row.addView(entry,new LinearLayout.LayoutParams(0,dp(48),1));
            sample.setOnClickListener(v->{Integer color=ThemeEngine.parseColor(entry.getText().toString());pickColor(namesForInput(entry,inputs,names),color==null?palette.accent:color,c->entry.setText(ThemeEngine.hex(c)));});
            entry.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int b,int c){Integer color=ThemeEngine.parseColor(s.toString());if(color!=null)sample.setBackground(shape(color,14,withAlpha(palette.text,150),1));}public void afterTextChanged(android.text.Editable e){}});
            add(group,row,48);add(l,group,-2);
        }
        AlertDialog d=new AlertDialog.Builder(this).setTitle("Colores personalizados").setView(sc).setNegativeButton("Cancelar",null).setPositiveButton("Aplicar",null).create();d.setOnShowListener(v->d.getButton(-1).setOnClickListener(b->{int[] c=new int[5];for(int i=0;i<5;i++){Integer value=ThemeEngine.parseColor(inputs[i].getText().toString());if(value==null){inputs[i].setError("Usa #RRGGBB");return;}c[i]=value;}d.dismiss();selectPalette(new ThemeEngine.Palette("Personalizado",c[0],c[1],c[2],c[3],c[4]),false);}));d.show();
    }
    private String namesForInput(EditText e,EditText[] all,String[] names){for(int i=0;i<all.length;i++)if(all[i]==e)return names[i];return "Color";}
    private void pickColor(String name,int initial,Value selected){
        LinearLayout content=vertical();content.setPadding(dp(18),dp(10),dp(18),dp(8));final int[] rgb={Color.red(initial),Color.green(initial),Color.blue(initial)};
        TextView preview=label(ThemeEngine.hex(initial),21,ThemeEngine.foreground(initial),true);preview.setGravity(Gravity.CENTER);preview.setBackground(shape(initial,18,withAlpha(palette.text,80),1));add(content,preview,64);
        String[] labels={"Rojo","Verde","Azul"};
        for(int i=0;i<3;i++){final int k=i;TextView title=label(labels[i]+" · "+rgb[i],14,palette.text,true);add(content,title,-2);SeekBar slider=new SeekBar(this);slider.setMax(255);slider.setProgress(rgb[i]);int hue=i==0?0xffff5e73:i==1?0xff8fda50:0xff5ba9ff;slider.setProgressTintList(ColorStateList.valueOf(hue));slider.setThumbTintList(ColorStateList.valueOf(hue));slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}public void onProgressChanged(SeekBar b,int n,boolean user){rgb[k]=n;title.setText(labels[k]+" · "+n);int c=Color.rgb(rgb[0],rgb[1],rgb[2]);preview.setText(ThemeEngine.hex(c));preview.setTextColor(ThemeEngine.foreground(c));preview.setBackground(shape(c,18,withAlpha(palette.text,80),1));}});add(content,slider,42);}
        new AlertDialog.Builder(this).setTitle(name).setView(content).setNegativeButton("Cancelar",null).setPositiveButton("Usar color",(d,w)->selected.set(Color.rgb(rgb[0],rgb[1],rgb[2]))).show();
    }
    private void themesPage(){
        LinearLayout panel=card();title(panel,"Temas incluidos");desc(panel,"Aero Lagoona es solo el comienzo.");for(ThemeEngine.Palette p:new ThemeEngine.Palette[]{ThemeEngine.AQUA,ThemeEngine.LIMA,ThemeEngine.MIDNIGHT,ThemeEngine.SUNSET}){add(panel,button(p.name,palette.name.equals(p.name),()->{if(p!=ThemeEngine.AQUA&&p!=ThemeEngine.LIMA){wallpaper="none";readWallpaper();}selectPalette(p,p==ThemeEngine.AQUA||p==ThemeEngine.LIMA);}),-2);}add(body,panel,-2);
        LinearLayout market=card();title(market,"Temas de la comunidad");desc(market,"Explora el catálogo público de temas de Spicetify y adapta sus paletas al diseño original de Aeroify. No se ejecuta CSS ni JavaScript de terceros.");
        add(market,button("Explorar catálogo Spicetify",true,this::catalog),-2);
        add(market,button("Importar color.ini / CSS",false,()->openDocument("*/*",OPEN_PALETTE)),-2);
        add(market,button("Pegar paleta",false,this::pastePalette),-2);
        add(market,button("Importar URL de GitHub Raw",false,this::urlImport),-2);
        desc(market,"Solo importamos valores de colores. Los fondos se eligen en Studio; las extensiones de escritorio no son compatibles.");
        add(body,market,-2);
    }
    private void openDocument(String mime,int request){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType(mime);i.addCategory(Intent.CATEGORY_OPENABLE);try{startActivityForResult(i,request);}catch(Exception e){toast("No hay selector de archivos disponible");}}
    private void exportPalette(){Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.setType("text/plain");i.addCategory(Intent.CATEGORY_OPENABLE);i.putExtra(Intent.EXTRA_TITLE,"aeroify-color.ini");startActivityForResult(i,EXPORT_PALETTE);}
    private static byte[] readBounded(InputStream in,int limit)throws IOException{if(in==null)throw new IOException("Archivo no disponible");ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){if(out.size()+n>limit)throw new IOException("Archivo demasiado grande");out.write(b,0,n);}return out.toByteArray();}
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(result!=RESULT_OK||data==null||data.getData()==null)return;Uri u=data.getData();
        if(request==EXPORT_PALETTE){try(OutputStream out=getContentResolver().openOutputStream(u)){if(out==null)throw new IOException();out.write(ThemeEngine.export(palette).getBytes(StandardCharsets.UTF_8));toast("Paleta exportada");}catch(Exception e){toast("No se pudo exportar");}return;}
        if(request==OPEN_PALETTE){try(InputStream in=getContentResolver().openInputStream(u)){chooseScheme("Paleta importada",new String(readBounded(in,262144),StandardCharsets.UTF_8));}catch(Exception e){toast("No se pudo leer la paleta: "+e.getMessage());}return;}
        if(request==OPEN_IMAGE){
            try{
                BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;try(InputStream in=getContentResolver().openInputStream(u)){BitmapFactory.decodeStream(in,null,o);}
                if(o.outWidth<=0||o.outHeight<=0)throw new IOException("Imagen inválida");o.inJustDecodeBounds=false;o.inSampleSize=1;while(Math.max(o.outWidth,o.outHeight)/o.inSampleSize>2000)o.inSampleSize*=2;
                Bitmap b;try(InputStream in=getContentResolver().openInputStream(u)){b=BitmapFactory.decodeStream(in,null,o);}if(b==null)throw new IOException("Imagen inválida");
                File f=new File(getFilesDir(),"wallpaper.new");try(OutputStream out=new FileOutputStream(f)){if(!b.compress(Bitmap.CompressFormat.JPEG,88,out))throw new IOException("No se pudo guardar");}
                java.nio.file.Files.move(f.toPath(),new File(getFilesDir(),"wallpaper.jpg").toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                wallpaper="custom";wallpaperBitmap=b;save();render();
            }catch(Exception e){toast("No se pudo importar el fondo");}
        }
    }
    private void pastePalette(){EditText e=styledField("[Base]\nmain = 082A45\nbutton = 54DCEB","",false);e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);e.setMinLines(5);new AlertDialog.Builder(this).setTitle("Pegar color.ini o variables CSS").setView(e).setNegativeButton("Cancelar",null).setPositiveButton("Leer",(d,w)->chooseScheme("Personalizado",e.getText().toString())).show();}
    private void chooseScheme(String name,String input){try{Map<String,ThemeEngine.Palette> m=ThemeEngine.parse(input);String[] keys=m.keySet().toArray(new String[0]);new AlertDialog.Builder(this).setTitle(name+" · elegir variante").setItems(keys,(d,i)->{ThemeEngine.Palette p=m.get(keys[i]);selectPalette(new ThemeEngine.Palette(name+" · "+p.name,p.background,p.surface,p.accent,p.text,p.subtext),false);}).setNegativeButton("Cancelar",null).show();}catch(Exception err){toast(err.getMessage());}}
    private String safeFetch(String raw,int limit)throws Exception{
        URI uri=new URI(raw.trim());if(!"https".equals(uri.getScheme())||!"raw.githubusercontent.com".equalsIgnoreCase(uri.getHost())||uri.getUserInfo()!=null||uri.getPort()!=-1||uri.getRawFragment()!=null)throw new IOException("Solo URLs HTTPS de raw.githubusercontent.com");
        HttpsURLConnection c=(HttpsURLConnection)uri.toURL().openConnection();c.setConnectTimeout(8000);c.setReadTimeout(10000);c.setInstanceFollowRedirects(false);c.setRequestProperty("Accept","text/plain, application/json");try{if(c.getResponseCode()!=200)throw new IOException("GitHub respondió "+c.getResponseCode());try(InputStream in=c.getInputStream()){return new String(readBounded(in,limit),StandardCharsets.UTF_8);}}finally{c.disconnect();}
    }
    private void loadRemote(String name,String url){toast("Leyendo paleta…");io.execute(()->{try{String data=safeFetch(url,262144);runOnUiThread(()->{if(active&&!isFinishing())chooseScheme(name,data);});}catch(Exception err){runOnUiThread(()->toast("No se pudo cargar: "+err.getMessage()));}});}
    private void urlImport(){EditText e=styledField("https://raw.githubusercontent.com/…/color.ini","",true);e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);new AlertDialog.Builder(this).setTitle("Importar desde GitHub Raw").setMessage("Solo se descargan archivos de texto, sin ejecutar código.").setView(e).setNegativeButton("Cancelar",null).setPositiveButton("Importar",(d,w)->loadRemote("GitHub",e.getText().toString())).show();}
    private void catalog(){toast("Consultando temas…");io.execute(()->{try{JSONArray arr=new JSONArray(safeFetch(MANIFEST,524288));ArrayList<String> names=new ArrayList<>();ArrayList<String> urls=new ArrayList<>();for(int i=0;i<arr.length()&&i<150;i++){JSONObject item=arr.optJSONObject(i);if(item==null)continue;String s=item.optString("schemes"),n=item.optString("name");if(s.isEmpty()||n.isEmpty())continue;URI u=new URI(MANIFEST).resolve(s);if(!"raw.githubusercontent.com".equalsIgnoreCase(u.getHost())||!"https".equals(u.getScheme()))continue;names.add(n);urls.add(u.toString());}runOnUiThread(()->{if(active&&!isFinishing())new AlertDialog.Builder(this).setTitle("Paletas de Spicetify").setItems(names.toArray(new String[0]),(d,i)->loadRemote(names.get(i),urls.get(i))).setNegativeButton("Cerrar",null).show();});}catch(Exception err){runOnUiThread(()->toast("No se pudo cargar el catálogo. Importa un color.ini manualmente."));}});}
    private void toast(String message){if(!isFinishing())Toast.makeText(this,message==null?"No se pudo completar":message,Toast.LENGTH_SHORT).show();}
}
