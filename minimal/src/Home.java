package tv.orca.minimal;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.media.tv.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

public final class Home extends Activity {
    private static final String[] NAMES={"Plex","YouTube","Kodi","Xbox","Monet","Дом","Загрузки"};
    private static final String[] PACKAGES={"com.plexapp.android","com.google.android.youtube.tv","org.xbmc.kodi"};
    private static final int[] COLORS={0xff23242b,0xfffafafa,0xff098ad7,0xff229434,0xff8b61ed,0xfff58c22,0xff435671};
    private final ExecutorService decoder=Executors.newSingleThreadExecutor();
    private int selected;
    private float scale;
    private FrameLayout root;
    private ImageView image;
    private TextView title,subtitle;
    private final Tile[] tiles=new Tile[7];
    private SharedPreferences prefs;
    private int px(float n){return Math.round(n*scale);}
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
        image=new ImageView(this);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        root.addView(image,-1,-1);
        loadWallpaper();
        View shade=new View(this);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x53050710,0x00050810,0x18050810,0x9b070913,0xff070911}));
        root.addView(shade,-1,-1);
        TextView logo=new TextView(this);
        text(logo,22,true); logo.setLetterSpacing(.24f); logo.setText("ORCA");
        place(logo,152,46,200,50);
        View fin=new View(this){
            @Override protected void onDraw(Canvas c){
                Path p=new Path(); p.moveTo(1,31); p.quadTo(14,29,24,11); p.quadTo(29,2,45,2);
                p.quadTo(35,10,39,22); p.quadTo(45,32,59,32); p.quadTo(39,38,25,29);
                p.quadTo(15,35,1,31); Paint a=new Paint(1); a.setColor(Color.WHITE);
                c.scale(getWidth()/60f,getHeight()/40f); c.drawPath(p,a);
            }
        };
        place(fin,100,55,47,31);
        TextClock clock=new TextClock(this);
        text(clock,27,false); clock.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        clock.setFormat12Hour("HH:mm"); clock.setFormat24Hour("HH:mm");
        place(clock,1280,46,214,50);
        title=new TextView(this); subtitle=new TextView(this);
        text(title,68,true); title.setLetterSpacing(-.04f); text(subtitle,24,false);
        subtitle.setTextColor(0xffe6e8ed);
        place(title,106,492,1370,92); place(subtitle,109,586,1370,46);
        View glass=new View(this); GradientDrawable band=new GradientDrawable();
        band.setCornerRadius(px(34)); band.setColor(0x33b5bdd4); band.setStroke(px(1.5f),0x44ffffff);
        glass.setBackground(band); place(glass,96,684,1408,151);
        for(int i=0;i<tiles.length;i++){
            final int slot=i;
            Tile tile=tiles[i]=new Tile(i);
            tile.setOnClickListener(v->activate(slot));
            tile.setOnLongClickListener(v->{if(slot==3)inputs();else library(slot);return true;});
            tile.setOnFocusChangeListener((v,focus)->{
                float z=focus?1.12f:1f;
                v.animate().scaleX(z).scaleY(z).setDuration(155).start();
                if(focus) preview(slot);
                v.invalidate();
            });
            place(tile,120+i*197,702,178,115);
        }
        refresh();
        tiles[initial].requestFocus();
        preview(initial);
    }
    private void refresh(){
        for(Tile t:tiles)t.update();
    }
    private void preview(int slot){
        selected=slot;
        title.setText(tiles[slot].name);
        String hint=slot==3?inputHint():tiles[slot].intent!=null?"Открыть приложение":
                slot<3?"Приложение не найдено · ОК для выбора":"Удерживайте ОК, чтобы назначить приложение";
        subtitle.setText(hint);
    }
    private void loadWallpaper(){
        decoder.execute(()->{
            Bitmap bitmap=readWallpaper();
            runOnUiThread(()->{
                if(!isDestroyed())image.setImageBitmap(bitmap);
            });
        });
    }
    private Bitmap readWallpaper(){
        java.io.File file=getFileStreamPath("wallpaper.jpg");
        if(file.isFile()){
            try{
                BitmapRegionDecoder source=BitmapRegionDecoder.newInstance(file.getPath(),false);
                if(source!=null){
                    try{
                        int w=source.getWidth(),h=source.getHeight();
                        int width=Math.min(w,h*16/9),height=width*9/16;
                        int left=(w-width)/2;
                        // Lower framing for portrait photos, keeping the subject above the dock.
                        int top=Math.round((h-height)*(h>w?.65f:.5f));
                        BitmapFactory.Options opts=new BitmapFactory.Options();
                        opts.inPreferredConfig=Bitmap.Config.ARGB_8888;
                        opts.inSampleSize=1;
                        while(width/opts.inSampleSize>3840)opts.inSampleSize*=2;
                        Bitmap result=source.decodeRegion(new Rect(left,top,left+width,top+height),opts);
                        if(result!=null)return result;
                    }finally{source.recycle();}
                }
            }catch(java.io.IOException|IllegalArgumentException ignored){
                // Use the bundled landscape if the local image cannot be decoded.
            }
        }
        return BitmapFactory.decodeResource(getResources(),R.drawable.fuji);
    }
    @Override protected void onResume(){
        super.onResume();
        if(tiles[6]!=null){refresh();preview(selected);}
    }
    @Override protected void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out);out.putInt("slot",selected);
    }
    @Override protected void onDestroy(){decoder.shutdownNow();super.onDestroy();}
    @Override public boolean onKeyDown(int key,KeyEvent e){
        if(key==KeyEvent.KEYCODE_DPAD_DOWN||key==KeyEvent.KEYCODE_ALL_APPS){
            if(e.getRepeatCount()==0)library(-1);
            return true;
        }
        if(key==KeyEvent.KEYCODE_DPAD_UP||key==KeyEvent.KEYCODE_MENU){
            if(e.getRepeatCount()==0)settings();
            return true;
        }
        return super.onKeyDown(key,e);
    }
    private void settings(){
        new AlertDialog.Builder(this).setTitle("Orca TV  ·  0.1.1").setItems(new String[]{
                "Все приложения","Входы HDMI","Настройки телевизора","Вернуть исходную плитку",
                "Подсказки для пульта"},(d,i)->{
            switch(i){
                case 0:library(-1);break;
                case 1:inputs();break;
                case 2:open(new Intent(Settings.ACTION_SETTINGS));break;
                case 3:prefs.edit().remove("slot"+selected).apply();refresh();preview(selected);break;
                case 4:notice("Влево и вправо — выбор плитки. Вниз — приложения. Вверх — меню. Удерживайте ОК для назначения приложения или входа Xbox.");break;
            }
        }).show();
    }
    private void notice(String message){
        new AlertDialog.Builder(this).setTitle("Orca TV").setMessage(message).setPositiveButton("ОК",null).show();
    }
    private void open(Intent intent){
        try{startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));}
        catch(ActivityNotFoundException|SecurityException ex){notice("Не удалось открыть. Проверьте доступность приложения или входа.");}
    }
    private void activate(int slot){
        if(slot==3){
            TvInputInfo info=boundInput();
            if(info==null)inputs();
            else open(new Intent(Intent.ACTION_VIEW,TvContract.buildChannelUriForPassthroughInput(info.getId())));
        }else if(tiles[slot].intent!=null)open(tiles[slot].intent);
        else if(slot<3)library(slot);
        else notice("Раздел «"+NAMES[slot]+"» пока не подключён. Удерживайте ОК, чтобы выбрать приложение телевизора.");
    }
    private void library(int slot){
        PackageManager pm=getPackageManager();
        Intent query=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        TreeMap<String,String> apps=new TreeMap<>();
        for(ResolveInfo r:pm.queryIntentActivities(query,0)){
            String pkg=r.activityInfo.packageName;
            if(pkg.equals(getPackageName()))continue;
            String name=r.loadLabel(pm).toString();
            if(apps.containsKey(name))name+=" · "+pkg;
            apps.put(name,pkg);
        }
        if(apps.isEmpty()){notice("Нет доступных ТВ-приложений.");return;}
        String[] names=apps.keySet().toArray(new String[0]);
        new AlertDialog.Builder(this).setTitle(slot<0?"Все приложения":"Назначить на плитку")
            .setItems(names,(d,i)->{
                String pkg=apps.get(names[i]);
                if(slot<0){
                    Intent intent=pm.getLeanbackLaunchIntentForPackage(pkg);
                    if(intent!=null)open(intent);
                }else{
                    prefs.edit().putString("slot"+slot,pkg).apply();refresh();preview(slot);
                }
            }).show();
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
        String status="Состояние неизвестно";
        try{
            int state=getSystemService(TvInputManager.class).getInputState(input.getId());
            if(state==TvInputManager.INPUT_STATE_CONNECTED)status="Подключён";
            if(state==TvInputManager.INPUT_STATE_DISCONNECTED)status="Нет подключения";
        }catch(IllegalArgumentException|SecurityException ignored){}
        return inputName(input)+" · "+status;
    }
    private void inputs(){
        List<TvInputInfo> ports=hdmi();
        if(ports.isEmpty()){notice("Телевизор не предоставил список HDMI. Используйте кнопку входов на пульте.");return;}
        String[] names=new String[ports.size()];
        for(int i=0;i<names.length;i++)names[i]=inputName(ports.get(i));
        new AlertDialog.Builder(this).setTitle("Вход Xbox").setItems(names,(d,i)->{
            prefs.edit().putString("slot3",ports.get(i).getId()).apply();
            tiles[3].requestFocus();preview(3);
        }).show();
    }
    private final class Tile extends View {
        final int slot;
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        String name;
        Intent intent;
        Drawable icon;
        Tile(int index){super(Home.this);slot=index;setFocusable(true);setClickable(true);}
        void update(){
            PackageManager pm=getPackageManager();
            String pkg=prefs.getString("slot"+slot,slot<3?PACKAGES[slot]:null);
            name=NAMES[slot];icon=null;intent=null;
            if(pkg!=null){
                intent=pm.getLeanbackLaunchIntentForPackage(pkg);
                if(intent!=null&&prefs.contains("slot"+slot)){
                    try{
                        ApplicationInfo app=pm.getApplicationInfo(pkg,0);
                        name=app.loadLabel(pm).toString();icon=app.loadIcon(pm);
                    }catch(PackageManager.NameNotFoundException ignored){}
                }
            }
            setContentDescription(name);invalidate();
        }
        @Override protected void onDraw(Canvas c){
            c.save();c.scale(getWidth()/178f,getHeight()/115f);
            paint.setStyle(Paint.Style.FILL);paint.setColor(COLORS[slot]);
            c.drawRoundRect(4,4,174,111,17,17,paint);
            if(isFocused()){
                paint.setColor(Color.WHITE);paint.setStrokeWidth(2.5f);paint.setStyle(Paint.Style.STROKE);
                c.drawRoundRect(1.5f,1.5f,176.5f,113.5f,19,19,paint);
            }
            if(icon!=null){icon.setBounds(53,21,125,93);icon.draw(c);}
            else drawSymbol(c);
            c.restore();
        }
        private void drawSymbol(Canvas c){
            paint.setStyle(Paint.Style.FILL);paint.setColor(Color.WHITE);
            paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(42);
            if(slot==0){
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
            }else if(slot==4){
                Path p=new Path();p.moveTo(89,26);p.quadTo(89,57,120,57);p.quadTo(89,57,89,88);
                p.quadTo(89,57,58,57);p.quadTo(89,57,89,26);c.drawPath(p,paint);
            }else{
                paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(4);paint.setStrokeCap(Paint.Cap.ROUND);
                Path p=new Path();
                if(slot==5){
                    p.moveTo(67,55);p.lineTo(89,37);p.lineTo(111,55);p.moveTo(73,51);p.lineTo(73,76);
                    p.lineTo(84,76);p.lineTo(84,63);p.lineTo(94,63);p.lineTo(94,76);p.lineTo(105,76);p.lineTo(105,51);
                }else{
                    p.moveTo(89,36);p.lineTo(89,65);p.moveTo(76,53);p.lineTo(89,66);p.lineTo(102,53);
                    p.moveTo(70,68);p.lineTo(70,77);p.lineTo(108,77);p.lineTo(108,68);
                }
                c.drawPath(p,paint);
            }
        }
    }
}
