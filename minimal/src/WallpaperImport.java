package tv.orca.minimal;

import android.content.*;
import android.database.Cursor;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.*;
import java.io.*;

/** Write-only local import from an authorised Android shell. Applied on next launch. */
public final class WallpaperImport extends ContentProvider {
    @Override public boolean onCreate(){return true;}
    @Override public ParcelFileDescriptor openFile(Uri uri,String mode) throws FileNotFoundException {
        if(Binder.getCallingUid()!=2000 || !("/photo".equals(uri.getPath())||"/album".equals(uri.getPath()))
                || !("w".equals(mode)||"wt".equals(mode)))throw new SecurityException();
        Context context=getContext();

        try{
            File incoming=File.createTempFile("photo",".jpg",context.getFilesDir());
            return ParcelFileDescriptor.open(incoming,ParcelFileDescriptor.MODE_WRITE_ONLY,
                new Handler(Looper.getMainLooper()),error->{
                    if(error==null&&store(context,incoming,"/album".equals(uri.getPath())))return;
                    incoming.delete();
                });
        }catch(IOException ex){throw new FileNotFoundException();}
    }
    static boolean store(Context context,File incoming,boolean album){
        BitmapFactory.Options info=new BitmapFactory.Options();
        info.inJustDecodeBounds=true;
        BitmapFactory.decodeFile(incoming.getPath(),info);
        if(!"image/jpeg".equals(info.outMimeType)||info.outWidth<16||info.outHeight<9||
                (long)info.outWidth*info.outHeight>16000000||incoming.length()>16000000)return false;
        String name="wallpaper.jpg";
        if(album){
            String day="0000";
            try{
                android.media.ExifInterface exif=new android.media.ExifInterface(incoming.getPath());
                String date=exif.getAttribute(android.media.ExifInterface.TAG_DATETIME_ORIGINAL);
                if(date!=null&&date.matches("[0-9]{4}:[0-9]{2}:[0-9]{2} .*"))
                    day=date.substring(5,7)+date.substring(8,10);
            }catch(IOException ignored){}
            name="album-"+day+"-"+java.util.UUID.randomUUID()+".jpg";
        }
        return incoming.renameTo(context.getFileStreamPath(name));
    }
    public String getType(Uri uri){return "image/jpeg";}
    public Cursor query(Uri u,String[] p,String s,String[] a,String o){throw new UnsupportedOperationException();}
    public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
    public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
}
