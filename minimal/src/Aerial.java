package tv.orca.minimal;

import android.content.Context;
import android.media.MediaMetadataRetriever;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.VideoView;
import java.io.*;
import java.security.MessageDigest;
import java.util.Locale;

final class Aerial {
    static final String FILE="aerial.mp4";
    private VideoView video;

    static boolean install(Context c,File incoming,String digest){
        if(incoming.length()<1024||incoming.length()>400000000)return false;
        MediaMetadataRetriever probe=new MediaMetadataRetriever();
        try(FileInputStream in=new FileInputStream(incoming)){
            MessageDigest md=MessageDigest.getInstance("SHA-256");
            byte[] buf=new byte[65536];int n;
            while((n=in.read(buf))!=-1)md.update(buf,0,n);
            if(!digest.equals(String.format(Locale.ROOT,"%064x",new java.math.BigInteger(1,md.digest()))))return false;
            probe.setDataSource(incoming.getPath());
            if(!"yes".equals(probe.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO))
                ||"yes".equals(probe.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO))
                ||!"video/mp4".equals(probe.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)))return false;
            int width=Integer.parseInt(probe.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
            int height=Integer.parseInt(probe.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
            if(width>3840||height>2160||width<320||height<180)return false;
            if(!incoming.renameTo(c.getFileStreamPath(FILE)))return false;
            c.getSharedPreferences("dock",0).edit().putString("aerialHash",digest).apply();
            android.util.Log.i("OrcaAerial","Ready "+width+"x"+height);
            return true;
        }catch(Exception e){return false;}
        finally{try{probe.release();}catch(Exception ignored){}}
    }
    void start(FrameLayout root){
        stop();
        File file=root.getContext().getFileStreamPath(FILE);
        if(!file.isFile())return;
        VideoView v=new VideoView(root.getContext());
        video=v;
        v.setAudioFocusRequest(android.media.AudioManager.AUDIOFOCUS_NONE);
        v.setFocusable(false);
        v.setOnErrorListener((mp,what,extra)->{if(video==v)stop();return true;});
        v.setOnPreparedListener(mp->{
            if(video!=v)return;
            mp.setLooping(true);
            mp.setVolume(0,0);
            v.start();
            android.util.Log.i("OrcaAerial","Playing "+mp.getVideoWidth()+"x"+mp.getVideoHeight());
        });
        root.addView(v,1,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
        v.setVideoPath(file.getPath());
    }
    void stop(){
        VideoView v=video;
        video=null;
        if(v!=null){
            v.stopPlayback();
            if(v.getParent()!=null)((ViewGroup)v.getParent()).removeView(v);
        }
    }
}
