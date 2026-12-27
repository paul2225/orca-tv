package tv.orca.minimal;

import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.widget.ImageView;

import java.io.*;
import java.util.*;
import java.util.concurrent.*;

final class Album {
    static final int PICK=185;
    private static final String MAIN="wallpaper.jpg";
    private final Home home;
    private final ImageView view;
    private final SharedPreferences prefs;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Handler ui=new Handler(Looper.getMainLooper());
    private int generation,dim=-1;
    private final Runnable tick=()->step(true);
    private final Random rng=new Random();
    private boolean active;
    Album(Home home,ImageView view,SharedPreferences prefs){
        this.home=home;this.view=view;this.prefs=prefs;
        resume();
    }
    void setDim(int value){
        if(dim==value)return;
        dim=value;
        display(prefs.getString("wall",MAIN));
    }
    void resume(){active=true;schedule();}
    void pause(){active=false;ui.removeCallbacks(tick);}
    void close(){pause();generation++;worker.shutdownNow();}
    private void schedule(){
        ui.removeCallbacks(tick);
        int minutes=prefs.getInt("rotation",30);
        if(active&&minutes>0)ui.postDelayed(tick,minutes*60000L);
    }
    private List<String> files(){
        List<String> all=new ArrayList<>();
        if(home.getFileStreamPath(MAIN).isFile())all.add(MAIN);
        String[] files=home.getFilesDir().list((dir,name)->name.matches("album-[a-zA-Z0-9_-]+[.]jpg"));
        if(files!=null){Arrays.sort(files);Collections.addAll(all,files);}
        return all;
    }
    private void step(boolean auto){
        List<String> all=files();
        if(!prefs.getBoolean("privateOnly",false)||all.isEmpty()){
            int before=all.size();
            for(int i=0;i<prefs.getInt("poolSize",0);i++){
                String key="pool-"+i+".jpg";
                if(home.getFileStreamPath(key).isFile())all.add(key);
            }
            if(all.size()==before)Collections.addAll(all,"fuji","coast","arch");
        }
        String current=prefs.getString("wall",MAIN);
        int next=(all.indexOf(current)+1)%all.size();
        if(auto&&prefs.getBoolean("shuffle",false)&&all.size()>1){
            all.remove(current);next=rng.nextInt(all.size());
        }
        choose(all.get(next));
    }
    private void choose(String name){
        prefs.edit().putString("wall",name).apply();
        display(name);schedule();
    }
    private void display(String name){
        int request=++generation,darkness=dim;
        worker.execute(()->{
            Bitmap bitmap=decode(name);
            // Compose once on the worker. Only the decoded copy is modified.
            if(bitmap==null)return;
            Canvas canvas=new Canvas(bitmap);
            if(darkness>0)canvas.drawColor(Color.argb(darkness,0,0,0));
            Paint shade=new Paint();
            shade.setShader(new LinearGradient(0,0,0,bitmap.getHeight(),
                new int[]{0x53050710,0x00050810,0x18050810,0x9b070913,0xff070911},
                null,Shader.TileMode.CLAMP));
            canvas.drawPaint(shade);
            bitmap.prepareToDraw();
            ui.post(()->{
                if(request!=generation||home.isDestroyed())return;
                view.animate().cancel();
                view.setAlpha(1f);
                view.setImageBitmap(bitmap);
                if(prefs.getBoolean("motion",true)){
                    view.setAlpha(.75f);view.animate().alpha(1).setDuration(350).start();
                }
            });
        });
    }
    private Bitmap decode(String name){
        BitmapFactory.Options opts=new BitmapFactory.Options();
        opts.inMutable=true;
        opts.inPreferredConfig=Bitmap.Config.ARGB_8888;
        if(name.endsWith(".jpg")&&!name.contains("/")){
            File file=home.getFileStreamPath(name);
            if(file.isFile())try{
                BitmapRegionDecoder src=BitmapRegionDecoder.newInstance(file.getPath(),false);
                if(src!=null)try{
                    int w=src.getWidth(),h=src.getHeight();
                    int width=Math.min(w,h*16/9),height=width*9/16;
                    int x=(w-width)/2,y=Math.round((h-height)*(h>w?.65f:.5f));
                    opts.inSampleSize=1;
                    while(width/opts.inSampleSize>3840)opts.inSampleSize*=2;
                    Bitmap bitmap=src.decodeRegion(new Rect(x,y,x+width,y+height),opts);
                    if(bitmap!=null)return bitmap.isMutable()?bitmap:bitmap.copy(Bitmap.Config.ARGB_8888,true);
                }finally{src.recycle();}
            }catch(IOException|RuntimeException ignored){}
        }
        opts.inSampleSize=1;
        return BitmapFactory.decodeResource(home.getResources(),
            name.equals("coast")?R.drawable.coast:name.equals("arch")?R.drawable.arch:R.drawable.fuji,opts);
    }
    void menu(){
        int interval=prefs.getInt("rotation",30);
        home.menu("Обои · "+files().size()+" своих · "+prefs.getInt("poolSize",0)+" с сервера",new String[]{
            "Основное фото","Следующее фото","Интервал · "+(interval==0?"выкл":interval+" мин"),
            prefs.getBoolean("privateOnly",false)?"Только свои фото":"Свои фото и сервер",
            prefs.getBoolean("shuffle",false)?"Случайный порядок":"По порядку",
            "Добавить JPEG","В этот день","Заставка с часами"},i->{
            if(i==0){prefs.edit().putInt("rotation",0).apply();choose(MAIN);}
            if(i==1)step(false);
            if(i==2)home.menu("Смена обоев",new String[]{"Выключить","1 мин","5 мин","15 мин","30 мин","1 час"},n->{
                prefs.edit().putInt("rotation",new int[]{0,1,5,15,30,60}[n]).apply();schedule();
            });
            if(i==3||i==4){
                String key=i==3?"privateOnly":"shuffle";
                prefs.edit().putBoolean(key,!prefs.getBoolean(key,false)).apply();menu();
            }
            if(i==5)pick();
            if(i==6)anniversary();
            if(i==7)home.gallery();
        });
    }
    private void anniversary(){
        String today=new java.text.SimpleDateFormat("MMdd",Locale.US).format(new Date());
        List<String> matches=new ArrayList<>();
        for(String file:files())if(file.startsWith("album-"+today+"-"))matches.add(file);
        if(matches.isEmpty())home.notice("Нет снимков с датой съёмки на сегодня.");
        else choose(matches.get(rng.nextInt(matches.size())));
    }
    private void pick(){
        try{
            home.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .setType("image/jpeg").addCategory(Intent.CATEGORY_OPENABLE)
                .putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true),PICK);
        }catch(ActivityNotFoundException|SecurityException ex){
            home.notice("На этой прошивке нет выбора файлов. Доступен импорт с сервера.");
        }
    }
    void imported(Intent data){
        List<Uri> uris=new ArrayList<>();
        ClipData items=data.getClipData();
        if(items!=null){
            for(int i=0;i<Math.min(32,items.getItemCount());i++)uris.add(items.getItemAt(i).getUri());
        }else if(data.getData()!=null)uris.add(data.getData());
        worker.execute(()->{
            int ok=0;
            for(Uri uri:uris){
                if(uri==null||!"content".equals(uri.getScheme()))continue;
                File tmp=null;
                try(InputStream in=home.getContentResolver().openInputStream(uri)){
                    if(in==null)continue;
                    tmp=File.createTempFile("photo",".part",home.getFilesDir());
                    try(OutputStream out=new FileOutputStream(tmp)){
                        byte[] buf=new byte[32768];int n,total=0;
                        while((n=in.read(buf))!=-1){
                            if((total+=n)>16000000)throw new IOException();
                            out.write(buf,0,n);
                        }
                    }
                    if(WallpaperImport.store(home,tmp,true))ok++;
                }catch(Exception ignored){}
                finally{if(tmp!=null&&tmp.exists())tmp.delete();}
            }
            int count=ok;
            ui.post(()->{if(!home.isDestroyed()&&active)home.notice("Добавлено фото: "+count);});
        });
    }
}
