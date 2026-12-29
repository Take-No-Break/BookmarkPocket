package dev.eric.bookmarks;
import java.io.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.*;
import org.json.*;

public final class ParallelTest implements Engine.Client, Engine.Store {
    final Set<String> keys=ConcurrentHashMap.newKeySet(), paths=ConcurrentHashMap.newKeySet();
    final AtomicInteger running=new AtomicInteger(),peak=new AtomicInteger();
    final CountDownLatch gate=new CountDownLatch(2);
    boolean parallel,fail;
    public boolean exists(String name){return keys.contains(Names.key(name));}
    public void save(String path,Engine.Writer writer)throws Exception{
        writer.write(new ByteArrayOutputStream());
        check(keys.add(Names.key(path.substring(path.lastIndexOf('/')+1))));
        paths.add(path);
    }
    public Object get(String path)throws Exception{
        if(path.contains("bookmarks"))return new JSONObject("{\"works\":[{\"id\":\"501\",\"pageCount\":1},{\"id\":\"502\",\"pageCount\":1},{\"id\":\"503\",\"pageCount\":1}],\"total\":3}");
        String id=path.split("/")[3].split("\\?")[0];
        return new JSONObject().put("pageCount",1).put("userId","123").put("userName","A/B")
            .put("title","朝:の光").put("urls", new JSONObject().put("original","https://i.pximg.net/img-original/"+id+"_p0.jpg"));
    }
    public void image(String url,OutputStream out)throws Exception{
        int n=running.incrementAndGet();
        try{
            peak.accumulateAndGet(n,Math::max);
            if(parallel){gate.countDown();check(gate.await(3,TimeUnit.SECONDS));}
            if(fail){
                if(url.contains("501"))throw new Engine.Notice("429");
                Thread.sleep(3000);throw new AssertionError();
            }
            out.write(7);
        }finally{running.decrementAndGet();}
    }
    Engine run(boolean dual,boolean artist,boolean titles)throws Exception{
        parallel=dual;
        Engine e=new Engine(this,this,x->{},new Engine.Options("100","",0,1,0,true,dual,artist,titles));
        e.run();return e;
    }
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        ParallelTest t=new ParallelTest();
        Engine e=t.run(true,true,true);
        check(e.saved==3&&e.notes==3&&t.peak.get()==2&&t.paths.contains("A_B (123)/501_p0 - 朝_の光.jpg"));
        check(t.paths.contains("A_B (123)/501_p0 - 朝_の光.txt"));
        check(t.run(false,false,false).skipped==3);
        t=new ParallelTest();t.keys.add("501_p0");e=t.run(false,false,true);
        check(e.skipped==1 && e.saved==2 && t.peak.get()==1 && t.paths.contains("502_p0 - 朝_の光.jpg"));
        check(Names.key("502_p0 - renamed.png").equals(Names.key("502_p0.jpg")));
        check(Names.key("501_p0 - x.txt").equals(Names.key("501.txt")));
        check(Names.safe("../?\t",20,"x").indexOf('/')<0);
        check(Names.safe("😀😀😀",9,"x").equals("😀😀"));
        t=new ParallelTest();t.fail=true;
        try{t.run(true,false,true);throw new AssertionError();}catch(Engine.Notice n){check(n.getMessage().equals("429"));}
        check(t.running.get()==0 && t.paths.isEmpty());
        System.out.println("PASS: two-worker bound, single default, artist/title, legacy dedup, Unicode, failure cancellation");
    }
}
