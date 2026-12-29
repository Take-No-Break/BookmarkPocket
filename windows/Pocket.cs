using System;
using System.IO;
using System.Net;
using System.Net.Http;
using System.Drawing;
using System.Globalization;
using System.Linq;
using System.Threading;
using System.Threading.Tasks;
using System.Windows.Forms;
using System.Text.RegularExpressions;
using System.Reflection;
using Microsoft.Web.WebView2.Core;
using Microsoft.Web.WebView2.WinForms;
[assembly:AssemblyTitle("Bookmark Pocket")]
[assembly:AssemblyVersion("1.0.0.0")]
[assembly:AssemblyFileVersion("1.0.0.0")]
namespace BookmarkPocket {
 sealed class Pocket:Form {
    static readonly string home=Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),"BookmarkPocket");
    readonly Panel panel=new Panel{Dock=DockStyle.Fill,AutoScroll=true,BackColor=Color.White};
    readonly Panel footer=new Panel{Dock=DockStyle.Bottom,Height=100,BackColor=Color.FromArgb(240,245,253)};
    readonly Label status=new Label{AutoSize=false};
    readonly TextBox uid=new TextBox(),tag=new TextBox(),folder=new TextBox{ReadOnly=true};
    readonly CheckBox txt=new CheckBox{Checked=true},titles=new CheckBox{Checked=true},artist=new CheckBox(),dual=new CheckBox();
    readonly NumericUpDown start=new NumericUpDown{Minimum=1,Maximum=1000000,Value=1},count=new NumericUpDown{Minimum=0,Maximum=1000000,Value=3};
    readonly ComboBox mode=new ComboBox{DropDownStyle=ComboBoxStyle.DropDownList};
    readonly Button save=new Button(),stop=new Button{Enabled=false};
    readonly WebView2 web=new WebView2{Dock=DockStyle.Fill};
    readonly Form login=new Form{Width=820,Height=760,StartPosition=FormStartPosition.CenterParent};
    readonly Button back=new Button{Dock=DockStyle.Bottom,Height=46};
    bool en=CultureInfo.CurrentUICulture.TwoLetterISOLanguageName!="ja";
    CancellationTokenSource run;
    bool closeAfter;
    string T(string ja,string english){return en?english:ja;}
    [STAThread] static void Main(){
        Application.EnableVisualStyles();Application.SetCompatibleTextRenderingDefault(false);
        Directory.CreateDirectory(home);
        Application.Run(new Pocket());
    }
    Pocket(){
        Text="Bookmark Pocket 1.0.0";StartPosition=FormStartPosition.CenterScreen;
        Font=new Font("Segoe UI",10);AutoScaleMode=AutoScaleMode.Dpi;
        ClientSize=new Size(600,730);MinimumSize=new Size(625,470);
        Icon=Icon.ExtractAssociatedIcon(Application.ExecutablePath);
        folder.Text=Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.MyPictures),"Bookmark Pocket");
        var settings=Path.Combine(home,"preferences.txt");
        try{
            if(File.Exists(settings)){
                string[] p=File.ReadAllLines(settings);
                if(p.Length>=8){
                    en=p[0]=="en";uid.Text=p[1];
                    if(Directory.Exists(p[2])&&!p[2].StartsWith(@"\\"))folder.Text=p[2];
                    artist.Checked=p[3]=="1";dual.Checked=p[4]=="1";titles.Checked=p[5]=="1";txt.Checked=p[6]=="1";
                    mode.Tag=Int32.Parse(p[7]);
                }
            }
        }catch{}
        Controls.Add(panel);Controls.Add(footer);
        Put(status,20,7,550,40,footer);
        Put(save,20,51,374,41,footer);Put(stop,404,51,156,41,footer);
        save.BackColor=Color.FromArgb(30,86,187);save.ForeColor=Color.White;save.FlatStyle=FlatStyle.Flat;
        save.Click+=async(s,e)=>await Save(false);stop.Click+=(s,e)=>{if(run!=null){run.Cancel();stop.Enabled=false;}};
        login.Controls.Add(web);login.Controls.Add(back);back.Click+=(s,e)=>login.Hide();
        login.FormClosing+=(s,e)=>{if(e.CloseReason==CloseReason.UserClosing){e.Cancel=true;login.Hide();}};
        FormClosing+=(s,e)=>{
            if(run!=null){closeAfter=true;run.Cancel();e.Cancel=true;return;}
            Keep();login.Dispose();
        };
        Render();
    }
    void Keep(){
        try{File.WriteAllLines(Path.Combine(home,"preferences.txt"),new[]{en?"en":"ja",uid.Text,folder.Text,artist.Checked?"1":"0",
            dual.Checked?"1":"0",titles.Checked?"1":"0",txt.Checked?"1":"0",mode.SelectedIndex.ToString()});}catch{}
    }
    void Put(Control c,int x,int y,int width,int height,Control host=null){
        c.SetBounds(x,y,width,height);(host??panel).Controls.Add(c);
    }
    void LabelAt(string title,int y,int x=20,int width=545){
        Put(new Label{Text=title,ForeColor=Color.FromArgb(44,63,93)},x,y,width,27);
    }
    void Btn(string title,int x,int y,int w,EventHandler click){
        Button b=new Button{Text=title,BackColor=Color.FromArgb(235,241,255),ForeColor=Color.FromArgb(29,75,166),FlatStyle=FlatStyle.Flat};
        b.FlatAppearance.BorderSize=0;b.Click+=click;Put(b,x,y,w,36);
    }
    void Check(CheckBox box,string title,int y){box.Text=title;Put(box,20,y,540,28);}
    void Render(){
        panel.SuspendLayout();panel.AutoScrollPosition=Point.Empty;
        foreach(Control c in panel.Controls.Cast<Control>().ToArray()){
            panel.Controls.Remove(c);if(c is Label||c is Button)c.Dispose();
        }
        Put(new Label{Text="Bookmark Pocket",Font=new Font("Segoe UI",19,FontStyle.Bold),ForeColor=Color.FromArgb(24,48,88)},18,14,370,44);
        Btn(en?"日本語":"English",450,18,110,(s,e)=>{en=!en;Render();});
        Btn(T("pixiv にログイン","Sign in to pixiv"),20,71,270,async(s,e)=>await SignIn());
        Btn(T("ログイン消去","Sign out"),300,71,260,async(s,e)=>await Clear());
        LabelAt(T("自分のユーザーID（プロフィールURLの /users/ の後の数字）","Your numeric ID after /users/ in your pixiv profile URL"),120);
        Put(uid,20,148,230,31);uid.MaxLength=15;
        int m=mode.SelectedIndex<0?(int)(mode.Tag??0):mode.SelectedIndex;mode.Items.Clear();
        mode.Items.AddRange(new[]{T("公開","Public"),T("非公開","Private"),T("両方","Both")});mode.SelectedIndex=m>=0&&m<3?m:0;
        Put(mode,260,147,120,32);Btn(T("一覧の件数を確認","Check count"),390,143,170,async(s,e)=>await Save(true));
        LabelAt(T("保存先","Save location"),190);Put(folder,20,220,406,30);
        Btn(T("フォルダ選択","Browse…"),436,215,124,(s,e)=>{
            using(var dlg=new FolderBrowserDialog{SelectedPath=folder.Text})if(dlg.ShowDialog(this)==DialogResult.OK)folder.Text=dlg.SelectedPath;
        });
        LabelAt(T("ブックマークタグ（任意）","Bookmark tag (optional)"),270,20,240);
        LabelAt(T("開始位置","Start at"),270,270,100);LabelAt(T("作品数（0で全件）","Works (0 for all)"),270,389,180);
        Put(tag,20,299,235,30);tag.MaxLength=100;Put(start,270,299,100,30);Put(count,390,299,170,30);
        LabelAt(T("新しい順。「両方」は公開と非公開のそれぞれに適用します。","Newest first. Both applies the limit to each list separately."),340);
        Check(artist,T("作者ごとにフォルダを作る","Create a folder for each artist"),377);
        Check(titles,T("ファイル名に作品タイトルを付ける","Include the title in filenames"),409);
        Check(txt,T("作品ごとに情報をTXTで保存","Save one TXT file per work"),441);
        Check(dual,T("2作品を同時にダウンロード（オフなら1作品ずつ）","Download two works at a time (off for one at a time)"),473);
        LabelAt(T("保存中は最小化できます。既存画像は上書きしません。","You can minimize this window. Existing pages will be skipped."),517);
        Btn(T("デスクトップにショートカットを作成","Create desktop shortcut"),20,555,320,(s,e)=>Shortcut());
        Btn(T("ヘルプ","Help"),350,555,210,(s,e)=>MessageBox.Show(this,
            T("pixivでログイン後、プロフィールを開き「戻る」を押してください。外部認証は未対応です。複数枚は全ページを保存します。うごイラは除外します。非公開作品も暗号化されません。保存が許可された作品のみご利用ください。",
              "Sign in directly to pixiv, open your profile, then click Back. External sign-in is unsupported. All pages are saved except animations. Private files are unencrypted. Save only works you are allowed to download."),Text));
        save.Text=T("原寸で保存","Save originals");stop.Text=T("停止","Stop");
        back.Text=T("戻る","Back");status.Text=T("初回は3作品でお試しください。","Try three works first.");
        panel.ResumeLayout();
    }
    void Shortcut(){
        try{
            string path=Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.DesktopDirectory),"Bookmark Pocket.lnk");
            dynamic shell=Activator.CreateInstance(Type.GetTypeFromProgID("WScript.Shell"));
            dynamic sc=shell.CreateShortcut(path);
            if(File.Exists(path)&&MessageBox.Show(this,T("ショートカットを更新しますか？","Update the existing shortcut?"),Text,MessageBoxButtons.YesNo)!=DialogResult.Yes)return;
            sc.TargetPath=Application.ExecutablePath;sc.Arguments="";sc.WorkingDirectory=Application.StartupPath;
            sc.IconLocation=Application.ExecutablePath+",0";sc.Save();
            status.Text=T("デスクトップに追加しました。","Shortcut created on the desktop.");
        }catch{status.Text=T("ショートカットを作成できません。","Could not create the shortcut.");}
    }
    static bool Trusted(string value){
        Uri uri;
        return Uri.TryCreate(value,UriKind.Absolute,out uri)&&uri.Scheme=="https"&&uri.IsDefaultPort&&uri.UserInfo==""&&
            new[]{"pixiv.net","www.pixiv.net","accounts.pixiv.net","touch.pixiv.net"}.Contains(uri.Host);
    }
    async Task Browser(){
        if(web.CoreWebView2!=null)return;
        var env=await CoreWebView2Environment.CreateAsync(null,Path.Combine(home,"WebView"));
        await web.EnsureCoreWebView2Async(env);
        var core=web.CoreWebView2;
        core.Settings.IsWebMessageEnabled=false;core.Settings.AreHostObjectsAllowed=false;
        core.Settings.IsPasswordAutosaveEnabled=false;core.Settings.IsGeneralAutofillEnabled=false;
        core.NavigationStarting+=(s,e)=>{if(!Trusted(e.Uri))e.Cancel=true;};
        core.NewWindowRequested+=(s,e)=>e.Handled=true;
        core.DownloadStarting+=(s,e)=>e.Cancel=true;
        core.SourceChanged+=(s,e)=>{
            if(!Trusted(core.Source))return;
            Uri u=new Uri(core.Source);login.Text="Bookmark Pocket  •  "+u.Host;
            var m=Regex.Match(u.AbsolutePath,@"^/(?:[a-z]{2}/)?users/(\d{1,15})(?:/bookmarks/artworks)?/?$");
            if(m.Success&&uid.Text.Length==0)uid.Text=m.Groups[1].Value;
        };
    }
    void BrowserProblem(){status.Text=T("WebView2を確認し、アプリを再起動してください。","Check WebView2 and restart the app.");}
    async Task SignIn(){
        panel.Enabled=save.Enabled=false;
        try{
            await Browser();
            web.CoreWebView2.Navigate("https://accounts.pixiv.net/login?return_to=https%3A%2F%2Fwww.pixiv.net%2F");
            login.ShowDialog(this);
            status.Text=T("ご自身のユーザーIDを確認してください。","Check your own numeric user ID.");
        }catch{BrowserProblem();}finally{panel.Enabled=save.Enabled=true;}
    }
    async Task Clear(){
        panel.Enabled=save.Enabled=false;
        try{
            await Browser();await web.CoreWebView2.Profile.ClearBrowsingDataAsync();
            uid.Clear();tag.Clear();Keep();status.Text=T("ログインを消去しました。","Sign-in data cleared.");
        }catch{BrowserProblem();}finally{panel.Enabled=save.Enabled=true;}
    }
    async Task Save(bool preview){
        if(run!=null)return;
        var o=new Options{User=uid.Text.Trim(),Mode=mode.SelectedIndex,Tag=tag.Text.Trim(),Folder=folder.Text,Start=(int)start.Value,
            Count=(int)count.Value,Two=dual.Checked,Text=txt.Checked,Titles=titles.Checked,Artists=artist.Checked,English=en};
        if(!Regex.IsMatch(o.User,@"^[1-9][0-9]{0,14}$")){status.Text=T("ユーザーIDを入力してください。","Enter your numeric user ID.");return;}
        if(!preview&&MessageBox.Show(this,(o.Count==0?T("全件を保存しますか？","Download all remaining works?"):T("保存を開始しますか？","Start download?"))+
             "\n"+mode.Text+"  ·  "+o.Folder,Text,MessageBoxButtons.OKCancel)!=DialogResult.OK)return;
        Keep();panel.Enabled=save.Enabled=false;stop.Enabled=true;
        run=new CancellationTokenSource();var token=run.Token;
        status.Text=T("確認中…","Checking…");
        try{
            await Browser();
            var cookies=await web.CoreWebView2.CookieManager.GetCookiesAsync("https://www.pixiv.net/");
            var auth=cookies.FirstOrDefault(c=>c.Name=="PHPSESSID");
            if(auth==null)throw new ApplicationException(T("先にpixivにログインしてください。","Sign in to pixiv first."));
            using(var handler=new HttpClientHandler{AllowAutoRedirect=false,UseCookies=false})
            using(var client=new HttpClient(handler)){
                client.DefaultRequestHeaders.UserAgent.ParseAdd(web.CoreWebView2.Settings.UserAgent);
                var progress=new Progress<string>(v=>{if(!IsDisposed)status.Text=v;});
                var engine=new Downloads(o,client,"PHPSESSID="+auth.Value,((IProgress<string>)progress).Report,token);
                await Task.Run(()=>engine.Run(preview),token);
            }
        }catch(OperationCanceledException){status.Text=token.IsCancellationRequested?T("停止しました。","Stopped."):T("通信時間切れです。","Request timed out.");}
        catch(ApplicationException ex){status.Text=ex.GetType()==typeof(ApplicationException)?ex.Message:T("通信を確認してください。","Check the connection.");}
        catch(WebView2RuntimeNotFoundException){BrowserProblem();}
        catch(Exception){status.Text=T("通信、ログイン、保存先、空き容量をご確認ください。","Check connection, login, folder and disk space.");}
        finally{run.Dispose();run=null;panel.Enabled=save.Enabled=true;stop.Enabled=false;if(closeAfter)Close();}
    }
 }
}
