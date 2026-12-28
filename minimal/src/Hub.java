package tv.orca.minimal;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.speech.RecognizerIntent;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.*;
import java.util.concurrent.*;

/** Server pages are inert data. Only local branches below can invoke an Android intent. */
final class Hub {
    private final Home home;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ExecutorService decode=Executors.newSingleThreadExecutor();
    private String pending;
    private Dialog dialog;
    private final ArrayDeque<String> back=new ArrayDeque<>();
    private String parent="";
    private static final String PLEX="com.plexapp.android";
    static final int SPEECH=184;
    Hub(Home h){home=h;}
    private void cancel(){
        if(pending!=null)Bridge.out.removeIf(x->pending.equals(x.optString("id")));
        pending=null;Bridge.receive=null;
        ui.removeCallbacksAndMessages(null);
        if(dialog!=null)dialog.dismiss();
        dialog=null;
    }
    void stop(){cancel();back.clear();parent="";}
    void destroy(){stop();decode.shutdownNow();}
    void speech(String value){input("Monet","Проверьте распознанный текст","question",value);}
    private void input(String title,String hint,String cmd,String value){
        cancel();
        EditText text=new EditText(home);
        text.setSingleLine();text.setHint(hint);text.setText(value);
        text.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(240)});
        dialog=new AlertDialog.Builder(home).setTitle(title).setMessage(hint).setView(text)
                .setPositiveButton("Отправить",(d,i)->{
                    String s=text.getText().toString().trim();
                    if(!s.isEmpty())request(cmd,s);
                }).setNegativeButton("Отмена",null).show();
        text.requestFocus();
    }
    private void voice(){
        try{
            home.startActivityForResult(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE,"ru-RU")
                .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,true),SPEECH);
        }catch(ActivityNotFoundException|SecurityException ex){
            input("Monet","Распознавание речи недоступно","question","");
        }
    }
    void peek(java.util.function.Consumer<List<Shelves.Row>> ready){
        if(pending!=null||(dialog!=null&&dialog.isShowing()))return;
        String id=UUID.randomUUID().toString();
        pending=id;
        Bridge.receive=reply->{
            if(id.equals(pending)&&id.equals(reply.optString("id"))){
                decode.execute(()->{
                    List<Shelves.Row> rows=Shelves.decode(reply);
                    ui.post(()->{
                        if(!id.equals(pending)||home.isDestroyed())return;
                        cancel();ready.accept(rows);
                    });
                });
            }
        };
        try{
            LocalApi.send(home,new JSONObject().put("cmd","shelves").put("id",id),()->id.equals(pending));
            ui.postDelayed(()->{if(id.equals(pending))cancel();},12000);
        }catch(JSONException ex){cancel();}
    }
    void open(String cmd){stop();go(cmd);}
    private void go(String cmd){
        cancel();
        if(cmd.equals("close"))return;
        if(cmd.equals("wifi")){
            Intent wifi=home.getPackageManager().getLeanbackLaunchIntentForPackage("local.monet.tvscan");
            if(wifi!=null)home.open(wifi);else home.notice("Monet Wi-Fi не установлен");
            return;
        }
        if(cmd.equals("voice")){voice();return;}
        if(cmd.equals("launch")||cmd.startsWith("plex:")){
            if(cmd.matches("plex:[A-Za-z0-9-]+:[0-9]+")){
                String[] parts=cmd.split(":");
                // The current Plex client expects the entire metadata path as one segment.
                Uri uri=Uri.parse("plex://libraries").buildUpon().appendPath(parts[1])
                        .appendPath("unmatched").appendPath("/library/metadata/"+parts[2]).build();
                try{
                    home.startActivity(new Intent(Intent.ACTION_VIEW,uri).setPackage(PLEX));
                    return;
                }catch(ActivityNotFoundException|SecurityException ignored){}
            }
            Intent i=home.getPackageManager().getLeanbackLaunchIntentForPackage(PLEX);
            if(i!=null)home.open(i);else home.notice("Plex недоступен. Вернуть свет можно в разделе «Дом».");
            return;
        }
        if(cmd.matches("home|plex|monet|downloads|lights|climate|new|series|continue|picks|diag")){
            if(!parent.isEmpty()&&!parent.equals(cmd)){
                if(back.size()>6)back.removeLast();
                back.push(parent);
            }
            parent=cmd;
        }
        request(cmd,"");
    }
    private void request(String cmd,String text){
        cancel();
        String id=UUID.randomUUID().toString();
        pending=id;
        dialog=new AlertDialog.Builder(home).setTitle("Orca TV")
                .setMessage("Запрос на домашний сервер…")
                .setNegativeButton("Закрыть",(d,i)->cancel()).setOnCancelListener(d->cancel()).show();
        Bridge.receive=reply->{
            if(!id.equals(reply.optString("id"))||!id.equals(pending))return;
            decode.execute(()->{
                Bitmap art=null;
                try{
                    String encoded=reply.optString("picture");
                    if(!encoded.isEmpty()){
                        byte[] bytes=android.util.Base64.decode(encoded,android.util.Base64.DEFAULT);
                        BitmapFactory.Options opts=new BitmapFactory.Options();
                        opts.inJustDecodeBounds=true;
                        BitmapFactory.decodeByteArray(bytes,0,bytes.length,opts);
                        opts.inSampleSize=1;opts.inJustDecodeBounds=false;
                        while(Math.max(opts.outWidth,opts.outHeight)/opts.inSampleSize>1400)opts.inSampleSize*=2;
                        art=BitmapFactory.decodeByteArray(bytes,0,bytes.length,opts);
                    }
                }catch(IllegalArgumentException ignored){}
                Bitmap image=art;
                ui.post(()->{
                    if(id.equals(pending)&&!home.isDestroyed()){
                        cancel();
                        if(reply.optBoolean("launch"))go("launch");
                        else if(reply.has("field"))input(reply.optString("title"),reply.optString("text"),reply.optString("field"),reply.optString("value"));
                        else render(reply,image);
                    }
                });
            });
        };
        try{
            Bridge.out.clear();
            LocalApi.send(home,new JSONObject().put("cmd",cmd).put("text",text).put("id",id),()->id.equals(pending));
        }catch(JSONException ex){cancel();return;}
        ui.postDelayed(()->{
            if(id.equals(pending)){
                cancel();home.notice("Нет ответа сервера. Уже принятая команда могла выполниться.");
            }
        },cmd.matches("film|search|question|[0-9a-f]{28}")?115000:35000);
    }
    private TextView label(String value,int sp){
        TextView t=new TextView(home);t.setText(value);t.setTextColor(Color.WHITE);
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,home.px(sp));return t;
    }
    private void render(JSONObject data,Bitmap art){
        Dialog d=new Dialog(home,android.R.style.Theme_Material_Dialog_NoActionBar);
        dialog=d;
        LinearLayout row=new LinearLayout(home);
        int pad=home.px(32);
        row.setPadding(pad,pad,pad,pad);
        GradientDrawable bg=new GradientDrawable();bg.setColor(0xf5142133);bg.setCornerRadius(pad);
        row.setBackground(bg);
        if(art!=null){
            ImageView image=new ImageView(home);image.setImageBitmap(art);
            image.setAdjustViewBounds(true);image.setPadding(0,0,pad,0);
            row.addView(image,new LinearLayout.LayoutParams(home.px(590),-1));
        }
        ScrollView scroll=new ScrollView(home);
        LinearLayout body=new LinearLayout(home);body.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(body);row.addView(scroll,new LinearLayout.LayoutParams(0,-1,1));
        TextView title=label(data.optString("title"),34);
        title.setTypeface(Typeface.DEFAULT_BOLD);body.addView(title);
        TextView description=label(data.optString("text"),23);
        description.setPadding(0,home.px(14),0,home.px(18));body.addView(description);
        int progress=data.optInt("progress",-1);
        if(progress>=0){
            ProgressBar bar=new ProgressBar(home,null,android.R.attr.progressBarStyleHorizontal);
            bar.setProgress(progress);body.addView(bar,-1,home.px(22));
        }
        JSONArray rows=data.optJSONArray("rows");
        int count=rows==null?0:rows.length();
        boolean grid=data.optBoolean("grid")&&count>0;
        GridLayout cards=new GridLayout(home);
        cards.setColumnCount(3);
        if(grid)body.addView(cards,-1,-2);
        View initial=null;
        for(int i=0;i<=count;i++){
            JSONObject entry=i<count?rows.optJSONObject(i):null;
            String cmd=entry!=null?entry.optString("cmd"):"close";
            TextView button=label(entry!=null?entry.optString("label"):"Закрыть",24);
            boolean card=grid&&entry!=null;
            if(card){
                String hint=entry.optString("hint");
                button.setText(entry.optString("label")+(hint.isEmpty()?"":"\n"+hint));
                if(cmd.matches("lights|cinema|restore|climate|camera|calendar|weather")){
                    Glyph glyph=new Glyph(cmd);
                    glyph.setBounds(0,0,home.px(36),home.px(36));
                    button.setCompoundDrawables(glyph,null,null,null);
                    button.setCompoundDrawablePadding(home.px(14));
                }
                button.setGravity(Gravity.CENTER_VERTICAL);
                button.setMaxLines(3);
                button.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,home.px(22));
            }
            if(initial==null)initial=button;
            button.setFocusable(true);button.setClickable(true);
            button.setPadding(pad/2,pad/2,pad/2,pad/2);
            int tint=new int[]{0xff413527,0xff29384c,0xff243f3d}[i%3];
            button.setOnFocusChangeListener((v,f)->{
                GradientDrawable shape=new GradientDrawable();
                shape.setColor(f?0xffe3f2ff:card?tint:0x0dffffff);shape.setCornerRadius(pad*.6f);
                v.setBackground(shape);button.setTextColor(f?0xff131924:Color.WHITE);
                if(button.getCompoundDrawables()[0]!=null)
                    button.getCompoundDrawables()[0].setTint(f?0xff131924:0xffe6edf9);
            });
            button.getOnFocusChangeListener().onFocusChange(button,false);
            button.setOnClickListener(v->go(cmd));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=home.px(7);
            if(card){
                GridLayout.LayoutParams cell=new GridLayout.LayoutParams();
                cell.width=home.px(321);cell.height=home.px(110);
                cell.setMargins(0,0,home.px(12),home.px(12));
                cards.addView(button,cell);
            }else body.addView(button,lp);
        }
        d.setContentView(row);
        d.setOnCancelListener(x->{
            if(!back.isEmpty()){parent=back.pop();go(parent);}
            else stop();
        });
        d.show();
        Window w=d.getWindow();
        w.setBackgroundDrawableResource(android.R.color.transparent);
        w.setLayout(home.px(grid?1100:art==null?790:1380),home.px(740));
        w.setDimAmount(.5f);
        initial.requestFocus();
    }
}
