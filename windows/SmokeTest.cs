// Offline test for Downloads.cs. Never makes a network request.
using System;
using System.IO;
using System.Net;
using System.Net.Http;
using System.Net.Http.Headers;
using System.Threading;
using System.Threading.Tasks;
namespace BookmarkPocket {
 class SmokeTest: HttpMessageHandler {
    static void Check(bool test){if(!test)throw new Exception("Assertion failed.");}
    int images;
    bool deny;
    protected override async Task<HttpResponseMessage> SendAsync(HttpRequestMessage req,CancellationToken token){
        string path=req.RequestUri.AbsolutePath;
        bool api=req.RequestUri.Host=="www.pixiv.net";
        Check(api==req.Headers.Contains("Cookie"));
        if(deny)return new HttpResponseMessage((HttpStatusCode)429);
        if(!api){
            Check(req.RequestUri.Host=="i.pximg.net");
            await Task.Delay(60,token);
            var binary=new ByteArrayContent(new byte[]{1,2,3});
            binary.Headers.ContentType=new MediaTypeHeaderValue("image/png");
            Interlocked.Increment(ref images);
            return new HttpResponseMessage(HttpStatusCode.OK){Content=binary};
        }
        string data;
        if(path.Contains("bookmarks"))data="{\"works\":[{\"id\":\"701\",\"pageCount\":1},{\"id\":\"702\",\"pageCount\":1}],\"total\":2}";
        else data="{\"userName\":\"A/B\",\"userId\":\"42\",\"title\":\"春の空\",\"pageCount\":1,\"urls\":{\"original\":\"https://i.pximg.net/img-original/"+Path.GetFileName(path)+"_p0.png\"}}";
        return new HttpResponseMessage(HttpStatusCode.OK){Content=new StringContent("{\"error\":false,\"body\":"+data+"}")};
    }
    static async Task Main(){
        string dir=Path.Combine(Path.GetTempPath(),"bp-test-"+Guid.NewGuid());
        Directory.CreateDirectory(dir);
        try{
            var handler=new SmokeTest();
            using(var http=new HttpClient(handler)){
                var opt=new Options{User="123",Folder=dir,Tag="",Start=1,Text=true,Artists=true,Titles=true,Two=true,English=true};
                string status="";
                Func<Downloads> build=()=>new Downloads(opt,http,"PHPSESSID=fixture",s=>status=s,CancellationToken.None);
                await build().Run(true);Check(status.Contains("Public 2")&&handler.images==0);
                await build().Run(false);
                string d=Path.Combine(dir,"A_B (42)");
                Check(handler.images==2&&File.Exists(Path.Combine(d,"701_p0 - 春の空.png"))&&Directory.GetFiles(d,"*.txt").Length==2);
                opt.Artists=opt.Titles=false;
                await build().Run(false);Check(handler.images==2&&status.Contains("Skipped 2"));
                File.Delete(Path.Combine(d,"701_p0 - 春の空.png"));
                await build().Run(false);Check(handler.images==3&&File.Exists(Path.Combine(dir,"701_p0.png")));
                handler.deny=true;
                try{await build().Run(false);Check(false);}catch(ApplicationException ex){Check(ex.Message.Contains("Rate"));}
                try{Downloads.ImageUri("https://i.pximg.net.example.org/img-original/file.png");Check(false);}catch(InvalidDataException){}
                Check(Directory.GetFiles(dir,"*.part",SearchOption.AllDirectories).Length==0);
                Console.WriteLine("PASS: preview, images, TXT, duplicate check, artists, partial resume, 429, host and cookie isolation.");
            }
        }finally{Directory.Delete(dir,true);}
    }
 }
}
