package dev.eric.bookmarks;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.provider.DocumentsContract;
import android.text.*;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import org.json.JSONException;

public final class Main extends Screen {
    SharedPreferences prefs;
    EditText id,tag,start,count;
    RadioGroup mode;
    CheckBox info,background,parallel,artists,titles;
    Button language;
    String[] draft;
    @Override public Object onRetainNonConfigurationInstance(){return draft;}
    Button action,folder,login,logout,preview;
    TextView status,location;
    ProgressBar bar;
    Thread job;
    Uri tree;
    LinearLayout body;
    boolean clearing;
    LinearLayout card(String title){
        LinearLayout p=stack();p.setBackground(box(WHITE,19));p.setPadding(dp(16),dp(14),dp(16),dp(16));
        body.addView(p,-1,-2);gap(body,12);text(p,title,17,INK,true);gap(p,9);return p;
    }
    EditText field(LinearLayout p,String hint,String value,boolean numeric){
        EditText e=new EditText(this);e.setSingleLine(true);e.setTextSize(15);e.setHint(hint);e.setTextColor(INK);
        e.setHintTextColor(MUTED);e.setMinHeight(dp(48));e.setPadding(dp(10),dp(8),dp(10),dp(8));
        e.setBackground(box(0xfff2f5fa,10)); e.setInputType(numeric?InputType.TYPE_CLASS_NUMBER:InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(numeric?15:100)});
        e.setText(value);p.addView(e,-1,-2); return e;
    }
    protected void onCreate(Bundle b){
        super.onCreate(b);
        prefs=getSharedPreferences("local",MODE_PRIVATE);
        Lang.english=prefs.getBoolean("english","en".equals(Locale.getDefault().getLanguage()));
        String old=prefs.getString("tree","");
        if(!old.isEmpty()) tree=Uri.parse(old);
        LinearLayout root=stack();
        ScrollView scroll=new ScrollView(this);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        body=stack();body.setPadding(dp(16),dp(18),dp(16),dp(4));
        body.setFocusableInTouchMode(true);scroll.addView(body,-1,-2);
        LinearLayout header=row(body);
        ImageView icon=new ImageView(this);icon.setImageDrawable(getDrawable(getApplicationInfo().icon));
        header.addView(icon,dp(43),dp(43));
        LinearLayout heading=stack();header.addView(heading);flex(heading,10);
        text(heading,"Bookmark Pocket",19,INK,true);
        text(heading,Lang.t("pixiv ブックマーク保存  •  非公式","pixiv bookmarks • Unofficial"),12,MUTED,false);gap(body,16);

        language=button(header,Lang.english?"日本語":"English",false,v->{
            prefs.edit().putBoolean("english",!Lang.english).apply();
            draft=new String[]{id.getText().toString(),tag.getText().toString(),start.getText().toString(),count.getText().toString()};
            prefs.edit().putInt("mode",mode.getCheckedRadioButtonId()-100).putBoolean("info",info.isChecked()).apply();
            recreate();
        });
        language.setLayoutParams(new LinearLayout.LayoutParams(dp(84),-2));
        LinearLayout user=card(Lang.t("1    pixiv アカウント","1    pixiv account"));
        LinearLayout auth=row(user);
        login=button(auth,Lang.t("ログイン","Sign in"),false,v->startActivityForResult(new Intent(this,Login.class),11));
        logout=button(auth,Lang.t("ログイン消去","Sign out"),false,v->clearSession());
        flex(login,0);flex(logout,8);gap(user,10);
        id=field(user,Lang.t("自分のユーザーID（数字）","Your numeric user ID"),prefs.getString("id",""),true);
        gap(user,5);text(user,Lang.t("プロフィールURLの /users/ に続く数字です。","Use the number after /users/ in your profile URL."),12,MUTED,false);

        LinearLayout dest=card(Lang.t("2    端末の保存先","2    Save location"));
        location=text(dest,"",14,MUTED,false);showFolder();gap(dest,8);
        folder=button(dest,Lang.t("フォルダを選択","Choose folder"),false,v->{
            Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            startActivityForResult(i,12);
        });

        LinearLayout options=card(Lang.t("3    保存する作品","3    Bookmarks"));
        mode=new RadioGroup(this);mode.setOrientation(LinearLayout.HORIZONTAL);options.addView(mode,-1,-2);
        String[] names={Lang.t("公開","Public"),Lang.t("非公開","Private"),Lang.t("両方","Both")};
        for(int i=0;i<3;i++){
            RadioButton r=new RadioButton(this);r.setId(100+i);r.setPadding(0,0,0,0);r.setText(names[i]);r.setTextColor(INK);r.setTextSize(Lang.english?12:14);
            mode.addView(r,new RadioGroup.LayoutParams(0,dp(48),1));
        }
        mode.check(100+prefs.getInt("mode",0));gap(options,5);
        tag=field(options,Lang.t("ブックマークタグ（空欄で全て）","Bookmark tag (blank for all)"),"",false);
        gap(options,8);
        preview=button(options,Lang.t("一覧の件数を確認","Check bookmark count"),false,v->begin(true));
        gap(options,12); LinearLayout labels=row(options);
        flex(text(labels,Lang.t("開始位置","Start at"),13,MUTED,true),0);flex(text(labels,Lang.t("作品数（0 で全件）","Works (0 for all)"),13,MUTED,true),8);
        gap(options,5);LinearLayout nums=row(options);
        start=field(nums,"1","1",true);count=field(nums,"3","3",true);
        flex(start,0);flex(count,8);gap(options,6);
        text(options,Lang.t("新しい順です。「両方」は公開・非公開それぞれに指定の件数を適用します。","Newest first. Both applies the limit separately to each list."),12,MUTED,false);
        info=new CheckBox(this); info.setText(Lang.t("作品ごとに情報を TXT で保存","Save one TXT file per work"));info.setTextColor(INK);
        info.setChecked(prefs.getBoolean("info",true));info.setMinHeight(dp(48));options.addView(info,-1,-2);
        text(options,Lang.t("複数枚の作品は全ページを原寸で保存。うごイラ、閲覧できない作品は除外します。","All pages are saved at original size. Animations and unavailable works are excluded."),12,MUTED,false);
        gap(options,10);
        artists=option(options,"artists",Lang.t("作者ごとにフォルダを作る","Create a folder for each artist"),false);
        titles=option(options,"titles",Lang.t("ファイル名に作品タイトルを付ける","Include the title in filenames"),true);
        TextView example=text(options,"",12,MUTED,false);
        Runnable refresh=()->example.setText((artists.isChecked()?"Artist (12345) / ":"")+"67890_p0"+(titles.isChecked()?" - "+Lang.t("作品名","Title"):"")+".jpg");
        artists.setOnCheckedChangeListener((v,checked)->refresh.run());
        titles.setOnCheckedChangeListener((v,checked)->refresh.run());
        refresh.run();
        gap(options,8);
        parallel=option(options,"parallel",Lang.t("2作品を同時にダウンロード","Download two works at a time"),false);
        text(options,Lang.t("オフなら1作品ずつ保存します。通信制限を受けた場合は停止します。","Leave off to download one at a time. Downloads stop if pixiv rate-limits requests."),12,MUTED,false);
        background=new CheckBox(this);background.setText(Lang.t("バックグラウンドで保存","Download in background"));
        background.setTextColor(INK);background.setMinHeight(dp(48));
        background.setChecked(prefs.getBoolean("background",false));options.addView(background,-1,-2);
        text(options,Lang.t("他のアプリの使用中や画面ロック中も続けます。通知から停止できます。通信量と電池残量にご注意ください。","Continue while using other apps or with the screen locked. Stop from the notification. Check data and battery use."),12,MUTED,false);
        background.setOnClickListener(v->{
            if(background.isChecked() && !Transfer.canNotify(this)){
                if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=0
                    && (!prefs.getBoolean("asked",false) || shouldShowRequestPermissionRationale(android.Manifest.permission.POST_NOTIFICATIONS))){
                    prefs.edit().putBoolean("asked",true).apply();
                    requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},43);
                }else notifySettings();
            } else rememberMode();
        });
        button(body,Lang.t("使い方とライセンス  ·  0.3.0","Help and license  ·  0.3.0"),false,v->about());gap(body,10);
        LinearLayout foot=stack();foot.setBackgroundColor(WHITE);foot.setPadding(dp(18),dp(8),dp(18),dp(12));root.addView(foot,-1,-2);
        status=text(foot,Lang.t("初回は 3 作品でお試しください。","Try three works first."),13,INK,false);
        bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);bar.setIndeterminate(true);
        bar.setVisibility(View.GONE);foot.addView(bar,-1,dp(7));gap(foot,6);
        action=button(foot,Lang.t("原寸で保存","Save originals"),true,v->{if(Transfer.active!=null)Transfer.cancel();else if(job!=null)stopJob();else begin(false);});
        Object prior=getLastNonConfigurationInstance();
        if(prior instanceof String[]){
            String[] f=(String[])prior;id.setText(f[0]);tag.setText(f[1]);start.setText(f[2]);count.setText(f[3]);
        }
        body.requestFocus();showRoot(root);
    }
    CheckBox option(LinearLayout parent,String key,String title,boolean initial){
        CheckBox toggle=new CheckBox(this);
        toggle.setText(title);toggle.setTextColor(INK);toggle.setMinHeight(dp(48));
        toggle.setChecked(prefs.getBoolean(key,initial));parent.addView(toggle,-1,-2);
        toggle.setOnClickListener(v->prefs.edit().putBoolean(key,toggle.isChecked()).apply());
        return toggle;
    }
    void rememberMode(){
        prefs.edit().putBoolean("background",background.isChecked()).apply();
    }
    void notifySettings(){
        background.setChecked(false);rememberMode();
        new AlertDialog.Builder(this).setTitle(Lang.t("通知の許可が必要です","Allow notifications"))
          .setMessage(Lang.t("進捗と停止ボタンを表示するため、通知を許可してからもう一度チェックしてください。","Enable notifications to see progress and the Stop button, then check this option again."))
          .setNegativeButton(Lang.t("戻る","Back"),null).setPositiveButton(Lang.t("通知設定","Settings"),(d,w)->{
              try{startActivity(new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                 .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,getPackageName()));}
              catch(ActivityNotFoundException e){status.setText(Lang.t("端末の設定からアプリの通知を許可してください。","Enable notifications in system settings."));}
          }).show();
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){
        super.onRequestPermissionsResult(code,permissions,results);
        if(code==43){
            boolean ok=results.length>0 && results[0]==0;
            background.setChecked(ok);rememberMode();
            status.setText(ok?Lang.t("バックグラウンド保存をオンにしました。","Background downloads enabled."):Lang.t("通知が許可されていないため、画面を開いて保存します。","Notifications are off. Keep this screen open."));
        }
    }
    @Override protected void onStart(){
        super.onStart();
        Transfer.screen=new java.lang.ref.WeakReference<>(this);
        Transfer.Session s=Transfer.active;
        if(s!=null){
            Engine.Options o=s.options;
            id.setText(o.id);tag.setText(o.tag);start.setText(String.valueOf(o.start));count.setText(String.valueOf(o.count));
            mode.check(100+o.mode);info.setChecked(o.info);background.setChecked(true);parallel.setChecked(o.parallel);artists.setChecked(o.artists);titles.setChecked(o.titles);
        }
        renderTransfer();
    }
    void renderTransfer(){
        Transfer.Session s=Transfer.active;
        if(s!=null){
            busy(true);
            action.setEnabled(!s.cancelling);status.setText(s.message);
        }else if(Transfer.result!=null && job==null && !clearing){
            busy(false);status.setText(Transfer.result);Transfer.result=null;
        }
    }
    void showFolder(){
        String title=Lang.t("内部ストレージに専用フォルダを作ってください。","Choose a dedicated folder in internal storage.");
        if(tree!=null) title=DocumentsContract.getTreeDocumentId(tree);
        location.setText(title);
    }
    protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(result!=RESULT_OK || data==null)return;
        if(code==11){
            String p=data.getStringExtra("profile");
            if(p!=null&&!p.isEmpty()&&id.length()==0)id.setText(p);
            status.setText(Lang.t("自分のユーザーIDと保存先を確認してください。","Check your ID and destination."));
        } else if(code==12&&data.getData()!=null){
            Uri next=data.getData();
            try{
                int flags=Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
                getContentResolver().takePersistableUriPermission(next,flags);
                if(tree!=null&&!tree.equals(next)) try{getContentResolver().releasePersistableUriPermission(tree,flags);}catch(Exception ignored){}
                tree=next;prefs.edit().putString("tree",tree.toString()).apply();showFolder();
                status.setText(Lang.t("保存先を設定しました。","Folder selected."));
            }catch(Exception e){status.setText(Lang.t("内部ストレージの別のフォルダを選んでください。","Choose a different folder in internal storage."));}
        }
    }
    void clearSession(){
        new AlertDialog.Builder(this).setMessage(Lang.t("このアプリ内のログイン情報とユーザーIDを消去します。保存済みの作品は残ります。","Clear this app’s sign-in data and user ID? Saved images will stay on your device."))
        .setNegativeButton(Lang.t("キャンセル","Cancel"),null).setPositiveButton(Lang.t("消去","Clear"),(d,w)->{
            clearing=true;busy(true);action.setEnabled(false);
            CookieManager.getInstance().removeAllCookies(ok->{
                CookieManager.getInstance().flush(); WebStorage.getInstance().deleteAllData();
                WebView empty=new WebView(this);empty.clearCache(true);empty.destroy();
                prefs.edit().remove("id").apply(); id.setText("");tag.setText("");clearing=false;busy(false);
                status.setText(Lang.t("アプリ内のログイン情報を消去しました。","Sign-in data cleared."));
            });
        }).show();
    }
    void busy(boolean value){
        for(View v:new View[]{id,tag,start,count,info,background,language,parallel,artists,titles,folder,login,logout,preview}) v.setEnabled(!value);
        for(int i=0;i<3;i++)mode.getChildAt(i).setEnabled(!value);
        action.setEnabled(true);action.setText(value?Lang.t("停止する","Stop"):Lang.t("原寸で保存","Save originals"));
        bar.setVisibility(value?View.VISIBLE:View.GONE);
        if(value && Transfer.active==null)getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    void begin(boolean previewOnly){
        if(clearing || Transfer.active!=null)return;
        Engine.Options o;
        try{
            o=new Engine.Options(id.getText().toString().trim(),tag.getText().toString().trim(),mode.getCheckedRadioButtonId()-100,
                 previewOnly?1:Integer.parseInt(start.getText().toString()),previewOnly?0:Integer.parseInt(count.getText().toString()),info.isChecked(),parallel.isChecked(),artists.isChecked(),titles.isChecked());
        }catch(IllegalArgumentException e){status.setText(Lang.t("数字のユーザーID、開始位置（1 以上）、作品数（0 以上）を確認してください。","Check your numeric user ID, start position (1 or higher) and number of works (0 or higher)."));return;}
        if(previewOnly){launch(o,true);return;}
        if(tree==null){status.setText(Lang.t("先に保存先を選択してください。","Choose a folder first."));return;}
        if(background.isChecked()&&!Transfer.canNotify(this)){notifySettings();return;}
        String scope=new String[]{Lang.t("公開","Public"),Lang.t("非公開","Private"),Lang.t("公開と非公開の各一覧","Public and private (each)")}[o.mode];
        String msg=Lang.english
            ? scope+" · Start at "+o.start+" · "+(o.count==0?"All remaining works":o.count+" works")
              +"\n\nExisting pages are skipped. Other apps may see the files.\n\n"
              +(background.isChecked()?"You can switch apps. Stop from the notification. ":"Keep this screen open. ")
              +"Large downloads may trigger rate limits."
            : scope+"の "+o.start+Lang.t(" 件目から","")+(o.count==0?"最後まで":o.count+" 作品")+"を対象にします。\n\n同じ作品ID・ページの保存済み画像をスキップします。保存先は他のアプリからも見える場合があります。\n\n"+(background.isChecked()?"保存中は他のアプリに切り替えられます。通知の「停止」で中断できます。":"保存中はこの画面を開いたままにしてください。")+"大量取得は利用制限の原因になります。";
        msg+="\n\n"+(o.parallel?Lang.t("同時に2作品","2 at a time"):Lang.t("1作品ずつ","1 at a time"))+" · "+(o.artists?Lang.t("作者別","Artist folders"):Lang.t("同じフォルダ","One folder"));
        new AlertDialog.Builder(this).setTitle(Lang.t("保存内容の確認","Confirm download")).setMessage(msg).setNegativeButton(Lang.t("戻る","Back"),null)
            .setPositiveButton(Lang.t("保存開始","Start"),(d,w)->launch(o,false)).show();
    }
    void launch(Engine.Options opt,boolean previewOnly){
        if(job!=null || clearing || Transfer.active!=null)return;
        prefs.edit().putString("id",opt.id).putInt("mode",opt.mode).putBoolean("info",opt.info).apply();
        if(!previewOnly && background.isChecked()){
            Transfer.start(this,opt,tree);return;
        }
        String ua=WebSettings.getDefaultUserAgent(this);
        status.setText(previewOnly?Lang.t("一覧の件数を確認中…","Checking bookmarks…"):Lang.t("保存先を確認中…","Checking folder…"));busy(true);
        job=new Thread(()->{
            Engine engine=null;
            String end=Lang.t("完了","Done");
            try{
                Remote client=new Remote(ua,opt.parallel);
                if(previewOnly){
                    end=Engine.totals(client,opt);
                } else {
                    engine=new Engine(client,new Folder(getContentResolver(),tree),
                    msg->runOnUiThread(()->{if(job!=null&&!job.isInterrupted())status.setText(msg);}),opt);
                    engine.run();
                }
            }catch(InterruptedException stopped){end=Lang.t("停止しました。","Stopped.");}
            catch(JSONException|ClassCastException bad){end=Lang.t("応答形式が異なります。ログイン状態を確認してください。","Unexpected response. Check your login.");}
            catch(SecurityException denied){end=Lang.t("保存先の権限を確認してください。","Check folder permissions.");}
            catch(Exception e){
                if(Thread.currentThread().isInterrupted())end=Lang.t("停止しました。","Stopped.");
                else if(e instanceof Engine.Notice)end=e.getMessage();
                else end=Lang.t("保存を中断しました。通信環境・空き容量・保存先を確認してください。","Download interrupted. Check your connection, storage and folder access.");
            }
            String finalText=end+(engine!=null?"\n"+engine.summary():"");
            runOnUiThread(()->{ job=null;if(!isDestroyed()){busy(false);status.setText(finalText);} });
        },"bookmarks");
        job.start();
    }
    void stopJob(){if(job!=null){job.interrupt();action.setEnabled(false);status.setText(Lang.t("停止中… 通信終了までお待ちください。","Stopping… Waiting for the current request."));}}
    protected void onStop(){
        if(Transfer.screen.get()==this)Transfer.screen.clear();
        stopJob();
        super.onStop();
    }
    void about(){
        String legal="";
        try(InputStream in=getAssets().open("PixivUtil2-LICENSE.txt"); Scanner scanner=new Scanner(in,"UTF-8")){
            legal=scanner.useDelimiter("\\A").next();
        }catch(Exception ignored){}
        new AlertDialog.Builder(this).setTitle("Bookmark Pocket  0.3.0").setMessage(
          Lang.t("PixivUtil2 のメニュー 6 を基にした非公式の Android 移植版です。\n\nログイン後、プロフィールを開いてから上の「戻る」を押すと、URL から ID を入力できる場合があります。必ずご自身の ID を確認してください。外部アカウント認証は未対応です。\n\n保存先直下と作者別フォルダの作品ID・ページが同じ画像をスキップします。保存済み画像の移動や改名はしません。内部ストレージの専用フォルダを使用してください。作品情報や画像は暗号化されません。\n\nログイン状態は端末内の WebView で管理し、一覧と作品情報の取得時に www.pixiv.net にのみ使用します。画像の保存元は i.pximg.net です。\n\n利用規約と作者の権利を尊重してご利用ください。\n\nhttps://github.com/Nandaka/PixivUtil2\n\n","Unofficial Android adaptation of PixivUtil2 bookmark mode 6.\n\nSign in to pixiv, visit your profile, then tap Back. Check your numeric ID. External sign-in providers are unsupported.\n\nSaved pages are identified by ID and page number in the chosen folder and artist subfolders. Existing files are never moved or renamed. Use a dedicated local folder. Saved images and metadata are unencrypted.\n\nThe WebView manages your session. Only www.pixiv.net receives cookies for bookmark and work requests. Original images come from i.pximg.net.\n\nRespect the site terms and artists’ rights.\n\nhttps://github.com/Nandaka/PixivUtil2\n\n")+legal).setPositiveButton(Lang.t("閉じる","Close"),null).show();
    }
}
