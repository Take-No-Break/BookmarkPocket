package dev.eric.bookmarks;

import android.database.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=35)
public class FolderTest {
    static final String HOST="example.documents";
    static class Files extends ContentProvider {
        final Map<String,String> items=new HashMap<>();
        public boolean onCreate(){return true;}
        public String getType(Uri uri){return null;}
        public Uri insert(Uri uri,ContentValues v){throw new AssertionError();}
        public int delete(Uri uri,String f,String[] args){throw new AssertionError();}
        public int update(Uri uri,ContentValues v,String f,String[] args){throw new AssertionError();}
        public synchronized Cursor query(Uri uri,String[] cols,String f,String[] args,String sort){
            MatrixCursor rows=new MatrixCursor(cols);
            String parent=DocumentsContract.getDocumentId(uri)+"/";
            for(String key:items.keySet())if(key.startsWith(parent)){
                String child=key.substring(parent.length());
                if(!child.contains("/"))rows.addRow(new Object[]{child,items.get(key),key});
            }
            return rows;
        }
        public synchronized Bundle call(String method,String arg,Bundle args){
            Uri target=args.getParcelable("uri",Uri.class);
            String path=DocumentsContract.getDocumentId(target);
            String name=args.getString(Document.COLUMN_DISPLAY_NAME);
            String out;
            if(method.endsWith("createDocument")){
                out=path+"/"+name;
                assertFalse(items.containsKey(out));
                items.put(out,args.getString(Document.COLUMN_MIME_TYPE));
            }else if(method.endsWith("renameDocument")){
                out=path.substring(0,path.lastIndexOf('/')+1)+name;
                assertFalse(items.containsKey(out));items.put(out,items.remove(path));
            }else if(method.endsWith("deleteDocument")){
                items.remove(path);return Bundle.EMPTY;
            }else throw new AssertionError(method);
            Bundle result=new Bundle();
            result.putParcelable("uri",DocumentsContract.buildDocumentUriUsingTree(target,out));
            return result;
        }
        public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
            return ParcelFileDescriptor.open(new File(getContext().getCacheDir(),UUID.randomUUID().toString()),
                ParcelFileDescriptor.MODE_CREATE|ParcelFileDescriptor.MODE_WRITE_ONLY);
        }
    }
    @Test public void artistDirectories()throws Exception{
        Files provider=new Files();
        android.content.pm.ProviderInfo info=new android.content.pm.ProviderInfo();
        info.authority=HOST;
        provider.attachInfo(RuntimeEnvironment.getApplication(),info);
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal(HOST,provider);
        ContentResolver cr=RuntimeEnvironment.getApplication().getContentResolver();
        Uri root=DocumentsContract.buildTreeDocumentUri(HOST,"root");
        provider.items.put("root/120_p0.png","image/png");
        Folder f=new Folder(cr,root);
        assertTrue(f.exists("120_p0 - title.png"));
        ExecutorService pool=Executors.newFixedThreadPool(2);
        try{
            Future<?> a=pool.submit(()->{f.save("Doe (5)/121_p0 - Sun.jpg",o->o.write(1));return null;});
            Future<?> b=pool.submit(()->{f.save("Doe (5)/122_p0 - Moon.jpg",o->o.write(1));return null;});
            a.get(4,TimeUnit.SECONDS);b.get(4,TimeUnit.SECONDS);
        }finally{pool.shutdownNow();}
        assertTrue(provider.items.containsKey("root/Doe (5)/121_p0 - Sun.jpg"));
        assertTrue(provider.items.containsKey("root/Doe (5)/122_p0 - Moon.jpg"));
        Folder again=new Folder(cr,root);
        assertTrue(again.exists("121_p0.jpg"));
        again.save("122_p0.jpg",o->{throw new AssertionError();});
        again.save("New (5)/123_p0.png",o->o.write(9));
        assertTrue(provider.items.containsKey("root/Doe (5)/123_p0.png"));
        try{again.save("Doe (5)/124_p0.png",o->{throw new IOException();});fail();}catch(IOException expected){}
        assertEquals(5,provider.items.size());
    }
}
