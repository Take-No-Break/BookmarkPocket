package dev.eric.bookmarks;

import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import java.io.*;
import java.util.*;
import java.util.regex.Matcher;

final class Folder implements Engine.Store {
    private final ContentResolver cr;
    private final Uri tree, parent;
    private final Set<String> files=new HashSet<>(), reserved=new HashSet<>();
    private final Map<String,Uri> artists=new HashMap<>();
    private static final String[] COLUMNS={Document.COLUMN_DISPLAY_NAME,Document.COLUMN_MIME_TYPE,Document.COLUMN_DOCUMENT_ID};
    Folder(ContentResolver c,Uri tree)throws Exception{
        this.tree=tree;cr=c;
        parent=DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));
        index(parent,true);
    }
    static String artistKey(String folder){
        Matcher m=Names.ARTIST.matcher(folder);
        return m.matches()?m.group(1):folder;
    }
    private void index(Uri dir,boolean root)throws Exception{
        Uri kids=DocumentsContract.buildChildDocumentsUriUsingTree(tree,DocumentsContract.getDocumentId(dir));
        List<Uri> scan=new ArrayList<>();
        try(Cursor rows=cr.query(kids,COLUMNS,null,null,null)){
            if(rows==null)throw new Engine.Notice(Lang.t("フォルダを選び直してください。","Please select your folder again."));
            while(rows.moveToNext()){
                Engine.active();
                String name=rows.getString(0);
                if(name==null)continue;
                if(Document.MIME_TYPE_DIR.equals(rows.getString(1))){
                    if(root && (Names.ARTIST.matcher(name).matches()||name.equals("Unknown artist"))){
                        Uri child=DocumentsContract.buildDocumentUriUsingTree(tree,rows.getString(2));
                        artists.put(artistKey(name),child);scan.add(child);
                    }
                }else files.add(Names.key(name));
            }
        }
        for(Uri child:scan){Engine.active();index(child,false);}
    }
    private synchronized Uri directory(String name)throws Exception{
        if(name.isEmpty())return parent;
        if(!Names.ARTIST.matcher(name).matches()&&!name.equals("Unknown artist"))throw new IOException();
        String key=artistKey(name);
        Uri dest=artists.get(key);
        if(dest==null){
            dest=DocumentsContract.createDocument(cr,parent,Document.MIME_TYPE_DIR,name);
            if(dest==null)throw new Engine.Notice(Lang.t("作者フォルダを作成できません。","Could not create the artist folder."));
            artists.put(key,dest);
        }
        return dest;
    }
    public synchronized boolean exists(String name){return files.contains(Names.key(name));}
    public void save(String path,Engine.Writer writer)throws Exception{
        Engine.active();
        int cut=path.lastIndexOf('/');
        String name=path.substring(cut+1),key=Names.key(name);
        synchronized(this){if(files.contains(key)||!reserved.add(key))return;}
        Uri temp=null;
        try{
            Uri dir=directory(cut<0?"":path.substring(0,cut));
            Engine.active();
            temp=DocumentsContract.createDocument(cr,dir,"application/octet-stream","BP-"+UUID.randomUUID()+".part");
            if(temp==null) throw new Engine.Notice(Lang.t("ファイルを作成できません。","Could not create the file."));
            try(OutputStream out=cr.openOutputStream(temp,"w")){
                if(out==null) throw new Engine.Notice(Lang.t("書き込みできません。","Cannot write to this folder."));
                writer.write(out);
            }
            Engine.active();
            Uri done=DocumentsContract.renameDocument(cr,temp,name);
            if(done==null)throw new Engine.Notice(Lang.t("保存先で名前を変更できません。内部ストレージを選んでください。","Cannot rename files here. Choose internal storage."));
            temp=null;
            synchronized(this){files.add(key);}
        }finally{
            if(temp!=null)try{DocumentsContract.deleteDocument(cr,temp);}catch(Exception ignored){}
            synchronized(this){reserved.remove(key);}
        }
    }
}
