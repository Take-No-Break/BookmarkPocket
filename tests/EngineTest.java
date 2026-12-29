package dev.eric.bookmarks;

import org.json.*;
import java.io.*;
import java.util.*;
import java.nio.file.*;

public final class EngineTest implements Engine.Store, Engine.Client {
    final Map<String,byte[]> saved=new HashMap<>();
    final List<String> paths=new ArrayList<>();
    String directory;
    boolean fail;
    int requests;
    public boolean exists(String name){ return saved.containsKey(name); }
    public void save(String name, Engine.Writer write) throws Exception {
        if(exists(name))throw new AssertionError("overwrite");
        ByteArrayOutputStream os=new ByteArrayOutputStream(); write.write(os); saved.put(name,os.toByteArray());
    }
    public void image(String url, OutputStream os) throws Exception{
        requests++; os.write(42); if(fail)throw new IOException("test interruption");
    }
    JSONObject read(String name)throws Exception{
        return new JSONObject(new String(Files.readAllBytes(Paths.get(directory,name+".json")),"UTF-8")).getJSONObject("body");
    }
    public Object get(String path)throws Exception{
        paths.add(path);
        if(path.contains("rest=hide"))return new JSONObject("{\"works\":[{\"id\":\"46281014\",\"illustType\":2}],\"total\":1}");
        if(path.contains("offset=0&"))return new JSONObject("{\"works\":[{\"id\":\"32039274\",\"pageCount\":1},{\"id\":\"28865189\",\"pageCount\":2}],\"total\":3}");
        if(path.contains("offset=2&"))return new JSONObject("{\"works\":[{\"id\":\"2493913\",\"pageCount\":1}],\"total\":3}");
        if(path.contains("/pages?"))return new JSONArray("[{\"urls\":{\"original\":\"https://i.pximg.net/img-original/28865189_p0.jpg\"}},{\"urls\":{\"original\":\"https://i.pximg.net/img-original/28865189_p1.png\"}}]");
        if(path.contains("32039274?"))return read("test-image-info-32039274");
        if(path.contains("28865189?"))return read("test-image-manga-28865189");
        if(path.contains("2493913?"))return read("test-image-unicode-2493913");
        throw new AssertionError(path);
    }
    static void check(boolean ok){ if(!ok)throw new AssertionError(); }
    Engine run(int mode,int count,boolean info) throws Exception{
        Engine e=new Engine(this,this,msg->{},new Engine.Options("125","夏 &海",mode,1,count,info));
        e.run();return e;
    }
    void tests()throws Exception{
        check(read("bookmarks").getJSONArray("works").length()>0);
        check(read("test-image-nologin-67089412").getJSONObject("urls").isNull("original"));
        check(Engine.totals(this,new Engine.Options("125","",2,1,0,true)).equals("公開 3 件　非公開 1 件（一覧のみ確認）"));
        check(requests==0 && saved.isEmpty()); paths.clear();
        Engine e=run(2,0,true);
        check(e.saved==4 && e.notes==3 && e.excluded==1 && e.checked==4 && requests==4);
        check(paths.get(0).contains("tag=%E5%A4%8F%20%26%E6%B5%B7&offset=0&limit=48&rest=show"));
        check(paths.get(paths.size()-1).contains("rest=hide"));
        check(exists("28865189_p0.jpg")&&exists("28865189_p1.png"));
        check(new String(saved.get("2493913.txt"),"UTF-8").contains("ImageID       = 2493913"));
        paths.clear();e=run(0,0,true);
        check(e.saved==0 && e.notes==0 && e.skipped==4 && paths.size()==2);
        saved.remove("28865189_p1.png"); fail=true;
        try{run(0,2,true);throw new AssertionError();}catch(IOException expected){}
        check(!exists("28865189_p1.png"));fail=false;
        e=run(0,2,true);check(e.saved==1&&e.skipped==2&&e.checked==2);
        saved.clear();e=run(0,1,false);check(e.saved==1&&e.notes==0&&saved.size()==1);
        e=run(1,0,true);check(e.saved==0&&e.excluded==1);
        for(String url:new String[]{"https://i.pximg.net.evil.invalid/img-original/i.jpg","http://i.pximg.net/img-original/f.jpg","https://i.pximg.net@bad.invalid/img-original/i.jpg","https://i.pximg.net/img-master/i.jpg"}){
            try{Engine.ext(url);throw new AssertionError();}catch(IOException expected){}
        }
        Thread.currentThread().interrupt();
        try{run(0,0,true);throw new AssertionError();}catch(InterruptedException expected){Thread.interrupted();}
        System.out.println("PASS: upstream fixtures, visibility, paging, tags, mixed pages, metadata, skip, partial recovery, limits, host checking, cancel");
    }
    public static void main(String[] args)throws Exception{
        EngineTest t=new EngineTest();t.directory=args[0];t.tests();
    }
}
