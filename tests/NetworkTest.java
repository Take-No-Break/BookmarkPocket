package dev.eric.bookmarks;
import java.net.*;
import javax.net.ssl.*;
import java.security.cert.Certificate;
import java.io.*;

public class NetworkTest {
    static class Fake extends HttpsURLConnection {
        int status;
        Fake(int code) throws Exception{super(new URL("https://www.pixiv.net/"));status=code;}
        public int getResponseCode(){return status;}
        public String getCipherSuite(){return null;}
        public Certificate[] getLocalCertificates(){return null;}
        public Certificate[] getServerCertificates(){return null;}
        public void connect(){throw new AssertionError("No network");}
        public void disconnect(){}
        public boolean usingProxy(){return false;}
    }
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        check(Login.trusted("https://accounts.pixiv.net/login"));
        check(Login.trusted("https://www.pixiv.net/"));
        for(String url:new String[]{"http://www.pixiv.net/","https://pixiv.net.fake.invalid/", "https://www.pixiv.net@other.invalid/","file:///test","javascript:alert(1)","https://accounts.pixiv.net:2222/login","https://unexpected.pixiv.net/login"}){
            check(!Login.trusted(url));
        }
        Remote.check(new Fake(200),true);
        for(int code:new int[]{301,302,307,308,401,403,404,429,500,502,503}){
            try{Remote.check(new Fake(code),false);throw new AssertionError();}catch(Engine.Notice ok){}
        }
        try{Remote.check(new Fake(404),true);throw new AssertionError();}catch(Engine.Missing ok){}
        System.out.println("PASS: Android HTTPS origin checks, HTTP status handling and stop on rate limit");
    }
}
