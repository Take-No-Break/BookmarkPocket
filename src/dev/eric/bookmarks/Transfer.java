package dev.eric.bookmarks;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.net.Uri;
import android.os.*;
import android.webkit.WebSettings;
import java.lang.ref.WeakReference;
import java.util.UUID;
import org.json.JSONException;

/** One user-requested download at a time. All session/UI state belongs to the main looper. */
public class Transfer extends Service {
    static final String CHANNEL="downloads", STOP="dev.eric.bookmarks.STOP";
    static final int NOTE=27;
    static final long MAX_MS=6*60*60*1000L;
    static final class Session {
        final String key=UUID.randomUUID().toString();
        final Engine.Options options;
        final Uri tree;
        String message=Lang.t("バックグラウンド保存を準備中…","Preparing background download…");
        boolean cancelling;
        Thread worker;
        Session(Engine.Options options,Uri tree){this.options=options;this.tree=tree;}
    }
    static Session active;
    static String result;
    static WeakReference<Main> screen=new WeakReference<>(null);
    static void publish(){
        Main ui=screen.get();
        if(ui!=null && !ui.isDestroyed())ui.renderTransfer();
    }
    static void start(Main ui, Engine.Options opt, Uri folder){
        if(active!=null)return;
        active=new Session(opt,folder);
        result=null;
        publish();
        try{
            ui.startForegroundService(new Intent(ui,Transfer.class).putExtra("key",active.key));
        }catch(RuntimeException unavailable){
            active=null;
            result=Lang.t("バックグラウンド保存を開始できません。アプリを開いて再試行するか、チェックを外してください。","Could not start. Reopen the app or turn off background downloads.");
            publish();
        }
    }
    static void cancel(){
        Session s=active;
        if(s==null || s.cancelling)return;
        s.cancelling=true;
        s.message=Lang.t("停止中… 通信終了までお待ちください。","Stopping… Waiting for the current request.");
        if(s.worker!=null)s.worker.interrupt();
        publish();
    }
    public static final class Cancel extends BroadcastReceiver {
        @Override public void onReceive(Context c,Intent intent){
            if(STOP.equals(intent.getAction()) && active!=null && active.key.equals(intent.getStringExtra("key"))) cancel();
        }
    }
    final Handler handler=new Handler(Looper.getMainLooper());
    final Runnable timeout=()->endEarly(Lang.t("保存時間の上限に達しました。同じ保存先で再実行できます。","Time limit reached. Run again with the same folder to continue."));
    Session current;
    NotificationManager nm;
    PowerManager.WakeLock lock;
    long lastNotice;
    @Override public IBinder onBind(Intent in){return null;}
    static boolean canNotify(Context context){
        NotificationManager m=context.getSystemService(NotificationManager.class);
        NotificationChannel ch=m.getNotificationChannel(CHANNEL);
        return m.areNotificationsEnabled() && (ch==null || ch.getImportance()!=NotificationManager.IMPORTANCE_NONE);
    }
    Notification notice(Session s,String value,boolean running){
        int flags=PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE;
        PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,Main.class)
             .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),flags);
        Notification.Builder b=new Notification.Builder(this,CHANNEL)
          .setSmallIcon(android.R.drawable.stat_sys_download_done)
          .setContentTitle(running?Lang.t("Bookmark Pocket  •  保存中","Bookmark Pocket  •  Downloading"):Lang.t("Bookmark Pocket  •  保存結果","Bookmark Pocket  •  Download result"))
          .setContentText(value.replace('\n',' ')).setStyle(new Notification.BigTextStyle().bigText(value))
          .setVisibility(Notification.VISIBILITY_PRIVATE).setOnlyAlertOnce(true).setShowWhen(false)
          .setContentIntent(open).setOngoing(running).setAutoCancel(!running);
        if(running){
            Intent stop=new Intent(this,Cancel.class).setAction(STOP).putExtra("key",s.key)
                .setData(Uri.parse("bookmarkpocket:stop/"+s.key));
            b.addAction(new Notification.Action.Builder(null,Lang.t("停止","Stop"),PendingIntent.getBroadcast(this,1,stop,flags)).build());
            if(Build.VERSION.SDK_INT>=31)b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        }
        return b.build();
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(current!=null)return START_NOT_STICKY;
        Session s=active;
        if(s==null || intent==null || !s.key.equals(intent.getStringExtra("key"))){
            stopSelf(startId);return START_NOT_STICKY;
        }
        current=s;
        try{
            nm=getSystemService(NotificationManager.class);
            nm.createNotificationChannel(new NotificationChannel(CHANNEL,Lang.t("保存の進捗と結果","Download progress and results"),NotificationManager.IMPORTANCE_LOW));
            nm.cancel(NOTE+1);
            startForeground(NOTE,notice(s,s.message,true),ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            if(s.cancelling){finish(s,Lang.t("停止しました。","Stopped."));return START_NOT_STICKY;}
            if(!canNotify(this)){finish(s,Lang.t("通知を許可するか、バックグラウンド保存をオフにしてください。","Allow notifications or disable background downloads."));return START_NOT_STICKY;}
            lock=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"BookmarkPocket:Download");
            lock.acquire(MAX_MS);
            handler.postDelayed(timeout,MAX_MS);
            final String agent=WebSettings.getDefaultUserAgent(this);
            s.worker=new Thread(()->runTransfer(s,agent),"bookmark-transfer");
            s.worker.start();
        }catch(RuntimeException error){
            finish(s,Lang.t("バックグラウンド保存を開始できません。通知と端末の設定を確認してください。","Cannot start. Check notification and device settings."));
        }
        return START_NOT_STICKY;
    }
    Engine createEngine(Session s,String agent,Engine.Listener listener)throws Exception{
        return new Engine(new Remote(agent,s.options.parallel),new Folder(getContentResolver(),s.tree),listener,s.options);
    }
    void runTransfer(Session s,String agent){
        Engine engine=null;
        String end=Lang.t("保存完了","Download complete");
        try{
            engine=createEngine(s,agent,msg->handler.post(()->progress(s,msg)));
            engine.run();
        }catch(InterruptedException e){end=Lang.t("停止しました。","Stopped.");}
        catch(JSONException|ClassCastException bad){end=Lang.t("応答形式が異なります。ログイン状態を確認してください。","Unexpected response. Check your login.");}
        catch(SecurityException e){end=Lang.t("保存先の権限を確認してください。","Check folder permissions.");}
        catch(Engine.Notice e){end=e.getMessage();}
        catch(Exception e){end=Lang.t("保存を中断しました。通信環境・空き容量・保存先を確認してください。","Download interrupted. Check your connection, storage and folder access.");}
        final String summary=engine==null?"":"\n"+engine.summary();
        final String outcome=end;
        handler.post(()->finish(s,(s.cancelling?Lang.t("停止しました。","Stopped."):outcome)+summary));
    }
    void progress(Session s,String msg){
        if(s!=current || s.cancelling)return;
        s.message=msg;
        publish();
        long now=SystemClock.elapsedRealtime();
        if(now-lastNotice>=1500){
            lastNotice=now;
            try{nm.notify(NOTE,notice(s,msg,true));}catch(RuntimeException ignored){}
        }
    }
    void release(){
        handler.removeCallbacks(timeout);
        if(lock!=null && lock.isHeld())lock.release();
        lock=null;
    }
    void finish(Session s,String message){
        if(s!=current)return;
        current=null;
        release();
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
        if(s==active){
            active=null;
            result=message;
            publish();
            try{nm.notify(NOTE+1,notice(s,message,false));}catch(RuntimeException ignored){}
        }
    }
    void endEarly(String reason){
        Session s=current;
        if(s==null){stopSelf();return;}
        s.cancelling=true;
        if(s.worker!=null)s.worker.interrupt();
        finish(s,reason);
    }
    @Override public void onTimeout(int startId,int type){endEarly(Lang.t("Android の制限時間で停止しました。同じ保存先で再実行できます。","Android time limit reached. Run again with the same folder."));}
    @Override public void onDestroy(){
        if(current!=null)endEarly(Lang.t("バックグラウンド保存が中断されました。","Background download interrupted."));
        release();
        super.onDestroy();
    }
}
