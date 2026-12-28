package tv.orca.minimal;

import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.media.AudioManager;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.UUID;

/** Explicitly invoked, focusable controls. Back or thirty seconds of inactivity dismisses them. */
final class Panel {
    private static final Handler ui=new Handler(Looper.getMainLooper());
    private static View visible;
    private static String pending;
    private static TextView status;
    static boolean reply(JSONObject result){
        if(pending==null||!pending.equals(result.optString("id")))return false;
        pending=null;
        if(status!=null)status.setText(result.optString("text","Проверьте таймер"));
        return true;
    }
    private static void sleep(int minutes){
        if(status==null||pending!=null)return;
        String id=UUID.randomUUID().toString();
        try{
            if(!Bridge.out.offer(new JSONObject().put("cmd","sleep"+minutes).put("id",id))){
                status.setText("Сервер занят");return;
            }
        }catch(JSONException ignored){return;}
        pending=id;status.setText("Настраиваю таймер…");
        ui.postDelayed(()->{
            if(!id.equals(pending))return;
            Bridge.out.removeIf(x->id.equals(x.optString("id")));
            pending=null;
            if(status!=null)status.setText("Проверьте таймер с телефона");
        },15000);
    }
    private static final Runnable dismiss=()->{
        View v=visible;visible=null;status=null;
        if(v!=null&&v.isAttachedToWindow())v.getContext().getSystemService(WindowManager.class).removeView(v);
    };
    static int dp(Context c,int n){return Math.round(c.getResources().getDisplayMetrics().density*n);}
    static GradientDrawable background(int color,int radius){
        GradientDrawable bg=new GradientDrawable();bg.setColor(color);bg.setCornerRadius(radius);return bg;
    }
    static void focus(TextView v,boolean selected){
        v.setTextColor(selected?0xff132036:0xffe6eff9);
        v.setBackground(background(selected?0xffe3f2ff:0x0dffffff,dp(v.getContext(),12)));
    }
    static void timeout(){ui.removeCallbacks(dismiss);ui.postDelayed(dismiss,30000);}
    static void show(Context c){
        if(!Settings.canDrawOverlays(c)||!c.getSystemService(PowerManager.class).isInteractive())return;
        dismiss.run();
        WindowManager wm=c.getSystemService(WindowManager.class);
        LinearLayout box=new LinearLayout(c){
            @Override public boolean dispatchKeyEvent(KeyEvent event){
                timeout();
                if(event.getKeyCode()==KeyEvent.KEYCODE_BACK){
                    if(event.getAction()==KeyEvent.ACTION_UP)dismiss.run();
                    return true;
                }
                return super.dispatchKeyEvent(event);
            }
        };
        box.setOrientation(LinearLayout.VERTICAL);
        int pad=dp(c,16);
        box.setPadding(pad,pad,pad,pad);
        box.setBackground(background(0xf2142133,dp(c,20)));
        TextClock title=new TextClock(c);
        title.setFormat24Hour("'ORCA     ·     'HH:mm");title.setFormat12Hour(title.getFormat24Hour());
        title.setTextColor(0xffbbdcfa);title.setTextSize(15);title.setPadding(pad,0,0,pad);box.addView(title);
        status=new TextView(c);
        SharedPreferences p=c.getSharedPreferences("dock",0);
        long age=System.currentTimeMillis()-p.getLong("batteryAt",0);
        status.setText(age>=0&&age<900000&&p.contains("battery")&&p.getBoolean("keepRemote",false)?
            "Пульт  "+p.getInt("battery",0)+"%":"Управление ТВ");
        status.setTextColor(0xffbbdcfa);status.setPadding(pad,0,0,pad/2);box.addView(status);
        AudioManager audio=c.getSystemService(AudioManager.class);
        for(String label:new String[]{"Пауза / Продолжить","Тише","Громче","Звук вкл / выкл","Сон через 30 минут","Снять таймер","Закрыть"}){
            TextView b=new TextView(c);b.setText(label);b.setFocusable(true);b.setClickable(true);b.setTextSize(17);
            focus(b,false);b.setGravity(Gravity.CENTER_VERTICAL);b.setPadding(pad,0,pad,0);
            b.setOnFocusChangeListener((v,f)->focus(b,f));
            b.setOnClickListener(v->{
                timeout();
                if(label.equals("Закрыть")){dismiss.run();return;}
                if(label.startsWith("Сон")){sleep(30);return;}
                if(label.startsWith("Снять")){sleep(0);return;}
                if(label.startsWith("Пауза")){
                    for(int a:new int[]{KeyEvent.ACTION_DOWN,KeyEvent.ACTION_UP})
                        audio.dispatchMediaKeyEvent(new KeyEvent(a,KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE));
                }else audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,label.equals("Тише")?
                    AudioManager.ADJUST_LOWER:label.equals("Громче")?AudioManager.ADJUST_RAISE:AudioManager.ADJUST_TOGGLE_MUTE,
                    AudioManager.FLAG_SHOW_UI);
            });
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(c,49));
            lp.topMargin=dp(c,5);box.addView(b,lp);
        }
        WindowManager.LayoutParams lp=new WindowManager.LayoutParams(dp(c,285),-2,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT);
        lp.gravity=Gravity.END|Gravity.CENTER_VERTICAL;lp.x=dp(c,24);
        try{wm.addView(box,lp);visible=box;box.getChildAt(2).requestFocus();timeout();}
        catch(WindowManager.BadTokenException|SecurityException ignored){}
    }
}
