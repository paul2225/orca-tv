package tv.orca.minimal;

import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Monochrome service icons shared by the dock and the home controls. */
final class Glyph extends Drawable {
    private final String key;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    Glyph(String key){
        this.key=key;
        p.setColor(Color.WHITE);p.setStrokeWidth(2.6f);p.setStyle(Paint.Style.STROKE);
        p.setStrokeJoin(Paint.Join.ROUND);p.setStrokeCap(Paint.Cap.ROUND);
    }
    @Override public void setTint(int color){p.setColor(color);invalidateSelf();}
    public void setAlpha(int a){p.setAlpha(a);}
    public void setColorFilter(ColorFilter f){p.setColorFilter(f);}
    public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    public void draw(Canvas c){
        Rect b=getBounds();c.save();c.translate(b.left,b.top);c.scale(b.width()/40f,b.height()/40f);
        Path path=new Path();
        switch(key){
            case "find":
                c.drawCircle(17,17,11,p);c.drawLine(25,25,35,35,p);break;
            case "quick":
                for(int i=0;i<3;i++){
                    int y=9+11*i,x=i==1?25:14;
                    c.drawLine(5,y,x-4,y,p);c.drawCircle(x,y,4,p);c.drawLine(x+4,y,35,y,p);
                }break;
            case "home":
                path.moveTo(3,18);path.lineTo(20,4);path.lineTo(37,18);
                path.moveTo(7,16);path.lineTo(7,35);path.lineTo(16,35);path.lineTo(16,24);
                path.lineTo(24,24);path.lineTo(24,35);path.lineTo(33,35);path.lineTo(33,16);break;
            case "lights":
                path.moveTo(15,27);path.cubicTo(15,23,9,23,9,15);
                path.cubicTo(9,0,31,0,31,15);path.cubicTo(31,23,25,23,25,27);path.close();
                c.drawLine(16,31,24,31,p);c.drawLine(18,35,22,35,p);break;
            case "climate":
                for(int i=0;i<6;i++){
                    c.drawLine(20,20,20,3,p);c.drawLine(20,10,15,6,p);c.drawLine(20,10,25,6,p);c.rotate(60,20,20);
                }break;
            case "restore":
                c.drawArc(6,6,34,34,-140,285,false,p);
                path.moveTo(9,5);path.lineTo(9,14);path.lineTo(18,14);break;
            case "camera":case "album":
                c.drawRoundRect(3,9,37,33,5,5,p);c.drawCircle(20,21,7,p);c.drawLine(15,5,25,5,p);break;
            case "calendar":
                c.drawRoundRect(5,8,35,35,4,4,p);c.drawLine(5,16,35,16,p);
                c.drawLine(12,4,12,11,p);c.drawLine(28,4,28,11,p);break;
            case "weather":
                c.drawCircle(20,20,8,p);
                for(int i=0;i<8;i++){c.drawLine(20,3,20,7,p);c.rotate(45,20,20);}break;
            case "downloads":
                path.moveTo(10,18);path.lineTo(20,28);path.lineTo(30,18);c.drawLine(20,5,20,28,p);c.drawLine(6,34,34,34,p);break;
            case "diag":
                path.moveTo(3,21);path.lineTo(11,21);path.lineTo(16,6);path.lineTo(23,34);
                path.lineTo(28,21);path.lineTo(37,21);break;
            case "monet":
                path.moveTo(20,2);for(int i=0;i<4;i++){path.quadTo(20,20,38,20);path.transform(turn());}break;
            default:
                path.moveTo(12,5);path.lineTo(34,20);path.lineTo(12,35);path.close();
        }
        c.drawPath(path,p);c.restore();
    }
    private static Matrix turn(){Matrix m=new Matrix();m.setRotate(-90,20,20);return m;}
}
