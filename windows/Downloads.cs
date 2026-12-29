using System;
using System.IO;
using System.Net;
using System.Net.Http;
using System.Runtime.Serialization.Json;
using System.Collections.Generic;
using System.Text;
using System.Text.RegularExpressions;
using System.Threading;
using System.Threading.Tasks;

namespace BookmarkPocket {
 public sealed class Work {
    public string id,illustId,userId,userName,title,description,createDate;
    public int pageCount,illustType;
    public bool isMasked,isAdContainer;
    public Images urls;
    public Tags tags;
 }
 public sealed class Tags {public Tag[] tags;}
 public sealed class Tag {public string tag;}
 public sealed class Images {public string original;}
 public sealed class Listing {public int total; public Work[] works;}
 public sealed class Envelope<T> {public bool error;public T body;}
 public sealed class Options {
    public string User,Folder,Tag;
    public int Mode,Start,Count;
    public bool Two,Artists,Titles,Text,English;
 }
 public sealed class Downloads {
    readonly Options o;
    readonly HttpClient http;
    readonly string session;
    readonly Action<string> report;
    readonly CancellationToken stop;
    readonly HashSet<string> known=new HashSet<string>(StringComparer.OrdinalIgnoreCase);
    readonly Dictionary<string,string> dirs=new Dictionary<string,string>();
    readonly object sync=new object();
    readonly Gate api=new Gate(), images=new Gate();
    int saved,skipped,checkedWorks;
    static readonly Regex art=new Regex(@"^.+ \(([1-9][0-9]{0,14})\)$");
    static readonly Regex page=new Regex(@"^(\d+_p\d+)(?: - .*)?\.(?:jpg|jpeg|webp|gif|png)$",RegexOptions.IgnoreCase);
    static readonly Regex note=new Regex(@"^(\d+)(?:_p0)?(?: - .*)?\.txt$",RegexOptions.IgnoreCase);
    public Downloads(Options opt,HttpClient client,string cookie,Action<string> update,CancellationToken token){
        o=opt;http=client;session=cookie;report=update;stop=token;
    }
    string T(string ja,string en){return o.English?en:ja;}
    public string Summary {get{return String.Format(T("確認 {0} 作品　保存 {1} 枚　既存 {2} 枚","Checked {0}   Saved {1}   Skipped {2}"),checkedWorks,saved,skipped);}}
    sealed class Gate {
        readonly SemaphoreSlim gate=new SemaphoreSlim(1);
        DateTime next;
        public async Task Wait(CancellationToken ct){
            await gate.WaitAsync(ct);
            try{
                TimeSpan delay=next-DateTime.UtcNow;
                if(delay>TimeSpan.Zero)await Task.Delay(delay,ct);
                next=DateTime.UtcNow.AddMilliseconds(1500);
            }finally{gate.Release();}
        }
    }
    public static string Safe(string value,int limit){
        string s=Regex.Replace(value??"", @"[\p{Cc}\p{Cf}/\\:*?""<>|]","_").Trim();
        if(s.Length>limit)s=s.Substring(0,Char.IsHighSurrogate(s[limit-1])?limit-1:limit);
        s=s.TrimEnd(' ','.');
        return s.Length==0?"Untitled":s;
    }
    static string Key(string name){
        Match p=page.Match(name);if(p.Success)return p.Groups[1].Value;
        Match t=note.Match(name);return t.Success?t.Groups[1].Value+".txt":name;
    }
    void Index(string dir){
        foreach(string path in Directory.EnumerateFiles(dir)){
            stop.ThrowIfCancellationRequested();
            known.Add(Key(Path.GetFileName(path)));
        }
    }
    bool Has(string k){lock(sync)return known.Contains(k);}
    static bool Linked(string path){return (File.GetAttributes(path)&FileAttributes.ReparsePoint)!=0;}
    string Destination(Work w){
        if(!o.Artists)return o.Folder;
        string id=w.userId;
        if(!Regex.IsMatch(id??"",@"^[1-9][0-9]{0,14}$"))throw new InvalidDataException();
        lock(sync){
            string path;
            if(!dirs.TryGetValue(id,out path)){
                path=Path.Combine(o.Folder,Safe(w.userName,48)+" ("+id+")");
                Directory.CreateDirectory(path);dirs[id]=path;
            }
            if(Linked(path))throw new IOException();
            return path;
        }
    }
    public static Uri ImageUri(string source){
        Uri u;
        if(!Uri.TryCreate(source,UriKind.Absolute,out u)||u.Scheme!="https"||u.Host!="i.pximg.net"||!u.IsDefaultPort||
            u.UserInfo!=""||!u.AbsolutePath.StartsWith("/img-original/",StringComparison.Ordinal)||
            !Regex.IsMatch(u.AbsolutePath,@"\.(png|jpeg|jpg|webp|gif)$",RegexOptions.IgnoreCase))throw new InvalidDataException();
        return u;
    }
    async Task<HttpResponseMessage> Send(Uri uri,bool metadata,CancellationToken ct){
        await (metadata||!o.Two?api:images).Wait(ct);
        using(var req=new HttpRequestMessage(HttpMethod.Get,uri)){
            req.Headers.Referrer=new Uri("https://www.pixiv.net/");
            if(metadata){
                if(uri.GetLeftPart(UriPartial.Authority)!="https://www.pixiv.net"||!uri.AbsolutePath.StartsWith("/ajax/"))throw new InvalidDataException();
                req.Headers.Add("Cookie",session);
            }
            var res=await http.SendAsync(req,HttpCompletionOption.ResponseHeadersRead,ct);
            int code=(int)res.StatusCode;
            if(code==200)return res;
            res.Dispose();
            if(metadata&&code==404&&uri.AbsolutePath.StartsWith("/ajax/illust/"))return null;
            throw new ApplicationException(code==429?T("アクセス制限のため停止しました。","Rate limited. Please wait."):
                "HTTP "+code+T("　ログイン状態をご確認ください。"," · Check sign-in and access."));
        }
    }
    async Task Copy(Stream input,Stream output,long max,CancellationToken ct){
        byte[] buf=new byte[65536];int size;long sum=0;
        while((size=await input.ReadAsync(buf,0,buf.Length,ct))!=0){
            sum+=size;if(sum>max)throw new InvalidDataException();
            await output.WriteAsync(buf,0,size,ct);
        }
        if(sum==0)throw new InvalidDataException();
    }
    async Task<T> Get<T>(string path,CancellationToken ct) where T:class{
        using(var timeout=CancellationTokenSource.CreateLinkedTokenSource(ct)){
            timeout.CancelAfter(TimeSpan.FromSeconds(60));
            using(var res=await Send(new Uri("https://www.pixiv.net/ajax/"+path),true,timeout.Token)){
                if(res==null)return null;
                using(var data=new MemoryStream()){
                    await Copy(await res.Content.ReadAsStreamAsync(),data,8388608,timeout.Token);
                    data.Position=0;
                    var env=(Envelope<T>)new DataContractJsonSerializer(typeof(Envelope<T>)).ReadObject(data);
                    if(env.error||env.body==null){
                        if(path.StartsWith("illust/"))return null;
                        throw new ApplicationException(this.T("ログインとユーザーIDを確認してください。","Check sign-in and user ID."));
                    }
                    return env.body;
                }
            }
        }
    }
    async Task Write(string dir,string stem,string suffix,string ext,Uri url,string text,CancellationToken ct){
        int room=Math.Min(110,238-dir.Length-stem.Length-ext.Length-2);
        if(room<0)throw new PathTooLongException();
        if(suffix.Length>room)suffix=room<5?"":" - "+Safe(suffix.Substring(3),room-3);
        string name=stem+suffix+ext,path=Path.Combine(dir,name),temp=Path.Combine(dir,"BP-"+Guid.NewGuid().ToString("N")+".part");
        try{
            if(url==null)File.WriteAllText(temp,text,new UTF8Encoding(false));
            else using(var timeout=CancellationTokenSource.CreateLinkedTokenSource(ct)){
                timeout.CancelAfter(TimeSpan.FromMinutes(5));
                using(var res=await Send(url,false,timeout.Token))
                using(var output=new FileStream(temp,FileMode.CreateNew,FileAccess.Write,FileShare.None,65536,true)){
                    var mime=res.Content.Headers.ContentType;
                    if(mime==null||!mime.MediaType.StartsWith("image/"))throw new InvalidDataException();
                    await Copy(await res.Content.ReadAsStreamAsync(),output,Int64.MaxValue,timeout.Token);
                    long? len=res.Content.Headers.ContentLength;
                    if(len.HasValue&&len.Value!=output.Length)throw new InvalidDataException();
                }
            }
            ct.ThrowIfCancellationRequested();
            File.Move(temp,path);
            lock(sync)known.Add(Key(name));
        }finally{if(File.Exists(temp))File.Delete(temp);}
    }
    async Task One(Work brief,CancellationToken ct){
        ct.ThrowIfCancellationRequested();
        Interlocked.Increment(ref checkedWorks);
        string id=brief.illustId??brief.id;
        if(brief.isMasked||brief.illustType==2||!Regex.IsMatch(id??"",@"^[1-9][0-9]{0,14}$"))return;
        bool txt=o.Text&&!Has(id+".txt");
        if(!txt&&brief.pageCount>0&&brief.pageCount<=10000){
            int i=0;while(i<brief.pageCount&&Has(id+"_p"+i))i++;
            if(i==brief.pageCount){Interlocked.Add(ref skipped,i);return;}
        }
        Work detail=await Get<Work>("illust/"+id,ct);
        if(detail==null||detail.illustType==2||detail.pageCount<1||detail.pageCount>10000)return;
        Work[] pages=detail.pageCount==1?new[]{detail}:await Get<Work[]>("illust/"+id+"/pages",ct);
        if(pages==null||pages.Length!=detail.pageCount)return;
        string dir=Destination(detail),suffix=o.Titles?" - "+Safe(detail.title,100):"";
        for(int i=0;i<pages.Length;i++){
            string stem=id+"_p"+i;
            if(Has(stem)){Interlocked.Increment(ref skipped);continue;}
            Uri u=ImageUri(pages[i].urls?.original);
            await Write(dir,stem,suffix,Path.GetExtension(u.AbsolutePath).ToLowerInvariant(),u,null,ct);
            Interlocked.Increment(ref saved); report(Summary);
        }
        if(txt){
            string tags=String.Join(", ",Array.ConvertAll(detail.tags?.tags??new Tag[0],tag=>tag.tag));
            string text="ArtistID = "+detail.userId+"\r\nArtistName = "+detail.userName+"\r\nImageID = "+id+
                "\r\nTitle = "+detail.title+"\r\nCaption = "+detail.description+"\r\nTags = "+tags+"\r\nPages = "+detail.pageCount+
                "\r\nDate = "+detail.createDate+"\r\nLink = https://www.pixiv.net/artworks/"+id+"\r\n";
            await Write(dir,o.Titles?id+"_p0":id,suffix,".txt",null,text,ct);
        }
    }
    async Task Worker(Queue<Work> queue,CancellationTokenSource batch){
        try{
            while(!batch.IsCancellationRequested){
                Work w;lock(queue){if(queue.Count==0)return;w=queue.Dequeue();}
                await One(w,batch.Token);report(Summary);
            }
        }catch{batch.Cancel();throw;}
    }
    public async Task Run(bool preview){
        if(!Regex.IsMatch(o.User,@"^[1-9][0-9]{0,14}$"))throw new ArgumentException();
        if(!preview){
            Directory.CreateDirectory(o.Folder);Index(o.Folder);
            foreach(string d in Directory.EnumerateDirectories(o.Folder)){
                Match m=art.Match(Path.GetFileName(d));
                if(m.Success&&!Linked(d)){dirs[m.Groups[1].Value]=d;Index(d);}
            }
        }
        string totals="";
        foreach(int mode in new[]{0,1}){
            if(o.Mode!=2&&o.Mode!=mode)continue;
            int offset=preview?0:o.Start-1,seen=0;
            var ids=new HashSet<string>();
            while(true){
                var list=await Get<Listing>("user/"+o.User+"/illusts/bookmarks?tag="+Uri.EscapeDataString(o.Tag)+
                    "&offset="+offset+"&limit=48&rest="+(mode==0?"show":"hide"),stop);
                if(preview){totals+=(mode==0?T("公開 ","Public "):T("非公開 ","Private "))+list.total+"   ";break;}
                if(list.works==null||list.works.Length==0)break;
                var queue=new Queue<Work>();
                foreach(Work w in list.works){
                    if(w.isAdContainer||!ids.Add(w.illustId??w.id))continue;
                    seen++;queue.Enqueue(w);
                    if(o.Count>0&&seen>=o.Count)break;
                }
                if(queue.Count==0)break;
                using(var batch=CancellationTokenSource.CreateLinkedTokenSource(stop)){
                    var a=Worker(queue,batch);
                    if(o.Two)await Task.WhenAll(a,Worker(queue,batch));else await a;
                }
                offset+=list.works.Length;
                if(offset>=list.total||(o.Count>0&&seen>=o.Count))break;
            }
        }
        stop.ThrowIfCancellationRequested();
        report(preview?totals:T("完了　","Done · ")+Summary);
    }
 }
}
