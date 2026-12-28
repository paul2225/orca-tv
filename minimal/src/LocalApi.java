package tv.orca.minimal;

import android.content.*;
import android.os.*;
import android.util.Base64;
import org.json.*;
import java.util.concurrent.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import javax.net.ssl.*;
import java.security.KeyStore;
import java.security.cert.*;
import java.io.*;

/** Only idempotent reads may fall back to the paired shell transport. */
final class LocalApi {
    static final ExecutorService worker=Executors.newFixedThreadPool(2);
    static volatile String receipt="";
    static void setup(Context c,JSONObject data)throws Exception{
        String origin=data.getString("origin");
        if(!origin.matches("https://192[.]168[.][0-9]{1,3}[.][0-9]{1,3}:3443"))return;
        if(c.getSharedPreferences("localApi",0).edit().putString("origin",origin)
            .putString("access",data.getString("access")).putString("cert",data.getString("cert"))
            .commit())receipt=data.getString("provision");
    }
    static void send(Context c,JSONObject request,java.util.function.BooleanSupplier valid){
        String cmd=request.optString("cmd");
        SharedPreferences cfg=c.getSharedPreferences("localApi",0);
        if(!cmd.matches("shelves|lookup|new|continue|series|picks|plex|peek|find|season|downloads|read:[a-f0-9]{28}")||!cfg.contains("access")){
            Bridge.out.offer(request);return;
        }
        worker.execute(()->{
            JSONObject response=null;
            HttpsURLConnection http=null;
            try{
                X509Certificate cert=(X509Certificate)CertificateFactory.getInstance("X.509")
                    .generateCertificate(new ByteArrayInputStream(Base64.decode(cfg.getString("cert",""),Base64.DEFAULT)));
                cert.checkValidity();
                KeyStore store=KeyStore.getInstance(KeyStore.getDefaultType());
                store.load(null,null);store.setCertificateEntry("home",cert);
                TrustManagerFactory tm=TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
                tm.init(store);
                SSLContext ssl=SSLContext.getInstance("TLS");ssl.init(null,tm.getTrustManagers(),null);
                String origin=cfg.getString("origin","");
                http=(HttpsURLConnection)new URL(origin+"/remote/tv").openConnection();
                http.setSSLSocketFactory(ssl.getSocketFactory());
                http.setInstanceFollowRedirects(false);
                http.setConnectTimeout(1600);http.setReadTimeout(cmd.equals("shelves")?6500:9000);
                http.setRequestMethod("POST");http.setDoOutput(true);
                http.setRequestProperty("Content-Type","application/json");
                http.setRequestProperty("Origin",origin);
                byte[] raw=new JSONObject(request.toString()).put("access",cfg.getString("access",""))
                    .toString().getBytes(StandardCharsets.UTF_8);
                try(OutputStream out=http.getOutputStream()){out.write(raw);}
                try(InputStream in=http.getInputStream();ByteArrayOutputStream data=new ByteArrayOutputStream()){
                    byte[] buf=new byte[32768];int n;
                    while((n=in.read(buf))!=-1){
                        if(data.size()+n>4000000)throw new IOException();
                        data.write(buf,0,n);
                    }
                    response=new JSONObject(data.toString("UTF-8")).put("id",request.getString("id"));
                }
            }catch(Exception ignored){}finally{if(http!=null)http.disconnect();}
            JSONObject result=response;
            new Handler(Looper.getMainLooper()).post(()->{
                if(!valid.getAsBoolean())return;
                if(result==null)Bridge.out.offer(request);
                else if(Bridge.receive!=null)Bridge.receive.accept(result);
            });
        });
    }
}
