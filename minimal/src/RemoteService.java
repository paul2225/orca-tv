package tv.orca.minimal;

import android.app.*;
import android.bluetooth.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.util.Log;
import java.util.UUID;

/** Read the bonded remote's Battery Level while the TV is awake. Never send input. */
public final class RemoteService extends Service {
    static final String KEY="keepRemote";
    private static final String TAG="OrcaRemote";
    private static final UUID BATTERY=UUID.fromString("0000180f-0000-1000-8000-00805f9b34fb");
    private static final UUID LEVEL=UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb");
    private static final long PERIOD=300000;
    private final Handler main=new Handler(Looper.getMainLooper());
    private BluetoothGatt active;
    private boolean registered;
    private int failures;

    static boolean allowed(Context c){
        return Build.VERSION.SDK_INT<31 || c.checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT)
            ==PackageManager.PERMISSION_GRANTED;
    }
    private static boolean enabled(Context c){
        return c.getSharedPreferences("dock",MODE_PRIVATE).getBoolean(KEY,false)&&allowed(c);
    }
    static boolean restore(Context c){
        if(!enabled(c))return false;
        try{
            c.startForegroundService(new Intent(c,RemoteService.class));
            return true;
        }catch(IllegalStateException|SecurityException ex){
            Log.w(TAG,"Start unavailable");
            return false;
        }
    }
    public static final class Restore extends BroadcastReceiver {
        @Override public void onReceive(Context c,Intent i){restore(c);}
    }
    private boolean awake(){return getSystemService(PowerManager.class).isInteractive();}
    private void close(){
        main.removeCallbacks(timeout);
        BluetoothGatt old=active;
        active=null;
        if(old!=null)try{old.close();}catch(SecurityException ignored){}
    }
    private final Runnable tick=this::poll;
    private final Runnable timeout=()->failed("timeout");
    private void schedule(long delay){
        main.removeCallbacks(tick);
        if(awake()&&enabled(this))main.postDelayed(tick,delay);
    }
    private void failed(String reason){
        close();
        Log.w(TAG,reason);
        schedule(++failures<=2?30000:PERIOD);
    }
    private final BroadcastReceiver screen=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){
            if(Intent.ACTION_SCREEN_OFF.equals(i.getAction())){
                main.removeCallbacks(tick);
                close();
                Log.i(TAG,"Paused");
            }else if(active==null){
                failures=0;
                schedule(2500);
            }
        }
    };
    private void poll(){
        if(!enabled(this)){stopSelf();return;}
        if(!awake()||active!=null)return;
        try{
            BluetoothManager manager=getSystemService(BluetoothManager.class);
            if(manager!=null && manager.getAdapter()!=null && manager.getAdapter().isEnabled()){
                for(BluetoothDevice d:manager.getConnectedDevices(BluetoothProfile.GATT)){
                    if(d.getBondState()!=BluetoothDevice.BOND_BONDED || !"Xiaomi RC".equals(d.getName()))continue;
                    active=d.connectGatt(this,false,callback,BluetoothDevice.TRANSPORT_LE,
                        BluetoothDevice.PHY_LE_1M_MASK,main);
                    if(active==null)failed("GATT unavailable");
                    else main.postDelayed(timeout,20000);
                    return;
                }
            }
            // Only check Android's list. Never scan for or wake a disconnected remote.
            if(failures==0)Log.i(TAG,"Waiting for Xiaomi RC");
            schedule(30000);
        }catch(SecurityException e){stopSelf();}
        catch(IllegalStateException e){failed("Bluetooth unavailable");}
    }
    private final BluetoothGattCallback callback=new BluetoothGattCallback(){
        @Override public void onConnectionStateChange(BluetoothGatt g,int status,int state){
            if(g!=active)return;
            try{
                if(status!=0||state!=BluetoothProfile.STATE_CONNECTED||!g.discoverServices())
                    failed("Connection failed "+status);
            }catch(SecurityException e){stopSelf();}
        }
        @Override public void onServicesDiscovered(BluetoothGatt g,int status){
            if(g!=active)return;
            try{
                BluetoothGattService s=g.getService(BATTERY);
                BluetoothGattCharacteristic level=s==null?null:s.getCharacteristic(LEVEL);
                if(status!=0||level==null||!g.readCharacteristic(level))failed("Battery read unavailable "+status);
            }catch(SecurityException e){stopSelf();}
        }
        @Override public void onCharacteristicRead(BluetoothGatt g,BluetoothGattCharacteristic c,int status){
            result(g,c,c.getValue(),status);
        }
        @Override public void onCharacteristicRead(BluetoothGatt g,BluetoothGattCharacteristic c,byte[] value,int status){
            result(g,c,value,status);
        }
        private void result(BluetoothGatt g,BluetoothGattCharacteristic c,byte[] value,int status){
            if(g!=active||!LEVEL.equals(c.getUuid()))return;
            if(status!=0||value==null||value.length!=1||(value[0]&255)>100){
                failed("Battery read failed "+status);
                return;
            }
            Log.i(TAG,"Battery "+(value[0]&255)+"%");
            getSharedPreferences("dock",0).edit().putInt("battery",value[0]&255)
                .putLong("batteryAt",System.currentTimeMillis()).apply();
            failures=0;
            close();
            schedule(PERIOD);
        }
    };
    @Override public int onStartCommand(Intent intent,int flags,int id){
        if(!enabled(this)){stopSelf();return START_NOT_STICKY;}
        if(!registered){
            NotificationManager nm=getSystemService(NotificationManager.class);
            nm.createNotificationChannel(new NotificationChannel(KEY,"Пульт Xiaomi",NotificationManager.IMPORTANCE_LOW));
            Notification n=new Notification.Builder(this,KEY).setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
                .setContentTitle("Пульт Xiaomi").setContentText("Опрос заряда при включённом экране")
                .setOngoing(true).setShowWhen(false).build();
            try{startForeground(2717,n);}catch(SecurityException|IllegalStateException ex){
                Log.w(TAG,"Foreground service unavailable");stopSelf();return START_NOT_STICKY;
            }
            IntentFilter f=new IntentFilter(Intent.ACTION_SCREEN_OFF);
            f.addAction(Intent.ACTION_SCREEN_ON);
            registerReceiver(screen,f);
            registered=true;
            schedule(0);
        }
        return START_STICKY;
    }
    @Override public void onDestroy(){
        if(registered)unregisterReceiver(screen);
        main.removeCallbacks(tick);
        close();
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent){return null;}
}
