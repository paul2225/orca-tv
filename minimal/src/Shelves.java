package tv.orca.minimal;

import android.graphics.*;
import android.os.SystemClock;
import android.util.Base64;
import android.view.*;
import org.json.*;
import java.util.*;

/** A read-only preview. Home retains real focus so leaving the shelf restores the tile. */
final class Shelves extends View {
    static final class Card {
        final String title,cmd;
        final int progress;
        Bitmap image;
        Card(JSONObject m,String server){
            title=m.optString("title");
            cmd=(m.optBoolean("resume")?"resume:":"plex:"+server+":")+m.optString("key");
            progress=m.optInt("progress");
            try{
                byte[] b=Base64.decode(m.optString("picture"),Base64.DEFAULT);
                if(b.length>0){
                    BitmapFactory.Options opts=new BitmapFactory.Options();
                    opts.inJustDecodeBounds=true;
                    BitmapFactory.decodeByteArray(b,0,b.length,opts);
                    if(opts.outWidth>0&&opts.outHeight>0&&opts.outWidth<=720&&opts.outHeight<=720)
                        image=BitmapFactory.decodeByteArray(b,0,b.length);
                }
            }catch(IllegalArgumentException ignored){}
        }
    }
    static final class Row {
        final String title;
        final List<Card> cards=new ArrayList<>();
        int first;
        Row(JSONObject group,String server){
            title=group.optString("label");
            JSONArray list=group.optJSONArray("items");
            for(int i=0;list!=null&&i<Math.min(10,list.length());i++){
                JSONObject m=list.optJSONObject(i);
                if(m!=null&&m.optString("key").matches("[0-9]+"))cards.add(new Card(m,server));
            }
        }
    }
    static List<Row> decode(JSONObject data){
        List<Row> result=new ArrayList<>();
        String server=data.optString("server");
        if(!server.matches("[a-zA-Z0-9-]+"))return result;
        JSONArray groups=data.optJSONArray("shelves");
        for(int i=0;groups!=null&&i<Math.min(2,groups.length());i++){
            JSONObject group=groups.optJSONObject(i);
            if(group==null)continue;
            Row row=new Row(group,server);
            if(!row.cards.isEmpty())result.add(row);
        }
        return result;
    }
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final Path clip=new Path();
    private List<Row> rows=Collections.emptyList();
    private long expires;
    private int row=-1,col;
    Shelves(Home h){super(h);setVisibility(GONE);}
    boolean cached(){return !rows.isEmpty()&&SystemClock.elapsedRealtime()<expires;}
    void accept(List<Row> result){
        rows=result;expires=SystemClock.elapsedRealtime()+60000;
    }
    void showRows(boolean motion){
        if(rows.isEmpty()||getVisibility()==VISIBLE)return;
        for(Row r:rows)r.first=0;
        setVisibility(VISIBLE);
        setTranslationY(motion?14:0);setAlpha(motion?0:1);
        if(motion)animate().alpha(1).translationY(0).setDuration(180).start();
        invalidate();
    }
    void hideRows(){animate().cancel();setVisibility(GONE);row=-1;}
    boolean active(){return row>=0;}
    Card current(){return rows.get(row).cards.get(col);}
    boolean enter(){
        if(getVisibility()!=VISIBLE)return false;
        row=col=0;rows.get(0).first=0;invalidate();return true;
    }
    void leave(){row=-1;invalidate();}
    void move(int dx,int dy){
        row+=dy;
        if(row<0||row>=rows.size()){leave();return;}
        Row r=rows.get(row);
        col=Math.max(0,Math.min(col+dx,r.cards.size()-1));
        r.first=Math.max(0,Math.min(col,Math.max(r.first,col-4)));
        invalidate();
    }
    @Override protected void onDraw(Canvas c){
        c.save();c.scale(getWidth()/720f,getHeight()/448f);
        p.setStyle(Paint.Style.FILL);p.setColor(0xe510151f);
        c.drawRoundRect(0,0,720,rows.size()*214+20,28,28,p);
        for(int i=0;i<rows.size();i++){
            Row r=rows.get(i);
            int y=54+i*214;
            p.setTypeface(Typeface.DEFAULT_BOLD);p.setColor(Color.WHITE);p.setTextSize(22);
            c.drawText(r.title,24,y-17,p);
            p.setTextSize(17);p.setColor(0xffc7cfdf);
            c.drawText((i==row?col+1:r.first+1)+" / "+r.cards.size(),635,y-17,p);
            for(int j=r.first;j<Math.min(r.first+5,r.cards.size());j++){
                Card card=r.cards.get(j);
                int x=24+(j-r.first)*137;
                RectF rect=new RectF(x,y,x+122,y+156);
                clip.reset();clip.addRoundRect(rect,12,12,Path.Direction.CW);
                c.save();c.clipPath(clip);
                p.setColor(0xff333e51);c.drawRect(rect,p);
                p.setColor(Color.WHITE);
                if(card.image!=null){
                    float ratio=Math.max(rect.width()/card.image.getWidth(),rect.height()/card.image.getHeight());
                    float w=ratio*card.image.getWidth()/2,h=ratio*card.image.getHeight()/2;
                    c.drawBitmap(card.image,null,new RectF(rect.centerX()-w,rect.centerY()-h,
                            rect.centerX()+w,rect.centerY()+h),p);
                }else c.drawText(card.title,x+6,y+80,p);
                if(card.progress>0){
                    p.setColor(0xcd11151f);c.drawRect(x,y+146,x+122,y+156,p);
                    p.setColor(0xffffb633);c.drawRect(x,y+146,x+1.22f*card.progress,y+156,p);
                }
                c.restore();
                if(i==row&&j==col){
                    p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(4);p.setColor(Color.WHITE);
                    rect.inset(-4,-4);c.drawRoundRect(rect,16,16,p);p.setStyle(Paint.Style.FILL);
                }
            }
        }
        c.restore();
    }
}
