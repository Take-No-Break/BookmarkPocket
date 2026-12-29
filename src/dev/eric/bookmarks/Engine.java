package dev.eric.bookmarks;

import java.io.*;
import java.net.*;
import java.util.concurrent.*;
import java.util.*;
import org.json.*;

// Adapted from PixivUtil2, image bookmark mode (6). See assets/PixivUtil2-LICENSE.txt.
final class Engine {
    interface Client {
        Object get(String path) throws Exception;
        void image(String url, OutputStream sink) throws Exception;
    }
    interface Writer { void write(OutputStream out) throws Exception; }
    interface Store {
        boolean exists(String name);
        void save(String name, Writer writer) throws Exception;
    }
    interface Listener { void update(String msg); }
    static class Missing extends IOException { private static final long serialVersionUID=1L; }
    static class Notice extends IOException {
        private static final long serialVersionUID=1L;
        Notice(String text){super(text);}
    }
    static final class Options {
        final String id, tag;
        final int mode, start, count;
        final boolean info,parallel,artists,titles;
        Options(String id, String tag, int mode, int start, int count, boolean info) {
            this(id,tag,mode,start,count,info,false,false,false);
        }
        Options(String id,String tag,int mode,int start,int count,boolean info,boolean parallel,boolean artists,boolean titles){
            this.parallel=parallel;this.artists=artists;this.titles=titles;
            if (!id.matches("[1-9][0-9]{0,14}") || mode<0 || mode>2 || start<1 || start>1000000 || count<0 || count>1000000)
                throw new IllegalArgumentException();
            this.id=id; this.tag=tag; this.mode=mode; this.start=start; this.count=count; this.info=info;
        }
    }
    final Client client;
    final Store store;
    final Listener listener;
    final Options opt;
    volatile int saved, skipped, excluded, checked, notes;
    Engine(Client c,Store s,Listener l,Options o){client=c;store=s;listener=l;opt=o;}
    static void active() throws InterruptedException {
        if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
    }
    static String listPath(Options o,int offset,boolean hidden) throws Exception {
        return "/ajax/user/"+o.id+"/illusts/bookmarks?tag="+URLEncoder.encode(o.tag,"UTF-8").replace("+","%20")
                +"&offset="+offset+"&limit=48&rest="+(hidden?"hide":"show")+"&lang=ja";
    }
    static String totals(Client c,Options o) throws Exception{
        if(Lang.english){
            String value="";
            if(o.mode!=1)value="Public "+((JSONObject)c.get(listPath(o,0,false))).getInt("total");
            if(o.mode!=0)value+=(value.isEmpty()?"":" · ")+"Private "+((JSONObject)c.get(listPath(o,0,true))).getInt("total");
            return value+" (preview)";
        }
        String result="";
        if(o.mode!=1) result="公開 "+((JSONObject)c.get(listPath(o,0,false))).getInt("total")+Lang.t(" 件"," works");
        if(o.mode!=0) result+=(result.isEmpty()?"":"　")+"非公開 "+((JSONObject)c.get(listPath(o,0,true))).getInt("total")+Lang.t(" 件"," works");
        return result+"（一覧のみ確認）";
    }
    synchronized String summary(){
        if(Lang.english)return "Saved "+saved+" · Skipped "+skipped+"\nChecked "+checked+" · Excluded "+excluded+" · TXT "+notes;
        return "保存 "+saved+" 枚　既存 "+skipped+" 枚\n確認 "+checked+" 作品　対象外 "+excluded+" 作品　TXT "+notes+Lang.t(" 件"," works");
    }
    void run() throws Exception {
        if(opt.mode!=1) group(false);
        if(opt.mode!=0) group(true);
    }
    void group(boolean hidden) throws Exception {
        String label=hidden?Lang.t("非公開","Private"):Lang.t("公開","Public");
        int offset=opt.start-1, seen=0;
        Set<String> unique=new HashSet<>();
        ExecutorService pool=opt.parallel?Executors.newFixedThreadPool(2):null;
        CompletionService<Void> done=pool==null?null:new ExecutorCompletionService<>(pool);
        int pending=0;
        try{
            while(true){
                active();
                listener.update(label+Lang.t("の一覧を取得中　"," · Fetching list from ")+(offset+1)+Lang.t(" 件目から",""));
                JSONObject b=(JSONObject)client.get(listPath(opt,offset,hidden));
                JSONArray arr=b.getJSONArray("works");
                int total=b.getInt("total");
                if(arr.length()==0)return;
                int before=unique.size();
                for(int j=0;j<arr.length();j++){
                    active();
                    JSONObject w=arr.getJSONObject(j);
                    if(w.optBoolean("isAdContainer"))continue;
                    String id=w.optString("illustId",w.optString("id",""));
                    if(!unique.add(id))continue;
                    if(pending==2){await(done);pending--;}
                    seen++;checked++;
                    String pos=label+"　"+(offset+j+1)+" / "+total+Lang.t(" 件"," works");
                    if(pool==null)process(id,w,pos);
                    else{
                        done.submit(()->{process(id,w,pos);return null;});
                        pending++;
                    }
                    if(opt.count>0 && seen>=opt.count)break;
                }
                while(pending>0){await(done);pending--;}
                if(opt.count>0 && seen>=opt.count)return;
                offset+=arr.length();
                if(offset>=total)return;
                if(before==unique.size())throw new Notice(Lang.t("一覧が更新されませんでした。","The list stopped updating."));
            }
        }finally{
            if(pool!=null){
                pool.shutdownNow();
                boolean interrupted=false;
                while(!pool.isTerminated()){
                    try{pool.awaitTermination(1,TimeUnit.SECONDS);}
                    catch(InterruptedException e){interrupted=true;}
                }
                if(interrupted)Thread.currentThread().interrupt();
            }
        }
    }
    static void await(CompletionService<Void> done)throws Exception{
        try{done.take().get();}
        catch(ExecutionException x){
            if(x.getCause() instanceof Exception)throw (Exception)x.getCause();
            throw new IOException(x.getCause());
        }
    }
    void process(String id,JSONObject w,String pos)throws Exception{
        active();
        listener.update(pos+"\n"+summary());
        if(!id.matches("[1-9][0-9]{0,14}") || w.optInt("illustType")==2 || w.optBoolean("isMasked")){
            synchronized(this){excluded++;}
            return;
        }
        try{work(id,w,pos);}catch(Missing missing){synchronized(this){excluded++;}}
    }
    static String ext(String url) throws IOException {
        try {
            URI u=new URI(url);
            if(!"https".equals(u.getScheme()) || !"i.pximg.net".equals(u.getRawAuthority())
                || !u.getRawPath().startsWith("/img-original/") || u.getRawFragment()!=null) throw new Engine.Notice(Lang.t("原寸画像の配信先を確認できません。","The original image host is not supported."));
            String p=u.getRawPath();
            String suffix=p.substring(p.lastIndexOf('.')+1).toLowerCase(Locale.ROOT);
            if(suffix.matches("jpg|png|jpeg|gif|webp")) return suffix;
        } catch(URISyntaxException bad) { }
        throw new Engine.Notice(Lang.t("未対応の画像形式です。","Unsupported image format."));
    }
    boolean present(String id,int page){
        for(String suffix:new String[]{"jpg","png","jpeg","gif","webp"})
            if(store.exists(id+"_p"+page+"."+suffix)) return true;
        return false;
    }
    void work(String id, JSONObject brief,String pos) throws Exception {
        String txt=id+".txt";
        boolean note=opt.info && !store.exists(txt);
        int n=brief.optInt("pageCount",0);
        if(!note && n>0 && n<=10000){
            int i=0;
            while(i<n && present(id,i)) i++;
            if(i==n){synchronized(this){skipped+=n;} return;}
        }
        String path="/ajax/illust/"+id;
        boolean needMeta=(opt.artists && (!brief.has("userName")||!brief.has("userId"))) ||
            (opt.titles && !brief.has("title") && !brief.has("illustTitle"));
        JSONObject detail=note || n<=1 || needMeta ? (JSONObject)client.get(path+"?lang=ja") : null;
        if(detail!=null) {
            if(detail.optInt("illustType")==2) throw new Missing();
            n=detail.getInt("pageCount");
        }
        if(n<=0 || n>10000) throw new Engine.Notice(Lang.t("ページ数を確認できません。","Could not read the page count."));
        JSONObject meta=detail==null?brief:detail;
        String artist=meta.optString("userName",brief.optString("userName",""));
        String artistId=meta.optString("userId",brief.optString("userId",""));
        String title=meta.optString("title",meta.optString("illustTitle",brief.optString("title","")));
        String dir=opt.artists?Names.folder(artist,artistId):"";
        String suffix=opt.titles?" - "+Names.safe(title,184,"Untitled"):"";
        JSONArray pages=n>1?(JSONArray)client.get(path+"/pages?lang=ja"):null;
        if(pages!=null && pages.length()!=n) throw new Engine.Notice(Lang.t("ページ情報が変わりました。再実行してください。","The page list changed. Please run again."));
        for(int p=0;p<n;p++){
            active();
            JSONObject urls=(pages==null?detail:pages.getJSONObject(p)).getJSONObject("urls");
            if(urls.isNull("original")) throw new Engine.Notice(Lang.t("原寸画像が取得できません。ログインを確認してください。","Original image unavailable. Check that you are signed in."));
            String url=urls.getString("original");
            String name=id+"_p"+p+suffix+"."+ext(url);
            if(present(id,p)||store.exists(name)){synchronized(this){skipped++;}continue;}
            listener.update(pos+"　"+(p+1)+" / "+n+Lang.t(" 枚\n"," pages\n")+summary());
            store.save(dir+name,out->client.image(url,out)); synchronized(this){saved++;}
        }
        if(note){
            active();
            byte[] text=info(detail,id).getBytes("UTF-8");
            store.save(dir+(opt.titles?id+"_p0"+suffix+".txt":txt),out->out.write(text)); synchronized(this){notes++;}
        }
    }
    static String info(JSONObject d,String id) throws Exception {
        List<String> tags=new ArrayList<>();
        JSONObject obj=d.optJSONObject("tags");
        JSONArray a=obj==null?null:obj.optJSONArray("tags");
        if(a!=null) for(int i=0;i<a.length();i++) tags.add(a.getJSONObject(i).optString("tag",""));
        return "ArtistID      = "+d.optString("userId")+"\r\nArtistName    = "+d.optString("userName")
          +"\r\nImageID       = "+id+"\r\nTitle         = "+d.optString("title",d.optString("illustTitle"))
          +"\r\nCaption       = "+d.optString("description",d.optString("illustComment"))
          +"\r\nTags          = "+String.join(", ",tags)+"\r\nImage Mode    = "+(d.optInt("illustType")==1?"manga":"illust")
          +"\r\nPages         = "+d.optInt("pageCount")+"\r\nDate          = "+d.optString("createDate")
          +"\r\nResolution    = "+d.optInt("width")+"x"+d.optInt("height")+"\r\nBookmarkCount = "+d.optInt("bookmarkCount")
          +"\r\nLink          = https://www.pixiv.net/artworks/"+id+"\r\n";
    }
}
