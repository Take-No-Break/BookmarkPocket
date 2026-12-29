package dev.eric.bookmarks;

import android.content.*;
import android.os.Bundle;
import android.webkit.*;
import android.widget.*;
import java.net.URI;
import java.util.regex.*;

public final class Login extends Screen {
    WebView page;
    TextView site;
    String profile="";
    static boolean trusted(String s){
        try{
            URI u=URI.create(s);
            return "https".equals(u.getScheme()) && u.getRawAuthority()!=null
                && u.getRawAuthority().matches("((www|accounts|touch)\\.)?pixiv\\.net");
        }catch(Exception e){return false;}
    }
    protected void onCreate(Bundle b){
        super.onCreate(b);
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
        LinearLayout root=stack(), top=stack();top.setPadding(dp(12),dp(6),dp(12),dp(6));root.addView(top,-1,-2);
        site=text(top,Lang.t("pixiv ｜ ログイン後に「戻る」を押してください","pixiv | Tap Back after signing in"),13,INK,true);
        LinearLayout actions=row(top);
        flex(button(actions,Lang.t("再読み込み","Reload"),false,v->page.reload()),0);
        flex(button(actions,Lang.t("戻る","Back"),true,v->{
            CookieManager.getInstance().flush();
            setResult(RESULT_OK,new Intent().putExtra("profile",profile));finish();
        }),8);
        page=new WebView(this);
        root.addView(page,new LinearLayout.LayoutParams(-1,0,1));
        WebSettings prefs=page.getSettings();
        prefs.setAllowFileAccess(false);prefs.setAllowContentAccess(false);
        prefs.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        prefs.setJavaScriptEnabled(true);prefs.setDomStorageEnabled(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(page,false);
        page.setWebViewClient(new WebViewClient(){
            public boolean shouldOverrideUrlLoading(WebView w,WebResourceRequest r){
                if(!r.isForMainFrame() || trusted(r.getUrl().toString())) return false;
                Toast.makeText(Login.this,Lang.t("pixiv 以外のログイン方法は未対応です。","Only direct pixiv sign-in is supported."),Toast.LENGTH_SHORT).show();return true;
            }
            public void onPageStarted(WebView w,String url,android.graphics.Bitmap icon){
                if(!trusted(url)){w.stopLoading();return;}
                URI u=URI.create(url);
                site.setText(u.getHost()+Lang.t(" ｜ ログイン後に戻る"," | Back after sign-in"));
                Matcher m=Pattern.compile("^/(?:[a-z]{2}/)?users/([0-9]+)(?:/bookmarks/artworks)?/?$").matcher(u.getPath());
                if(m.matches()) profile=m.group(1);
            }
        });
        showRoot(root);
        page.loadUrl("https://accounts.pixiv.net/login?return_to=https%3A%2F%2Fwww.pixiv.net%2F");
    }
    protected void onDestroy(){
        if(page!=null){
            page.stopLoading();page.setWebViewClient(new WebViewClient());
            ((LinearLayout)page.getParent()).removeView(page); page.destroy();
        }
        super.onDestroy();
    }
}
