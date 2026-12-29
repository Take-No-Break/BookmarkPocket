package dev.eric.bookmarks;
import org.junit.*;
import static org.junit.Assert.*;
import org.junit.runner.*;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.*;
import android.app.*;
import android.content.*;
import android.os.*;
import android.net.Uri;
import org.json.*;
import java.io.*;
import java.util.concurrent.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="ja-rJP-w412dp-h892dp-420dpi")
public class BackgroundTest {
    public static class Sample extends Transfer implements Engine.Client,Engine.Store{
        CountDownLatch started=new CountDownLatch(1), allow=new CountDownLatch(1);
        volatile int writes=0;
        @Override Engine createEngine(Session s,String agent,Engine.Listener listener){
            return new Engine(this,this,listener,s.options);
        }
        public boolean exists(String name){return false;}
        public void save(String name,Engine.Writer writer)throws Exception{
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            writer.write(out);
            writes++;
        }
        public Object get(String p)throws Exception{
            if(p.contains("/bookmarks?")){
                started.countDown();
                allow.await(10,TimeUnit.SECONDS);
                return new JSONObject("{\"works\":[{\"id\":\"501\",\"pageCount\":1}],\"total\":1}");
            }
            return new JSONObject("{\"urls\":{\"original\":\"https://i.pximg.net/img-original/501_p0.jpg\"},\"pageCount\":1}");
        }
        public void image(String url,OutputStream out)throws Exception{out.write(42);}
    }
    @Test public void switchAndFinish() throws Exception{scenario(0);}
    @Test public void notificationCancel() throws Exception{scenario(1);}
    @Test public void timeout() throws Exception{scenario(2);}
    @Test public void recreateAndStop() throws Exception{scenario(3);}
    void scenario(int op)throws Exception{
        ActivityController<Main> screen=Robolectric.buildActivity(Main.class).setup();
        Main a=screen.get();
        Shadows.shadowOf(a.getApplication()).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS,android.Manifest.permission.WAKE_LOCK);
        NotificationManager nm=a.getSystemService(NotificationManager.class);
        Shadows.shadowOf(nm).setNotificationsEnabled(true);
        assertFalse(a.background.isChecked());
        a.background.performClick();
        assertTrue(a.background.isChecked());
        a.tree=Uri.parse("content://test/tree/target");
        a.id.setText("12345");a.info.setChecked(false);
        a.action.performClick();
        org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog().getButton(-1).performClick();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        Transfer.Session task=Transfer.active;
        assertNotNull(task);
        Intent in=Shadows.shadowOf(a.getApplication()).getNextStartedService();
        assertEquals(Transfer.class.getName(),in.getComponent().getClassName());
        ServiceController<Sample> ctl=Robolectric.buildService(Sample.class).create();
        Sample service=ctl.get();
        service.onStartCommand(in,0,1);
        assertNotNull("Service failed to start: "+a.status.getText(),task.worker);
        assertTrue(service.started.await(3,TimeUnit.SECONDS));
        screen.pause().stop();
        assertTrue(task.worker.isAlive());
        assertFalse(task.worker.isInterrupted());
        assertTrue(service.lock.isHeld());
        Notification n=service.notice(task,"test",true);
        assertEquals("停止",n.actions[0].title);
        assertFalse(n.actions[0].actionIntent.isActivity());
        if(op==1){
            Intent stop=Shadows.shadowOf(n.actions[0].actionIntent).getSavedIntent();
            assertEquals(Transfer.Cancel.class.getName(),stop.getComponent().getClassName());
            new Transfer.Cancel().onReceive(a,stop);
        }
        if(op==3){
            screen.destroy();
            screen=Robolectric.buildActivity(Main.class).setup();
            a=screen.get();
            assertEquals("停止する",a.action.getText().toString());
            assertFalse(a.folder.isEnabled());
            assertEquals("12345",a.id.getText().toString());
            a.action.performClick();
            screen.pause().stop();
        }
        if(op==2) service.onTimeout(1,1);
        if(op==0) service.allow.countDown();
        task.worker.join(3000);
        assertFalse(task.worker.isAlive());
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertEquals(op==0?1:0,service.writes);
        assertNull(Transfer.active);
        assertNull(service.lock);
        screen.restart().start().resume();
        assertEquals("原寸で保存",a.action.getText().toString());
        assertTrue(a.status.getText().toString(),a.status.getText().toString().contains(op==0?"保存 1 枚":op!=2?"停止しました":"制限時間"));
        ctl.destroy();screen.pause().stop().destroy();
    }
}
