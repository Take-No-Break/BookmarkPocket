package dev.eric.bookmarks;
import org.junit.*;
import org.junit.runner.*;
import org.robolectric.*;
import org.robolectric.annotation.*;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="ja-rJP-w412dp-h892dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ScreenTest {
 @Test public void english()throws Exception{
    RuntimeEnvironment.getApplication().getSharedPreferences("local",0).edit().putBoolean("english",true).commit();
    Main a=Robolectric.buildActivity(Main.class).setup().get();
    Assert.assertEquals("Save originals",a.action.getText().toString());
    Assert.assertEquals("日本語",a.language.getText().toString());
    a.artists.performClick();a.parallel.performClick();a.titles.performClick();
    a.id.setText("10");a.tree=android.net.Uri.parse("content://test/tree/target");
    a.action.performClick();
    android.app.AlertDialog dlg=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
    Assert.assertEquals("Start",dlg.getButton(-1).getText().toString());
    dlg.dismiss();
    Main b=Robolectric.buildActivity(Main.class).setup().get();
    Assert.assertTrue(b.parallel.isChecked()&&b.artists.isChecked()&&!b.titles.isChecked());
    android.view.View root=a.getWindow().getDecorView();
    root.measure(android.view.View.MeasureSpec.makeMeasureSpec(1080,1073741824),android.view.View.MeasureSpec.makeMeasureSpec(2340,1073741824));
    root.layout(0,0,1080,2340);
    ((android.widget.ScrollView)a.body.getParent()).scrollTo(0,5000);
    android.graphics.Bitmap img=android.graphics.Bitmap.createBitmap(1080,2340,android.graphics.Bitmap.Config.ARGB_8888);
    root.draw(new android.graphics.Canvas(img));
    try(java.io.FileOutputStream fp=new java.io.FileOutputStream("english.png")){img.compress(android.graphics.Bitmap.CompressFormat.PNG,100,fp);}
 }
 @Test public void launch()throws Exception{
    Main a=Robolectric.buildActivity(Main.class).setup().get();
    Assert.assertFalse(a.parallel.isChecked());
    Assert.assertFalse(a.artists.isChecked());
    Assert.assertTrue(a.titles.isChecked());
    Assert.assertEquals("3", a.count.getText().toString());
    Assert.assertEquals(100,a.mode.getCheckedRadioButtonId());
    Assert.assertTrue(a.info.isChecked());
    android.view.View root=a.getWindow().getDecorView();
    root.measure(android.view.View.MeasureSpec.makeMeasureSpec(1080,1073741824),android.view.View.MeasureSpec.makeMeasureSpec(2340,1073741824));
    root.layout(0,0,1080,2340);
    android.graphics.Bitmap img=android.graphics.Bitmap.createBitmap(1080,2340,android.graphics.Bitmap.Config.ARGB_8888);
    root.draw(new android.graphics.Canvas(img));
    try(java.io.FileOutputStream fp=new java.io.FileOutputStream("screen.png")){img.compress(android.graphics.Bitmap.CompressFormat.PNG,100,fp);}
    a.action.performClick();
    Assert.assertTrue(a.status.getText().toString().contains("ユーザーID"));
    a.id.setText("123456");a.action.performClick();
    Assert.assertTrue(a.status.getText().toString().contains("保存先"));
    a.about();
    System.out.println("PASS: Activity setup, defaults, field validation and about dialog");
 }
}
