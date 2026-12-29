package dev.eric.bookmarks;

import android.webkit.CookieManager;
import java.io.*;
import java.net.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

final class Remote implements Engine.Client {
    static final String ORIGIN="https://www.pixiv.net";
    final String agent;
    // Each host keeps its own interval. Metadata and original image requests may overlap.
    private static final class Gate {
        private long last=-1500;
        synchronized void waitTurn() throws InterruptedException {
            Engine.active();
            long delay=last+1500-android.os.SystemClock.elapsedRealtime();
            if(delay>0)Thread.sleep(delay);
            Engine.active();
            last=android.os.SystemClock.elapsedRealtime();
        }
    }
    private final Gate apiGate=new Gate(),imageGate=new Gate();
    private final boolean dual;
    Remote(String agent,boolean dual){this.agent=agent;this.dual=dual;}
    Remote(String agent){this(agent,false);}
    private HttpsURLConnection open(String url,boolean api) throws Exception {
        Engine.active();
        (api || !dual ? apiGate:imageGate).waitTurn();
        HttpsURLConnection c=(HttpsURLConnection)new URI(url).toURL().openConnection();
        c.setInstanceFollowRedirects(false);
        c.setUseCaches(false);
        c.setConnectTimeout(15000); c.setReadTimeout(30000);
        c.setRequestProperty("User-Agent",agent);
        c.setRequestProperty("Referer",ORIGIN+"/");
        c.setRequestProperty("Accept-Encoding","identity");
        if(api){
            c.setRequestProperty("Accept","application/json");
            String cookies=CookieManager.getInstance().getCookie(ORIGIN+"/");
            if(cookies==null || cookies.isEmpty()) throw new Engine.Notice(Lang.t("先に pixiv にログインしてください。","Sign in to pixiv first."));
            c.setRequestProperty("Cookie",cookies);
        }
        return c;
    }
    static void check(HttpsURLConnection c,boolean oneWork) throws Exception{
        int status=c.getResponseCode();
        if(status==200)return;
        if(status==404 && oneWork) throw new Engine.Missing();
        if(status==429) throw new Engine.Notice(Lang.t("アクセス制限のため停止しました。時間をおいてください。","Rate limit reached. Please wait before trying again."));
        if(status==401 || status==403 || (status>=300 && status<400))
            throw new Engine.Notice(Lang.t("アクセスできません（HTTP ","Access denied (HTTP ")+status+Lang.t("）。ログイン状態や閲覧権限を確認してください。","). Check login and viewing permissions."));
        throw new Engine.Notice(Lang.t("通信エラー（HTTP ","Network error (HTTP ")+status+"）");
    }
    public Object get(String path) throws Exception {
        if(!path.startsWith("/ajax/"))throw new Engine.Notice(Lang.t("無効なリクエストです。","Invalid request."));
        HttpsURLConnection c=open(ORIGIN+path,true);
        try {
            boolean one=path.startsWith("/ajax/illust/");
            check(c,one);
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            try(InputStream in=c.getInputStream()){
                byte[] b=new byte[16384]; int n;
                while((n=in.read(b))!=-1){
                    Engine.active();
                    if(out.size()+n>8388608) throw new Engine.Notice(Lang.t("応答が大きすぎます。","Response too large."));
                    out.write(b,0,n);
                }
            }
            JSONObject root=new JSONObject(out.toString("UTF-8"));
            if(root.optBoolean("error") || root.isNull("body")){
                if(one) throw new Engine.Missing();
                throw new Engine.Notice(Lang.t("一覧を取得できません。ユーザーIDとログイン状態を確認してください。","Cannot retrieve bookmarks. Check your user ID and sign-in status."));
            }
            return root.get("body");
        } finally {c.disconnect();}
    }
    public void image(String url,OutputStream sink) throws Exception {
        Engine.ext(url);
        HttpsURLConnection c=open(url,false);
        try {
            check(c,false);
            long len=c.getContentLengthLong();
            String mime=c.getContentType();
            if(mime==null || !mime.startsWith("image/"))throw new Engine.Notice(Lang.t("画像以外の応答を受信しました。","The server did not return an image."));
            try(InputStream in=c.getInputStream()){
                byte[] buf=new byte[65536]; int n; long size=0;
                while((n=in.read(buf))!=-1){
                    Engine.active();
                    sink.write(buf,0,n); size+=n;
                }
                if(size==0 || (len>=0 && size!=len)) throw new Engine.Notice(Lang.t("画像の受信が中断されました。","Image transfer interrupted."));
            }
        } finally { c.disconnect(); }
    }
}
