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
        boolean video=uri.getPath().matches("/video/[0-9a-f]{64}");
        boolean pool=uri.getPath().matches("/pool/([0-9]|1[01])/[0-9a-f]{64}");
        if(Binder.getCallingUid()!=2000 || !(video||pool||"/photo".equals(uri.getPath())||"/album".equals(uri.getPath()))
                || !("w".equals(mode)||"wt".equals(mode)))throw new SecurityException();
        Context context=getContext();

        try{
            File incoming=File.createTempFile("photo",video?".mp4":".jpg",context.getFilesDir());
            return ParcelFileDescriptor.open(incoming,ParcelFileDescriptor.MODE_WRITE_ONLY,
                new Handler(Looper.getMainLooper()),error->{
                    if(video){
                        new Thread(()->{
                            if(error!=null||!Aerial.install(context,incoming,uri.getLastPathSegment()))incoming.delete();
                        }).start();
                        return;
                    }
                    if(error==null&&pool){
                        new Thread(()->{
                            if(!cache(context,incoming,uri))incoming.delete();
                        }).start();
                        return;
                    }
                    if(error==null&&store(context,incoming,"/album".equals(uri.getPath())))return;
                    incoming.delete();
                });
        }catch(IOException ex){throw new FileNotFoundException();}
    }
    private static boolean cache(Context context,File file,Uri uri){
        if(!valid(file))return false;
        String hash=uri.getLastPathSegment();
        String key="pool-"+uri.getPathSegments().get(1)+".jpg";
        try(FileInputStream in=new FileInputStream(file)){
            java.security.MessageDigest md=java.security.MessageDigest.getInstance("SHA-256");
            byte[] buf=new byte[32768];int n;
            while((n=in.read(buf))!=-1)md.update(buf,0,n);
            if(!hash.equals(String.format(java.util.Locale.ROOT,"%064x",new java.math.BigInteger(1,md.digest()))))return false;
            if(!file.renameTo(context.getFileStreamPath(key)))return false;
            context.getSharedPreferences("dock",0).edit().putString(key,hash).apply();
            return true;
        }catch(Exception ex){return false;}
    }
    private static boolean valid(File incoming){
        BitmapFactory.Options info=new BitmapFactory.Options();
        info.inJustDecodeBounds=true;
        BitmapFactory.decodeFile(incoming.getPath(),info);
        if(!"image/jpeg".equals(info.outMimeType)||info.outWidth<16||info.outHeight<9||
                (long)info.outWidth*info.outHeight>16000000||incoming.length()>16000000)return false;
        return true;
    }
    static boolean store(Context context,File incoming,boolean album){
        if(!valid(incoming))return false;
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
