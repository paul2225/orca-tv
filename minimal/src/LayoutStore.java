package tv.orca.minimal;

import android.content.*;
import android.content.pm.PackageManager;
import android.provider.Settings;
import java.util.*;
import org.json.*;

final class LayoutStore {
    private static final String FLAGS="logo|motion|contrast|night|hints|history|shuffle|privateOnly|video";
    private static boolean allowed(String key,Object value){
        if(key.matches(FLAGS))return value instanceof Boolean;
        if(key.matches("dim|rotation|idle"))return value instanceof Integer&&(Integer)value>=0&&(Integer)value<=150;
        if(!(value instanceof String))return false;
        String s=(String)value;
        if(key.equals("slot3"))return s.length()<512;
        if(key.startsWith("name:"))return s.length()<=100;
        if(!key.equals("pins")||s.length()>16000)return false;
        if(s.isEmpty())return true;
        Set<String> seen=new HashSet<>();
        for(String pin:s.split(",",-1)){
            if(!seen.add(pin)||!pin.matches("[a-zA-Z0-9_.]+|@(xbox|plex|home|downloads|monet|diag|album|find|quick)|@(game|hdmi):[^,]+"))return false;
        }
        return true;
    }
    static JSONObject snapshot(Context context,boolean catalog)throws Exception{
        SharedPreferences p=context.getSharedPreferences("dock",0);
        Map<String,?> all=p.getAll();
        JSONObject settings=new JSONObject(),labels=new JSONObject();
        for(String key:new TreeSet<>(all.keySet()))
            if(allowed(key,all.get(key)))settings.put(key,all.get(key));
        PackageManager pm=context.getPackageManager();
        for(String pin:settings.optString("pins").split(",")){
            String title=settings.optString("name:"+pin);
            if(title.isEmpty())title=Home.pinTitle(pin);
            if(title.isEmpty())try{title=pm.getApplicationLabel(pm.getApplicationInfo(pin,0)).toString();}
            catch(PackageManager.NameNotFoundException ignored){title=pin;}
            labels.put(pin,title);
        }
        long age=System.currentTimeMillis()-p.getLong("batteryAt",0);
        JSONObject result=new JSONObject().put("version",1).put("settings",settings).put("labels",labels)
            .put("revision",settings.toString()).put("overlay",Settings.canDrawOverlays(context))
            .put("battery",age>=0&&age<900000&&p.getBoolean("keepRemote",false)?p.getInt("battery",-1):-1);
        result.put("provision",LocalApi.receipt);
        if(catalog)result.put("available",new JSONObject(Home.catalog(context)));
        return result;
    }
    static void apply(Context context,JSONObject data){
        try{
            if(data.optBoolean("panel")){Panel.show(context);return;}
            if(data.has("schedule")){
                context.getSharedPreferences("runtime",0).edit().putString("schedule",data.getString("schedule")).apply();
                return;
            }
            JSONObject old=snapshot(context,false);
            if(!old.getString("revision").equals(data.getString("before")))return;
            JSONObject settings=data.getJSONObject("settings");
            if(!settings.has("pins"))return;
            SharedPreferences.Editor editor=context.getSharedPreferences("dock",0).edit();
            for(Iterator<String> it=old.getJSONObject("settings").keys();it.hasNext();)editor.remove(it.next());
            for(Iterator<String> it=settings.keys();it.hasNext();){
                String k=it.next();Object v=settings.get(k);
                if(!allowed(k,v))return;
                if(v instanceof String)editor.putString(k,(String)v);
                if(v instanceof Integer)editor.putInt(k,(Integer)v);
                if(v instanceof Boolean)editor.putBoolean(k,(Boolean)v);
            }
            editor.putLong("layoutChange",android.os.SystemClock.elapsedRealtime()).apply();
        }catch(Exception ignored){}
    }
}
