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
        place(clock,1375,46,119,50);
        for(int i=0;i<tools.length;i++){
            final int index=i;
            Shortcut tool=new Shortcut(this,i);
            tools[i]=tool;
            tool.setOnClickListener(v->{
                if(index==0)library();
                else if(index==1)inputs(false);
                else open(new Intent(Settings.ACTION_SETTINGS));
            });
            tool.setOnFocusChangeListener((v,focus)->{
                v.invalidate();
                if(focus){
                    title.setText(v.getContentDescription());
                    subtitle.setText(index==0?"Открыть или закрепить приложение":
                            index==1?"Выбрать источник сигнала":"Открыть настройки телевизора");
                }
            });
            place(tool,1148+i*78,40,62,62);
        }
        title=new TextView(this); subtitle=new TextView(this);
        text(title,68,true); title.setLetterSpacing(-.04f); text(subtitle,24,false);
        subtitle.setTextColor(0xffe6e8ed);
        place(title,106,492,1370,92); place(subtitle,109,586,1370,46);
        glass=new View(this); GradientDrawable band=new GradientDrawable();
        band.setCornerRadius(px(34)); band.setColor(0x33b5bdd4); band.setStroke(px(1.5f),0x44ffffff);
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
                v.animate().scaleX(z).scaleY(z).setDuration(155).start();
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
        tiles[selected-first].requestFocus();
        preview(selected);
    }
    private void position(View v,int x,int width){
        FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)v.getLayoutParams();
        lp.leftMargin=px(x);lp.width=px(width);v.setLayoutParams(lp);
    }
    private void preview(int index){
        selected=index;
        Tile tile=tiles[index-first];
        title.setText(tile.name);
        String hint;
        if(moveFrom>=0)hint="← →   Переместить     ОК   Сохранить     Назад   Отмена";
        else if(index==pins.size())hint="Выбрать из всех приложений";
        else if(XBOX.equals(pins.get(index)))hint=inputHint()+"   ·   Удерживайте ОК для меню";
        else hint=(tile.intent==null?"Недоступно":"Открыть")+"   ·   Удерживайте ОК для меню";
        subtitle.setText(hint);
        counter.setText(pins.size()>=7?(index+1)+" / "+(pins.size()+1):"");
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
        if(tiles[6]!=null){refreshIcons=true;showSlot(selected);refreshIcons=false;}
    }
    @Override protected void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out);out.putInt("slot",selected);
    }
    @Override protected void onDestroy(){decoder.shutdownNow();super.onDestroy();}
    private void finishMove(boolean cancel){
        int target=selected;
        if(cancel){
            target=moveFrom;
            pins.add(target,pins.remove(selected));
        }else save();
        moveFrom=-1;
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
        if(pins.size()>1)options.add("Переместить");
        options.add("Убрать с главного экрана");
        if(XBOX.equals(pkg))options.add("Выбрать вход Xbox");
        options.add("Добавить приложение");
        String[] items=options.toArray(new String[0]);
        menu(tiles[index-first].name,items,i->{
            switch(items[i]){
                case "Переместить":moveFrom=index;preview(index);break;
                case "Убрать с главного экрана":removePin(index);break;
                case "Выбрать вход Xbox":inputs(true);break;
                default:library();
            }
        });
    }
    private void removePin(int index){
        pins.remove(index);save();showSlot(Math.min(index,Math.max(0,pins.size()-1)));
    }
    private void menu(String label,String[] rows,java.util.function.IntConsumer onPick){
        menu(label,rows,null,onPick);
    }
    private void menu(String label,String[] rows,List<String> keys,java.util.function.IntConsumer onPick){
        ArrayAdapter<String> adapter=new ArrayAdapter<String>(this,android.R.layout.simple_list_item_1,rows){
            @Override public View getView(int pos,View recycled,ViewGroup parent){
                TextView row=(TextView)super.getView(pos,recycled,parent);
                row.setSingleLine(true);row.setEllipsize(android.text.TextUtils.TruncateAt.END);
                row.setPadding(px(32),0,px(24),0);
                row.setMinHeight(px(78));
                row.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,px(26));
                if(keys!=null){
                    String pkg=keys.get(pos);
                    Drawable icon=null;
                    try{
                        icon=XBOX.equals(pkg)?getDrawable(android.R.drawable.ic_media_play):
                                getPackageManager().getApplicationIcon(pkg);
                    }catch(PackageManager.NameNotFoundException ignored){}
                    if(icon!=null)icon.setBounds(0,0,px(46),px(46));
                    row.setCompoundDrawablePadding(px(18));
                    row.setCompoundDrawables(icon,null,null,null);
                }
                return row;
            }
        };
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(label)
                .setAdapter(adapter,(d,i)->onPick.accept(i)).create();
        dialog.show();
        Window window=dialog.getWindow();
        GradientDrawable bg=new GradientDrawable();
        bg.setColor(0xf51a202c);bg.setCornerRadius(px(30));
        window.setBackgroundDrawable(bg);window.setDimAmount(.42f);
        window.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        WindowManager.LayoutParams lp=window.getAttributes();
        lp.x=px(64);lp.width=px(640);window.setAttributes(lp);
    }
    private void notice(String message){
        new AlertDialog.Builder(this).setTitle("Orca TV").setMessage(message).setPositiveButton("ОК",null).show();
    }
    private void open(Intent intent){
        try{startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));}
        catch(ActivityNotFoundException|SecurityException ex){notice("Не удалось открыть. Проверьте доступность приложения или входа.");}
    }
    private void activate(int slot){
        if(moveFrom>=0){finishMove(false);return;}
        if(slot==pins.size()){library();return;}
        if(XBOX.equals(pins.get(slot))){
            TvInputInfo info=boundInput();
            if(info==null)inputs(true);else tune(info);
        }else{
            Intent intent=launch(pins.get(slot));
            if(intent!=null)open(intent);else edit(slot);
        }
    }
    private void library(){
        PackageManager pm=getPackageManager();
        Map<String,String> labels=new HashMap<>();
        for(String category:new String[]{Intent.CATEGORY_LAUNCHER,Intent.CATEGORY_LEANBACK_LAUNCHER}){
            Intent query=new Intent(Intent.ACTION_MAIN).addCategory(category);
            for(ResolveInfo r:pm.queryIntentActivities(query,0)){
                String pkg=r.activityInfo.packageName;
                if(!pkg.equals(getPackageName())&&r.activityInfo.exported)labels.put(pkg,r.loadLabel(pm).toString());
            }
        }
        labels.put(XBOX,"Xbox · HDMI");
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
                }else if(XBOX.equals(pkg)){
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
            setContentDescription(name);invalidate();
        }
        @Override protected void onDraw(Canvas c){
            c.save();c.scale(getWidth()/178f,getHeight()/115f);
            paint.setStyle(Paint.Style.FILL);paint.setColor(slot==5?0x55232a39:COLORS[slot]);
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
            }else{
                paint.setTextSize(54);paint.setTypeface(Typeface.DEFAULT);
                c.drawText(slot==5?"+":"?",89,75,paint);
            }
        }
    }
}
