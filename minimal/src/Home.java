package tv.orca.minimal;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.media.tv.*;
import android.os.*;
import android.net.Uri;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

public final class Home extends Activity {
    private static final String XBOX="@xbox";
    private static final String[] NAMES={"Plex","YouTube","Kodi","Xbox"};
    private static final String[] PACKAGES={"com.plexapp.android","com.google.android.youtube.tv","org.xbmc.kodi",XBOX};
    private static final int[] COLORS={0xff23242b,0xfffafafa,0xff098ad7,0xff229434,0xff343d50};
    private final List<String> pins=new ArrayList<>();
    private final View[] tools=new View[3];
    private int first,moveFrom=-1;
    private boolean refreshIcons;
    private View glass;
    private TextView counter;
    private Album album;
    private Hub hub;
    private View fin;
    private TextView logo;
    private TextClock clock;
    private TextView battery;
    private final Aerial aerial=new Aerial();
    private final SharedPreferences.OnSharedPreferenceChangeListener changes=(settings,key)->{
        if("batteryAt".equals(key)||"keepRemote".equals(key))showBattery();
        if("aerialHash".equals(key))resetIdle();
        if("layoutChange".equals(key)&&this.root!=null)this.root.post(()->{
            if(isDestroyed())return;
            if(hasWindowFocus()&&!this.galleryMode&&this.moveFrom<0)recreate();
            else layoutPending=true;
        });
    };
    private boolean galleryMode,layoutPending;
    private ProgressBar watchBar;
    private Shelves shelves;
    private final Runnable checkNight=new Runnable(){
        public void run(){
            if(album!=null)updateDim();
            showBattery();
            root.postDelayed(this,60000);
        }
    };
    private final Runnable peek=()->{
        if(!watchingPlex())return;
        if(shelves.active())return;
        if(shelves.cached())showShelves();
        else hub.peek(rows->{
            if(!watchingPlex()||rows.isEmpty())return;
            shelves.accept(rows);
            showShelves();
        });
    };
    private void showShelves(){
        title.setTranslationY(px(45));
        title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,px(44));
        subtitle.setTranslationY(px(12));
        shelves.showRows(prefs.getBoolean("motion",true));
        if(!shelves.active())subtitle.setText("↑  Выбрать фильм     ОК  Открыть Plex     Удерживайте ОК  Библиотека");
    }
    private void shelfLabel(){
        Shelves.Card card=shelves.current();
        title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,px(44));
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        title.setText(card.title);
        subtitle.setText(card.cmd.startsWith("resume:")?"ОК  Продолжить просмотр     Назад  К приложениям":"ОК  Открыть в Plex     Назад  К приложениям");
        watchBar.setProgress(card.progress);
        watchBar.setVisibility(card.progress>0?View.VISIBLE:View.GONE);
    }
    private void returnToDock(){
        shelves.leave();
        title.setText(tiles[selected-first].name);
        watchBar.setVisibility(View.GONE);
        showShelves();
    }
    private boolean watchingPlex(){
        return hasWindowFocus()&&!galleryMode&&moveFrom<0&&selected<pins.size()
                &&PACKAGES[0].equals(pins.get(selected))&&getCurrentFocus() instanceof Tile
                &&prefs.getBoolean("history",true);
    }
    private static final String[] FEATURES={"plex","home","downloads","monet","diag","album","find","quick"};
    private static final String[] LABELS={"Моя библиотека Plex","Дом","Загрузки","Monet","Диагностика","Фото","Найти фильм или сериал","Быстрый доступ"};
    private final Runnable idle=()->{if(hasWindowFocus()&&!galleryMode&&moveFrom<0)gallery();};
    private String feature(String key){
        return key!=null&&key.startsWith("@")&&!key.equals(XBOX)?key.substring(1):null;
    }
    static String pinTitle(String pin){
        if(pin.equals(XBOX))return "Xbox";
        if(pin.startsWith("@hdmi:"))return "HDMI";
        for(int i=0;i<FEATURES.length;i++)if(pin.equals("@"+FEATURES[i]))return LABELS[i];
        return "";
    }
    private void runFeature(String cmd){
        if(cmd.equals("album"))album.menu();else if(cmd.equals("quick"))quick();else hub.open(cmd);
    }
    private int selected;
    private float scale;
    private FrameLayout root;
    private TextView title,subtitle;
    private final Tile[] tiles=new Tile[7];
    private SharedPreferences prefs;
    int px(float n){return Math.round(n*scale);}
    private void place(View v,int x,int y,int w,int h){
        FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(px(w),px(h));
        p.leftMargin=px(x); p.topMargin=px(y); root.addView(v,p);
    }
    private void text(TextView t,float size,boolean bold){
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,px(size));
        t.setTypeface(Typeface.create("sans-serif",bold?Typeface.BOLD:Typeface.NORMAL));
        t.setTextColor(Color.WHITE); t.setSingleLine(true); t.setGravity(Gravity.CENTER_VERTICAL);
        t.setShadowLayer(px(6),0,px(1),0x80000000);
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        prefs=getSharedPreferences("dock",MODE_PRIVATE);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        root=new FrameLayout(this);
        root.setBackgroundColor(0xff101521);
        setContentView(root);
        root.post(()->{
            scale=Math.min(root.getWidth()/1600f,root.getHeight()/900f);
            if(!isDestroyed()) layout(state==null?0:state.getInt("slot",0));
        });
    }
    private void layout(int initial){
        ImageView image=new ImageView(this);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        root.addView(image,-1,-1);
        album=new Album(this,image,prefs);
        hub=new Hub(this);
        shelves=new Shelves(this);place(shelves,96,112,688,428);
        logo=new TextView(this);
        text(logo,22,true); logo.setLetterSpacing(.24f); logo.setText("ORCA");
        place(logo,152,46,200,50);
        fin=new View(this){
            @Override protected void onDraw(Canvas c){
                Path p=new Path(); p.moveTo(1,31); p.quadTo(14,29,24,11); p.quadTo(29,2,45,2);
                p.quadTo(35,10,39,22); p.quadTo(45,32,59,32); p.quadTo(39,38,25,29);
                p.quadTo(15,35,1,31); Paint a=new Paint(1); a.setColor(Color.WHITE);
                c.scale(getWidth()/60f,getHeight()/40f); c.drawPath(p,a);
            }
        };
        place(fin,100,55,47,31);
        clock=new TextClock(this);
        text(clock,27,false); clock.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        clock.setFormat12Hour("HH:mm"); clock.setFormat24Hour("HH:mm");
        place(clock,1375,46,119,50);
        battery=new TextView(this);
        text(battery,21,false);battery.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        battery.setTextColor(0xffffcc83);place(battery,872,46,251,50);
        prefs.registerOnSharedPreferenceChangeListener(changes);
        showBattery();
        for(int i=0;i<tools.length;i++){
            final int index=i;
            Shortcut tool=new Shortcut(this,i);
            tools[i]=tool;
            tool.setOnLongClickListener(v->{
                if(index==2)hub.open("diag");
                else if(index==1)pinInput();
                else features();
                return true;
            });
            tool.setOnClickListener(v->{
                if(index==0)library();
                else if(index==1)inputs(false);
                else options();
            });
            tool.setOnFocusChangeListener((v,focus)->{
                v.invalidate();
                if(focus){
                    hideShelves();
                    watchBar.setVisibility(View.GONE);
                    title.setText(v.getContentDescription());
                    subtitle.setText(index==0?"Открыть или закрепить приложение":
                            index==1?"Выбрать источник сигнала":"ОК · Настройки    Меню · Быстрый доступ    Удерживайте ОК · Диагностика");
                }
            });
            place(tool,1148+i*78,40,62,62);
        }
        title=new TextView(this); subtitle=new TextView(this);
        text(title,68,true); title.setLetterSpacing(-.04f); text(subtitle,24,false);
        subtitle.setTextColor(0xffe6e8ed);
        place(title,106,492,1370,92); place(subtitle,109,586,1370,46);
        watchBar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        watchBar.setProgressTintList(android.content.res.ColorStateList.valueOf(Color.WHITE));
        place(watchBar,110,640,390,12);
        watchBar.setVisibility(View.GONE);
        glass=new View(this); GradientDrawable band=new GradientDrawable();
        band.setCornerRadius(px(36)); band.setColor(0x33b5bdd4); band.setStroke(px(1.5f),0x44ffffff);
        glass.setBackground(band); place(glass,96,684,1408,151);
        counter=new TextView(this);text(counter,22,false);
        counter.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);place(counter,1240,587,244,42);
        for(int i=0;i<tiles.length;i++){
            final int slot=i;
            Tile tile=tiles[i]=new Tile();
            tile.setOnClickListener(v->activate(first+slot));
            tile.setOnLongClickListener(v->{edit(first+slot);return true;});
            tile.setOnFocusChangeListener((v,focus)->{
                float z=focus?1.12f:1f;
                v.animate().scaleX(z).scaleY(z).setDuration(prefs.getBoolean("motion",true)?100:0).start();
                if(focus) preview(first+slot);
                v.invalidate();
            });
            place(tile,120+i*197,702,178,115);
        }
        String saved=prefs.getString("pins",null);
        if(saved==null){
            for(int i=0;i<7;i++){
                String key=i==3?XBOX:prefs.getString("slot"+i,i<3?PACKAGES[i]:null);
                if(key!=null&&!pins.contains(key)&&(i==3||prefs.contains("slot"+i)||launch(key)!=null))
                    pins.add(key);
            }
            save();
        }else if(!saved.isEmpty())Collections.addAll(pins,saved.split(","));
        showSlot(initial);
        appearance();
        resetIdle();
        notification(getIntent());
    }
    private Intent launch(String pkg){
        PackageManager pm=getPackageManager();
        Intent intent=pm.getLeanbackLaunchIntentForPackage(pkg);
        return intent!=null?intent:pm.getLaunchIntentForPackage(pkg);
    }
    private void save(){prefs.edit().putString("pins",android.text.TextUtils.join(",",pins)).apply();}
    private void showSlot(int index){
        int count=Math.min(tiles.length,pins.size()+1);
        selected=Math.max(0,Math.min(index,pins.size()));
        first=Math.max(0,Math.min(first,pins.size()+1-count));
        if(selected<first)first=selected;
        if(selected>=first+count)first=selected-count+1;
        int left=(1600-(count*197-19))/2;
        position(glass,left-24,count*197+29);
        for(int i=0;i<tiles.length;i++){
            Tile t=tiles[i];
            t.setVisibility(i<count?View.VISIBLE:View.GONE);
            if(i<count){
                position(t,left+i*197,178);
                t.update(first+i);
            }
        }
        Tile target=tiles[selected-first];
        // New focus triggers preview in the listener. Scrolling can reuse the focused view.
        if(target.isFocused()||!target.requestFocus())preview(selected);
    }
    private void position(View v,int x,int width){
        FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)v.getLayoutParams();
        if(lp.leftMargin==px(x)&&lp.width==px(width))return;
        lp.leftMargin=px(x);lp.width=px(width);v.setLayoutParams(lp);
    }
    private void hideShelves(){
        if(shelves.getVisibility()!=View.VISIBLE)return;
        shelves.hideRows();
        title.setTranslationY(0);subtitle.setTranslationY(0);
        title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,px(68));
    }
    private void preview(int index){
        hideShelves();
        selected=index;
        Tile tile=tiles[index-first];
        title.setText(tile.name);
        String hint;
        if(moveFrom>=0)hint="← →   Переместить     ОК   Сохранить     Назад   Отмена";
        else if(index==pins.size())hint="Выбрать из всех приложений";
        else if(XBOX.equals(pins.get(index)))hint=inputHint()+"   ·   Удерживайте ОК для меню";
        else if(pins.get(index).startsWith("@hdmi:")||pins.get(index).startsWith("@game:"))hint="Переключить вход · Удерживайте ОК для меню";
        else if(feature(pins.get(index))!=null)hint="Открыть раздел · Удерживайте ОК для меню";
        else if(PACKAGES[0].equals(pins.get(index)))hint="ОК · Plex     Удерживайте ОК · Библиотека";
        else hint=(tile.intent==null?"Недоступно":"Открыть")+"   ·   Удерживайте ОК для меню";
        subtitle.setText(hint);
        watchBar.setVisibility(View.GONE);
        root.removeCallbacks(peek);
        if(PACKAGES[0].equals(tile.getTag()))root.postDelayed(peek,350);
        counter.setText(pins.size()>=7?(index+1)+" / "+(pins.size()+1):"");
    }
    private void notification(Intent intent){
        String cmd=intent.getStringExtra("screen");
        intent.removeExtra("screen");
        if("home".equals(cmd)||"downloads".equals(cmd))hub.open(cmd);
    }
    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);
        if(hub!=null)notification(intent);else setIntent(intent);
    }
    private void appearance(){
        boolean show=prefs.getBoolean("logo",true)&&!galleryMode;
        logo.setVisibility(show?View.VISIBLE:View.INVISIBLE);
        fin.setVisibility(logo.getVisibility());
        subtitle.setVisibility(prefs.getBoolean("hints",true)||moveFrom>=0?View.VISIBLE:View.INVISIBLE);
        updateDim();
        glass.setAlpha(prefs.getBoolean("contrast",false)?1:.88f);
        ((GradientDrawable)glass.getBackground()).setColor(prefs.getBoolean("contrast",false)?0xc0161d29:0x39b5bdd4);
    }
    private void updateDim(){
        int hour=Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        boolean night=prefs.getBoolean("night",true)&&(hour>=22||hour<7);
        album.setDim(Math.min(190,prefs.getInt("dim",0)+(night?65:0)));
    }
    private int batteryLevel(){
        long age=System.currentTimeMillis()-prefs.getLong("batteryAt",0);
        return prefs.getBoolean(RemoteService.KEY,false)&&age>=0&&age<900000?prefs.getInt("battery",-1):-1;
    }
    private void showBattery(){
        if(battery==null)return;
        int n=batteryLevel();
        battery.setText("Пульт  "+n+"%");
        battery.setVisibility(!galleryMode&&n>=0&&n<=20?View.VISIBLE:View.GONE);
    }
    private void quick(){
        int n=batteryLevel();
        menu("Быстрый доступ"+(n<0?"":"    ·    Пульт "+n+"%"),new String[]{
            "Таймер сна","Найти фильм или сериал","Источники HDMI","Панель поверх видео","Звук","Изображение","Заставка","Настройки телевизора"},i->{
            switch(i){
                case 0:hub.open("timer");break;
                case 1:hub.open("find");break;
                case 2:inputs(false);break;
                case 3:overlay();break;
                case 4:systemPanel(Settings.ACTION_SOUND_SETTINGS);break;
                case 5:systemPanel(Settings.ACTION_DISPLAY_SETTINGS);break;
                case 6:saver();break;
                default:open(new Intent(Settings.ACTION_SETTINGS));
            }
        });
    }
    private void overlay(){
        if(Settings.canDrawOverlays(this)){Panel.show(getApplicationContext());return;}
        new Prompt(this).setTitle("Панель поверх видео")
            .setMessage("Разрешите Orca TV показ поверх приложений. Затем открывайте панель с iPhone в разделе «Телевизор». Кнопки пульта не переназначаются.")
            .setPositiveButton("Открыть настройки",(d,i)->open(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName()))))
            .setNegativeButton("Позже",null).show();
    }
    private void systemPanel(String action){
        try{startActivity(new Intent(action));}
        catch(ActivityNotFoundException|SecurityException ex){open(new Intent(Settings.ACTION_SETTINGS));}
    }
    private int idleMinutes(){return prefs.getInt("idle",getFileStreamPath(Aerial.FILE).isFile()?3:0);}
    private void saver(){
        int m=idleMinutes();
        boolean available=getFileStreamPath(Aerial.FILE).isFile();
        menu("Заставка",new String[]{
                "Начать через   ·   "+(m==0?"выкл":m+" мин"),
                "Фон   ·   "+(available&&prefs.getBoolean("video",true)?"Видео":"Фото"),
                "Посмотреть сейчас","Об источнике видео"},i->{
            if(i==0)menu("При простое на главном экране",new String[]{"Выкл","1 мин","3 мин","5 мин","10 мин"},v->{
                prefs.edit().putInt("idle",new int[]{0,1,3,5,10}[v]).apply();resetIdle();saver();
            });
            if(i==1){
                if(!available){notice("Видео ещё не загружено. Пока доступны фото.");return;}
                flip("video",true);saver();
            }
            if(i==2)gallery();
            if(i==3)notice("Гора Хиэй, Япония · Benlisquare\nDrone flyover video of Mount Hiei · Wikimedia Commons\nФрагмент замедлен и перекодирован. CC BY-SA 4.0\ncreativecommons.org/licenses/by-sa/4.0/");
        });
    }
    void gallery(){
        if(!galleryMode)hideShelves();else aerial.stop();
        galleryMode=!galleryMode;
        for(int i=1;i<root.getChildCount();i++){
            View child=root.getChildAt(i);
            if(child==clock||child.getVisibility()==View.GONE)continue;
            child.setVisibility(galleryMode?View.INVISIBLE:View.VISIBLE);
        }
        text(clock,galleryMode?74:27,false);
        FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)clock.getLayoutParams();
        lp.leftMargin=px(galleryMode?1070:1375);
        lp.width=px(galleryMode?420:119);
        lp.height=px(galleryMode?130:50);
        clock.setLayoutParams(lp);
        showBattery();
        if(galleryMode&&prefs.getBoolean("video",true))aerial.start(root);
        if(!galleryMode){showSlot(selected);appearance();resetIdle();}
    }
    private void resetIdle(){
        if(root==null)return;
        root.removeCallbacks(idle);
        int minutes=idleMinutes();
        if(minutes>0&&!galleryMode)root.postDelayed(idle,minutes*60000L);
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e){
        if(galleryMode){
            if(e.getAction()==KeyEvent.ACTION_UP)gallery();
            return true;
        }
        if(e.getKeyCode()==KeyEvent.KEYCODE_MENU&&hub!=null){
            if(e.getAction()==KeyEvent.ACTION_UP&&!e.isCanceled())quick();
            return true;
        }
        if(e.getAction()==KeyEvent.ACTION_DOWN)resetIdle();
        if(shelves!=null&&shelves.active()){
            int k=e.getKeyCode();
            if(k==KeyEvent.KEYCODE_DPAD_CENTER||k==KeyEvent.KEYCODE_ENTER){
                if(e.getAction()==KeyEvent.ACTION_UP&&!e.isCanceled()){
                    String cmd=shelves.current().cmd;returnToDock();hub.open(cmd);
                }
                return true;
            }
            if(k==KeyEvent.KEYCODE_BACK){
                if(e.getAction()==KeyEvent.ACTION_UP)returnToDock();
                return true;
            }
            if(k>=KeyEvent.KEYCODE_DPAD_UP&&k<=KeyEvent.KEYCODE_DPAD_RIGHT){
                if(e.getAction()==KeyEvent.ACTION_DOWN){
                    boolean up=k==KeyEvent.KEYCODE_DPAD_UP;
                    shelves.move(k==KeyEvent.KEYCODE_DPAD_LEFT?-1:k==KeyEvent.KEYCODE_DPAD_RIGHT?1:0,
                            up?-1:k==KeyEvent.KEYCODE_DPAD_DOWN?1:0);
                    if(shelves.active())shelfLabel();
                    else if(up)tools[0].requestFocus();
                    else returnToDock();
                }
                return true;
            }
        }
        return super.dispatchKeyEvent(e);
    }
    @Override public void onWindowFocusChanged(boolean focus){
        super.onWindowFocusChanged(focus);
        if(root!=null&&focus){
            if(layoutPending&&!galleryMode&&moveFrom<0){layoutPending=false;recreate();return;}
            resetIdle();
            if(watchingPlex()){root.removeCallbacks(peek);root.postDelayed(peek,350);}
        }
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(result!=RESULT_OK||data==null||hub==null)return;
        if(request==Album.PICK)album.imported(data);
        if(request==Hub.SPEECH){
            ArrayList<String> words=data.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS);
            if(words!=null&&!words.isEmpty())hub.speech(words.get(0));
        }
    }
    private void features(){
        menu("Разделы Orca TV",LABELS,i->runFeature(FEATURES[i]));
    }
    private void options(){
        menu("Orca TV  ·  0.7",new String[]{"Быстрый доступ","Пульт iPhone",toggleLabel(RemoteService.KEY,"Не усыплять пульт",false),"Разделы Orca TV","Настройки телевизора","Обои и альбом",
                "Внешний вид","Закрепить HDMI","Уведомления","Диагностика","Памятка"},i->{
            switch(i-3){
                case -2:hub.open("remote");break;
                case -1:remotePower();break;
                case 0:features();break;
                case 1:open(new Intent(Settings.ACTION_SETTINGS));break;
                case 2:album.menu();break;
                case 3:style();break;
                case 4:pinInput();break;
                case 5:alerts();break;
                case 6:hub.open("diag");break;
                case -3:quick();break;
                case 7:notice("Вниз — все приложения. Вверх — быстрые кнопки. Удерживайте ОК на плитке для меню, на решётке для разделов и на шестерёнке для диагностики. Домой — текущий системный лаунчер.");break;
            }
        });
    }
    private void remotePower(){
        if(prefs.getBoolean(RemoteService.KEY,false)){
            prefs.edit().putBoolean(RemoteService.KEY,false).apply();
            stopService(new Intent(this,RemoteService.class));
            options();
        }else if(!RemoteService.allowed(this)){
            requestPermissions(new String[]{android.Manifest.permission.BLUETOOTH_CONNECT},73);
        }else enableRemote();
    }
    private void enableRemote(){
        prefs.edit().putBoolean(RemoteService.KEY,true).apply();
        if(RemoteService.restore(this))options();
        else{
            prefs.edit().putBoolean(RemoteService.KEY,false).apply();
            notice("Не удалось запустить службу пульта. Проверьте разрешение на доступ к устройствам поблизости.");
        }
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){
        super.onRequestPermissionsResult(code,permissions,results);
        if(code==73){
            if(RemoteService.allowed(this))enableRemote();
            else notice("Для опроса пульта разрешите доступ к устройствам поблизости.");
        }
    }
    private String toggleLabel(String key,String text,boolean def){
        return text+"   ·   "+(prefs.getBoolean(key,def)?"вкл":"выкл");
    }
    private void flip(String key,boolean def){
        prefs.edit().putBoolean(key,!prefs.getBoolean(key,def)).apply();
    }
    private void alerts(){
        menu("Уведомления",new String[]{toggleLabel("alerts","Загрузки и звонок",false),
                toggleLabel("quiet","Тихо с 23 до 8",true),"Системные настройки"},i->{
            if(i==2){open(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));return;}
            if(i==1)flip("quiet",true);
            if(i==0){
                flip("alerts",false);
                if(prefs.getBoolean("alerts",false)&&Build.VERSION.SDK_INT>=33)
                    requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},72);
            }
        });
    }
    private void style(){
        String[] keys={"hints","logo","motion","contrast","night","history"};
        String[] labels={"Подсказки","Логотип","Анимации","Контрастная панель","Ночной режим","Постеры и история Plex"};
        String[] choices=new String[8];
        for(int i=0;i<6;i++)choices[i]=toggleLabel(keys[i],labels[i],i<3||i>=4);
        choices[6]="Затемнение";
        choices[7]="Заставка при простое";
        menu("Оформление",choices,i->{
            if(i<6){flip(keys[i],i<3||i>=4);appearance();style();}
            else if(i==6)menu("Затемнение",new String[]{"Нет","10%","20%","30%","40%"},v->{
                prefs.edit().putInt("dim",v*25).apply();appearance();
            });
            else saver();
        });
    }
    private void pinGame(){
        TvInputInfo port=boundInput();
        if(port==null){inputs(true);return;}
        EditText text=new EditText(this);
        text.setSingleLine();text.setHint("Название игры");
        text.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(32)});
        new Prompt(this).setTitle("Избранное Xbox").setMessage("Ярлык откроет вход Xbox. Игру выберите на консоли.")
            .setView(text).setPositiveButton("Закрепить",(d,i)->{
                String label=text.getText().toString().trim();
                if(label.isEmpty())return;
                String key="@game:"+UUID.randomUUID();
                prefs.edit().putString("name:"+key,label).apply();
                pins.add(key);save();showSlot(pins.size()-1);
            }).setNegativeButton("Отмена",null).show();
    }
    private void pinInput(){
        List<TvInputInfo> ports=hdmi();
        if(ports.isEmpty()){notice("Нет доступных HDMI");return;}
        String[] names=new String[ports.size()];
        for(int i=0;i<names.length;i++)names[i]=inputName(ports.get(i));
        menu("Закрепить вход",names,i->{
            String key="@hdmi:"+Uri.encode(ports.get(i).getId());
            if(!pins.contains(key)){pins.add(key);save();}
            showSlot(pins.indexOf(key));
        });
    }
    private TvInputInfo pinned(String key){
        String id=Uri.decode(key.substring(6));
        for(TvInputInfo input:hdmi())if(id.equals(input.getId()))return input;
        return null;
    }
    private void rename(String key){
        EditText field=new EditText(this);
        field.setSingleLine();
        field.setText(prefs.getString("name:"+key,""));
        field.setHint("Пустое поле вернёт исходное имя");
        field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(32)});
        new Prompt(this).setTitle("Название плитки").setView(field)
            .setPositiveButton("Сохранить",(d,i)->{
                prefs.edit().putString("name:"+key,field.getText().toString().trim()).apply();
                refreshIcons=true;showSlot(selected);refreshIcons=false;
            }).setNegativeButton("Отмена",null).show();
    }
    @Override protected void onStop(){
        aerial.stop();
        if(album!=null)album.pause();
        if(hub!=null)hub.stop();
        root.removeCallbacks(idle);root.removeCallbacks(peek);root.removeCallbacks(checkNight);
        if(shelves!=null)hideShelves();
        super.onStop();
    }
    @Override protected void onResume(){
        super.onResume();
        showBattery();
        if(!RemoteService.allowed(this))prefs.edit().remove(RemoteService.KEY).apply();
        else RemoteService.restore(this);
        root.removeCallbacks(checkNight);root.postDelayed(checkNight,60000);
        if(tiles[6]!=null){if(galleryMode)gallery();album.resume();refreshIcons=true;showSlot(selected);refreshIcons=false;appearance();resetIdle();}
    }
    @Override protected void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out);out.putInt("slot",selected);
    }
    @Override protected void onDestroy(){aerial.stop();prefs.unregisterOnSharedPreferenceChangeListener(changes);if(album!=null)album.close();if(hub!=null)hub.destroy();super.onDestroy();}
    private void finishMove(boolean cancel){
        int target=selected;
        if(cancel){
            target=moveFrom;
            pins.add(target,pins.remove(selected));
        }else save();
        moveFrom=-1;appearance();
        showSlot(target);
    }
    @Override public void onBackPressed(){
        if(moveFrom>=0)finishMove(true);
        else if(getCurrentFocus() instanceof Shortcut)showSlot(selected);
        else super.onBackPressed();
    }
    @Override public boolean onKeyDown(int key,KeyEvent e){
        if(tiles[6]==null)return super.onKeyDown(key,e);
        boolean top=getCurrentFocus() instanceof Shortcut;
        if(key==KeyEvent.KEYCODE_DPAD_LEFT||key==KeyEvent.KEYCODE_DPAD_RIGHT){
            int dir=key==KeyEvent.KEYCODE_DPAD_RIGHT?1:-1;
            if(top){
                int pos=Arrays.asList(tools).indexOf(getCurrentFocus());
                tools[Math.max(0,Math.min(2,pos+dir))].requestFocus();
            }else{
                int dest=selected+dir;
                if(dest>=0&&dest<=(moveFrom<0?pins.size():pins.size()-1)){
                    if(moveFrom>=0)Collections.swap(pins,selected,dest);
                    showSlot(dest);
                }
            }
            return true;
        }
        if(key==KeyEvent.KEYCODE_DPAD_UP||key==KeyEvent.KEYCODE_MENU||
                key==KeyEvent.KEYCODE_DPAD_DOWN||key==KeyEvent.KEYCODE_ALL_APPS){
            if(e.getRepeatCount()==0&&moveFrom<0){
                if(key==KeyEvent.KEYCODE_DPAD_DOWN&&top)showSlot(selected);
                else if(key==KeyEvent.KEYCODE_DPAD_DOWN||key==KeyEvent.KEYCODE_ALL_APPS)library();
                else if(!top&&key==KeyEvent.KEYCODE_DPAD_UP&&watchingPlex()&&shelves.enter())shelfLabel();
                else if(!top)tools[0].requestFocus();
            }
            return true;
        }
        return super.onKeyDown(key,e);
    }
    private void edit(int index){
        if(moveFrom>=0){finishMove(false);return;}
        if(index==pins.size()){library();return;}
        String pkg=pins.get(index);
        List<String> options=new ArrayList<>();
        if(PACKAGES[0].equals(pkg))options.add("Библиотека Plex");
        if(pins.size()>1)options.add("Переместить");
        options.add("Убрать с главного экрана");
        if(XBOX.equals(pkg)){
            options.add("Выбрать вход Xbox");options.add("Закрепить игру Xbox");
        }
        options.add("Переименовать");
        if(!pkg.startsWith("@"))options.add("О приложении");
        options.add("Добавить приложение");
        String[] items=options.toArray(new String[0]);
        menu(tiles[index-first].name,items,i->{
            switch(items[i]){
                case "Библиотека Plex":hub.open("plex");break;
                case "Переименовать":rename(pkg);break;
                case "О приложении":open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+pkg)));break;
                case "Переместить":moveFrom=index;appearance();preview(index);break;
                case "Убрать с главного экрана":removePin(index);break;
                case "Выбрать вход Xbox":inputs(true);break;
                case "Закрепить игру Xbox":pinGame();break;
                default:library();
            }
        });
    }
    private void removePin(int index){
        pins.remove(index);save();showSlot(Math.min(index,Math.max(0,pins.size()-1)));
    }
    void menu(String label,String[] rows,java.util.function.IntConsumer onPick){
        menu(label,rows,null,onPick);
    }
    private void menu(String label,String[] rows,List<String> keys,java.util.function.IntConsumer onPick){
        ArrayAdapter<String> adapter=new ArrayAdapter<String>(this,android.R.layout.simple_list_item_1,rows){
            @Override public View getView(int pos,View recycled,ViewGroup parent){
                TextView row=(TextView)super.getView(pos,recycled,parent);
                row.setTextColor(new android.content.res.ColorStateList(
                    new int[][]{{android.R.attr.state_selected},{android.R.attr.state_pressed},{}},
                    new int[]{0xff132036,0xff132036,0xffe6eff9}));
                row.setSingleLine(true);row.setEllipsize(android.text.TextUtils.TruncateAt.END);
                row.setPadding(px(32),0,px(24),0);
                row.setMinHeight(px(78));
                row.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,px(26));
                if(keys!=null){
                    String pkg=keys.get(pos);
                    Drawable icon=null;
                    try{
                        icon=pkg.startsWith("@")?getDrawable(android.R.drawable.ic_media_play):
                                getPackageManager().getApplicationIcon(pkg);
                    }catch(PackageManager.NameNotFoundException ignored){}
                    if(icon!=null)icon.setBounds(0,0,px(46),px(46));
                    row.setCompoundDrawablePadding(px(18));
                    row.setCompoundDrawables(icon,null,null,null);
                }
                return row;
            }
        };
        TextView heading=new TextView(this);
        heading.setText(label);heading.setTextColor(0xffbbdcfa);heading.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,px(28));
        heading.setPadding(px(38),px(28),px(32),px(20));
        AlertDialog dialog=new AlertDialog.Builder(this).setCustomTitle(heading)
                .setAdapter(adapter,(d,i)->onPick.accept(i)).create();
        dialog.show();
        ListView list=dialog.getListView();
        list.setSelector(Panel.background(0xffe3f2ff,px(18)));list.setDivider(null);
        list.setPadding(px(12),0,px(12),px(18));
        Window window=dialog.getWindow();
        GradientDrawable bg=new GradientDrawable();
        bg.setColor(0xf5142133);bg.setCornerRadius(px(30));
        window.setBackgroundDrawable(bg);window.setDimAmount(.42f);
        window.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        WindowManager.LayoutParams lp=window.getAttributes();
        lp.x=px(64);lp.width=px(640);window.setAttributes(lp);
    }
    void notice(String message){
        new Prompt(this).setTitle("Orca TV").setMessage(message).setPositiveButton("ОК",null).show();
    }
    void open(Intent intent){
        try{startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));}
        catch(ActivityNotFoundException|SecurityException ex){notice("Не удалось открыть. Проверьте доступность приложения или входа.");}
    }
    private void activate(int slot){
        if(moveFrom>=0){finishMove(false);return;}
        if(slot==pins.size()){library();return;}
        String key=pins.get(slot);
        if(key.startsWith("@game:")){
            TvInputInfo port=boundInput();
            if(port!=null)tune(port);else inputs(true);
        }else if(key.startsWith("@hdmi:")){
            TvInputInfo input=pinned(key);
            if(input!=null)tune(input);else inputs(false);
        }else if(feature(key)!=null)runFeature(feature(key));
        else if(XBOX.equals(pins.get(slot))){
            TvInputInfo info=boundInput();
            if(info==null)inputs(true);else tune(info);
        }else{
            Intent intent=launch(pins.get(slot));
            if(intent!=null)open(intent);else edit(slot);
        }
    }
    static Map<String,String> catalog(Context context){
        PackageManager pm=context.getPackageManager();
        Map<String,String> labels=new HashMap<>();
        for(String category:new String[]{Intent.CATEGORY_LAUNCHER,Intent.CATEGORY_LEANBACK_LAUNCHER}){
            Intent query=new Intent(Intent.ACTION_MAIN).addCategory(category);
            for(ResolveInfo r:pm.queryIntentActivities(query,0)){
                String pkg=r.activityInfo.packageName;
                if(!pkg.equals(context.getPackageName())&&r.activityInfo.exported)labels.put(pkg,r.loadLabel(pm).toString());
            }
        }
        labels.put(XBOX,"Xbox · HDMI");
        for(int i=0;i<FEATURES.length;i++)labels.put("@"+FEATURES[i],LABELS[i]);
        return labels;
    }
    private void library(){
        Map<String,String> labels=catalog(this);
        List<String> keys=new ArrayList<>(labels.keySet());
        java.text.Collator order=java.text.Collator.getInstance(new Locale("ru"));
        keys.sort((a,b)->order.compare(labels.get(a),labels.get(b)));
        String[] names=new String[keys.size()];
        for(int i=0;i<keys.size();i++){
            String pkg=keys.get(i);
            names[i]=labels.get(pkg)+(pins.contains(pkg)?"   ✓":"");
        }
        menu("Все приложения",names,keys,i->{
            String pkg=keys.get(i);
            int index=pins.indexOf(pkg);
            menu(labels.get(pkg),new String[]{"Открыть",index<0?"На главный экран":"Убрать с главного экрана"},choice->{
                if(choice==1){
                    if(index<0){pins.add(pkg);save();showSlot(pins.size()-1);}
                    else removePin(index);
                }else if(feature(pkg)!=null)runFeature(feature(pkg));
                else if(XBOX.equals(pkg)){
                    TvInputInfo input=boundInput();
                    if(input==null)inputs(true);else tune(input);
                }else{
                    Intent intent=launch(pkg);
                    if(intent!=null)open(intent);else notice("Приложение недоступно");
                }
            });
        });
    }
    private List<TvInputInfo> hdmi(){
        List<TvInputInfo> ports=new ArrayList<>();
        try{
            TvInputManager manager=getSystemService(TvInputManager.class);
            if(manager==null)return ports;
            for(TvInputInfo input:manager.getTvInputList())
                if(input.getType()==TvInputInfo.TYPE_HDMI&&input.isPassthroughInput())ports.add(input);
        }catch(SecurityException ignored){}
        return ports;
    }
    private TvInputInfo boundInput(){
        String id=prefs.getString("slot3","");
        for(TvInputInfo input:hdmi())if(id.equals(input.getId()))return input;
        return null;
    }
    private String inputName(TvInputInfo input){
        CharSequence label=input.loadCustomLabel(this);
        return String.valueOf(label==null?input.loadLabel(this):label);
    }
    private String inputHint(){
        TvInputInfo input=boundInput();
        if(input==null)return "ОК · Выбрать вход HDMI";
        return inputName(input)+" · "+inputState(input);
    }
    private String inputState(TvInputInfo input){
        String status="Состояние неизвестно";
        try{
            int state=getSystemService(TvInputManager.class).getInputState(input.getId());
            if(state==TvInputManager.INPUT_STATE_CONNECTED)status="Подключён";
            if(state==TvInputManager.INPUT_STATE_CONNECTED_STANDBY)status="Ожидание";
            if(state==TvInputManager.INPUT_STATE_DISCONNECTED)status="Нет подключения";
        }catch(IllegalArgumentException|SecurityException ignored){}
        return status;
    }
    private void tune(TvInputInfo input){
        open(new Intent(Intent.ACTION_VIEW).setDataAndType(
                TvContract.buildChannelUriForPassthroughInput(input.getId()),TvContract.Channels.CONTENT_ITEM_TYPE));
    }
    private void inputs(boolean bind){
        List<TvInputInfo> ports=hdmi();
        if(ports.isEmpty()){notice("Телевизор не предоставил список HDMI. Используйте кнопку входов на пульте.");return;}
        String[] names=new String[ports.size()];
        for(int i=0;i<names.length;i++)names[i]=inputName(ports.get(i))+"  ·  "+inputState(ports.get(i));
        menu(bind?"Вход Xbox":"Входы HDMI",names,i->{
            TvInputInfo port=ports.get(i);
            if(!bind){tune(port);return;}
            prefs.edit().putString("slot3",port.getId()).apply();
            showSlot(Math.max(0,pins.indexOf(XBOX)));
        });
    }
    private final class Tile extends View {
        int slot;
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        String name;
        Intent intent;
        Drawable icon;
        Tile(){super(Home.this);setFocusable(true);setClickable(true);}
        void update(int index){
            String key=index==pins.size()?null:pins.get(index);
            if(Objects.equals(key,getTag())&&name!=null&&isAttachedToWindow()&&
                    !refreshIcons)return;
            setTag(key);
            slot=Arrays.asList(PACKAGES).indexOf(key);
            icon=null;intent=null;
            if(key==null){
                slot=5;name="Добавить приложение";
            }else if(feature(key)!=null){
                slot=6;
                if(key.startsWith("@game:"))name="Xbox";
                else if(key.startsWith("@hdmi:")){
                    TvInputInfo port=pinned(key);
                    name=port==null?"HDMI":inputName(port);
                }else{
                    name=LABELS[Arrays.asList(FEATURES).indexOf(feature(key))];
                    icon=new Glyph(feature(key));
                }
            }else{
                if(slot<0)slot=4;
                name=slot==4?key:NAMES[slot];
                if(slot!=3)intent=launch(key);
                if(slot==4){
                    try{
                        PackageManager pm=getPackageManager();
                        ApplicationInfo app=pm.getApplicationInfo(key,0);
                        name=app.loadLabel(pm).toString();icon=app.loadIcon(pm);
                    }catch(PackageManager.NameNotFoundException ignored){}
                }
            }
            String alias=prefs.getString("name:"+key,"");
            if(!alias.isEmpty())name=alias;
            setContentDescription(name);invalidate();
        }
        @Override protected void onDraw(Canvas c){
            c.save();c.scale(getWidth()/178f,getHeight()/115f);
            paint.setStyle(Paint.Style.FILL);paint.setColor(slot==5?0x55232a39:slot==6?0xff25354b:COLORS[slot]);
            c.drawRoundRect(4,4,174,111,17,17,paint);
            paint.setColor(isFocused()?0x28ffffff:0x10ffffff);
            c.drawRoundRect(4,4,174,111,17,17,paint);
            if(isFocused()){
                paint.setColor(Color.WHITE);paint.setStrokeWidth(2.5f);paint.setStyle(Paint.Style.STROKE);
                c.drawRoundRect(1.5f,1.5f,176.5f,113.5f,19,19,paint);
            }
            if(icon!=null){
                if(icon instanceof Glyph)icon.setBounds(59,27,119,87);
                else icon.setBounds(48,16,130,98);
                icon.draw(c);
            }
            else drawSymbol(c);
            c.restore();
        }
        private void drawSymbol(Canvas c){
            paint.setStyle(Paint.Style.FILL);paint.setColor(Color.WHITE);
            paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(42);
            if(slot==6){
                String code=feature((String)getTag());
                String label=code.startsWith("game:")?"Xbox":"HDMI";
                paint.setTextSize(label.length()>1?32:55);
                c.drawText(label,89,label.length()>1?69:76,paint);
            }else if(slot==0){
                c.drawText("Ple",78,72,paint);paint.setColor(0xffffb629);c.drawText("x",121,72,paint);
            }else if(slot==1){
                paint.setColor(0xfffa1220);c.drawRoundRect(17,44,55,71,7,7,paint);
                paint.setColor(Color.WHITE);Path p=new Path();p.moveTo(31,50);p.lineTo(44,57);p.lineTo(31,65);c.drawPath(p,paint);
                paint.setColor(Color.BLACK);paint.setTextSize(23);c.drawText("YouTube",106,66,paint);
            }else if(slot==2){
                c.rotate(45,89,57);c.drawRect(68,36,86,54,paint);c.drawRect(92,36,110,54,paint);
                c.drawRect(92,60,110,78,paint);Path p=new Path();p.moveTo(68,60);p.lineTo(86,78);p.lineTo(68,78);c.drawPath(p,paint);
            }else if(slot==3){
                c.drawCircle(89,57,25,paint);paint.setColor(COLORS[3]);
                Path p=new Path();p.moveTo(70,76);p.quadTo(77,59,89,51);p.quadTo(101,59,108,76);
                p.quadTo(105,60,94,49);p.quadTo(99,41,108,39);p.quadTo(100,37,89,43);
                p.quadTo(78,37,70,39);p.quadTo(79,41,84,49);p.quadTo(73,60,70,76);c.drawPath(p,paint);
            }else{
                paint.setTextSize(54);paint.setTypeface(Typeface.DEFAULT);
                c.drawText(slot==5?"+":"?",89,75,paint);
            }
        }
    }
}
