package tv.orca.minimal;

import android.content.Context;
import android.graphics.*;
import android.view.View;

final class Shortcut extends View {
    private final int index;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    Shortcut(Context context,int index){
        super(context);
        this.index=index;
        setFocusable(true);
        setContentDescription(new String[]{"Все приложения","Входы HDMI","Настройки"}[index]);
    }
    @Override protected void onDraw(Canvas c){
        c.save();
        c.scale(getWidth()/64f,getHeight()/64f);
        p.setColor(isFocused()?Color.WHITE:0x850d111a);
        p.setStyle(Paint.Style.FILL);
        c.drawCircle(32,32,31,p);
        p.setColor(isFocused()?0xff101621:Color.WHITE);
        if(index==0){
            for(int x=17;x<45;x+=17)for(int y=17;y<45;y+=17)
                c.drawRoundRect(x,y,x+13,y+13,3,3,p);
        }else if(index==1){
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(3);
            p.setStrokeJoin(Paint.Join.ROUND);
            Path path=new Path();
            path.moveTo(14,22);path.lineTo(50,22);path.lineTo(50,33);
            path.lineTo(43,42);path.lineTo(21,42);path.lineTo(14,33);path.close();
            c.drawPath(path,p);
            c.drawLine(21,30,43,30,p);
        }else{
            for(int i=0;i<8;i++){
                c.drawRoundRect(29,14,35,21,1,1,p);
                c.rotate(45,32,32);
            }
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(8);
            c.drawCircle(32,32,10,p);
        }
        c.restore();
    }
}
