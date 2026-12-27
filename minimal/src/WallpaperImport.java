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
        if(Binder.getCallingUid()!=2000 || !"/photo".equals(uri.getPath())
                || !("w".equals(mode)||"wt".equals(mode)))throw new SecurityException();
        Context context=getContext();
        File target=context.getFileStreamPath("wallpaper.jpg");
        try{
            File incoming=File.createTempFile("photo",".jpg",context.getFilesDir());
            return ParcelFileDescriptor.open(incoming,ParcelFileDescriptor.MODE_WRITE_ONLY,
                new Handler(Looper.getMainLooper()),error->{
                    BitmapFactory.Options info=new BitmapFactory.Options();
                    info.inJustDecodeBounds=true;
                    BitmapFactory.decodeFile(incoming.getPath(),info);
                    if(error==null && "image/jpeg".equals(info.outMimeType)
                            && info.outWidth>=16 && info.outHeight>=9
                            && (long)info.outWidth*info.outHeight<=16000000
                            && incoming.renameTo(target))return;
                    incoming.delete();
                });
        }catch(IOException ex){throw new FileNotFoundException();}
    }
    public String getType(Uri uri){return "image/jpeg";}
    public Cursor query(Uri u,String[] p,String s,String[] a,String o){throw new UnsupportedOperationException();}
    public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
    public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
}
