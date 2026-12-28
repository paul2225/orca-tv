package tv.orca.minimal;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Calendar;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Shell-only channel for pairing, launcher preferences and fallback requests. */
public final class Bridge extends ContentProvider {
    static final BlockingQueue<JSONObject> out=new ArrayBlockingQueue<>(1);
    static volatile Consumer<JSONObject> receive;
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static final ExecutorService io=Executors.newSingleThreadExecutor();
    @Override public boolean onCreate(){return true;}
    @Override public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
        if(Binder.getCallingUid()!=2000)throw new SecurityException();
        if("r".equals(mode)&&("/layout".equals(uri.getPath())||"/schedule".equals(uri.getPath()))){
            return openPipeHelper(uri,"application/json",null,null,(fd,u,t,b,o)->{
                try(OutputStream stream=new ParcelFileDescriptor.AutoCloseOutputStream(fd)){
                    String value="/layout".equals(u.getPath())?LayoutStore.snapshot(getContext(),true).toString():
                        getContext().getSharedPreferences("runtime",0).getString("schedule","");
                    stream.write(value.getBytes(StandardCharsets.UTF_8));
                }catch(Exception ignored){}
            });
        }
        if("r".equals(mode)&&"/request".equals(uri.getPath())){
            return openPipeHelper(uri,"application/json",null,null,(fd,u,t,b,o)->{
                try(OutputStream stream=new ParcelFileDescriptor.AutoCloseOutputStream(fd)){
                    JSONObject request=out.poll(7,TimeUnit.SECONDS);
                    if(request==null)request=new JSONObject();
                    request.put("layoutVersion",1);
                    request.put("alerts",getContext().getSharedPreferences("dock",0).getBoolean("alerts",false));
                    SharedPreferences settings=getContext().getSharedPreferences("dock",0);
                    request.put("aerial",getContext().getFileStreamPath(Aerial.FILE).isFile()?settings.getString("aerialHash",""):"");
                    JSONArray pool=new JSONArray();
                    for(int i=0;i<settings.getInt("poolSize",0);i++){
                        String key="pool-"+i+".jpg";
                        pool.put(getContext().getFileStreamPath(key).isFile()?settings.getString(key,""):"");
                    }
                    request.put("pool",pool);
                    stream.write(request.toString().getBytes(StandardCharsets.UTF_8));
                }catch(Exception ignored){}
            });
        }
        boolean settingsWrite="/settings".equals(uri.getPath());
        if((!settingsWrite&&!"/reply".equals(uri.getPath()))||!("w".equals(mode)||"wt".equals(mode)))throw new SecurityException();
        try{
            ParcelFileDescriptor[] ends=ParcelFileDescriptor.createPipe();
            io.execute(()->{
                try(InputStream input=new ParcelFileDescriptor.AutoCloseInputStream(ends[0])){
                    ByteArrayOutputStream data=new ByteArrayOutputStream();
                    byte[] buf=new byte[16384];
                    int n;
                    while((n=input.read(buf))!=-1){
                        if(data.size()+n>4000000)return;
                        data.write(buf,0,n);
                    }
                    JSONObject reply=new JSONObject(data.toString("UTF-8"));
                    if(settingsWrite&&reply.has("access")){LocalApi.setup(getContext(),reply);return;}
                    MAIN.post(()->{
                        if(settingsWrite){LayoutStore.apply(getContext(),reply);return;}
                        if(Panel.reply(reply))return;
                        if(reply.has("poolSize"))getContext().getSharedPreferences("dock",0).edit()
                            .putInt("poolSize",Math.max(0,Math.min(12,reply.optInt("poolSize")))).apply();
                        else if(reply.has("alert"))notifyUser(reply.optString("alert"));
                        else if(receive!=null)receive.accept(reply);
                    });
                }catch(Exception ignored){}
            });
            return ends[1];
        }catch(IOException ex){throw new FileNotFoundException();}
    }
    private void notifyUser(String label){
        Context c=getContext();
        SharedPreferences p=c.getSharedPreferences("dock",0);
        int h=Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if(!p.getBoolean("alerts",false)||((h>=23||h<8)&&p.getBoolean("quiet",true)))return;
        NotificationManager m=c.getSystemService(NotificationManager.class);
        if(!m.areNotificationsEnabled())return;
        m.createNotificationChannel(new NotificationChannel("events","Orca TV",NotificationManager.IMPORTANCE_HIGH));
        boolean door=label.contains("домофон");
        Intent i=new Intent(c,Home.class).putExtra("screen",door?"home":"downloads");
        PendingIntent pi=PendingIntent.getActivity(c,door?1:0,i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        try{
            m.notify(label.hashCode(),new Notification.Builder(c,"events").setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("Orca TV").setContentText(label).setTimeoutAfter(30000)
                .setAutoCancel(true).setContentIntent(pi).build());
        }catch(SecurityException ignored){}
    }
    public String getType(Uri u){return "application/json";}
    public Cursor query(Uri u,String[] p,String s,String[] a,String o){throw new UnsupportedOperationException();}
    public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
    public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
}
