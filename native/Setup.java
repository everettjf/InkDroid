// SPDX-License-Identifier: GPL-3.0-or-later
package dev.inkdroid.nativehost;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import android.system.Os;
import android.system.OsConstants;
import java.io.*;
import java.nio.file.*;
import java.util.regex.*;

final class Setup {
    static final String PACKAGE="dev.inkdroid.mobile";
    private static final String READY="PW6-5.20.1-1.ready";

    static boolean ready(File root){
        return new File(root,READY).isFile() && new File(root,"runtime/libpw349.so").isFile();
    }

    // Match prepare.py's offline schema selection without distributing database files.
    static void database(File root,String schema)throws Exception {
        String sql=new String(Files.readAllBytes(new File(root,"usr/share/cc/"+schema+".sqls").toPath()),"UTF-8");
        Pattern include=Pattern.compile("^Create: (Entries|Collections|Series|Collation|CollectionsJournal|DeviceContentEntry|EntryUserAssociation):[0-9]+\\s*\\n");
        File file=new File(root,schema+".db");
        SQLiteDatabase.deleteDatabase(file);
        try(SQLiteDatabase db=SQLiteDatabase.openOrCreateDatabase(file,(SQLiteDatabase.CursorFactory)null)){
            for(String part:sql.split("\n--## ")){
                Matcher m=include.matcher(part);
                if(!m.find())continue;
                String statement=part.substring(m.end()).replaceAll("--[^\n]*","").trim();
                db.execSQL(statement.substring(0,statement.lastIndexOf(')')+1).replaceAll("(?i)COLLATE icu",""));
            }
            if(schema.equals("cc")){
                db.execSQL("ALTER TABLE Entries ADD COLUMN p_embeddedCdeKey");
                db.execSQL("CREATE UNIQUE INDEX local_location ON Entries(p_location)");
            }
        }
    }

    static synchronized void install(Context app,Uri local,Firmware.Status status)throws Exception {
        File root=app.getFilesDir();
        if(ready(root))return;
        if(Os.sysconf(OsConstants._SC_PAGESIZE)!=4096 || android.os.Process.is64Bit())
            throw new IOException("Requires ARM32 and 4 KiB memory pages");
        File ota=new File(root,"firmware.part");
        if(root.getUsableSpace()+ota.length()<2200L*1024*1024)
            throw new IOException("Free up at least 2.2 GiB and try again");
        Firmware f=new Firmware(root,status);
        if(local==null)f.download(ota);
        else {
            File candidate=new File(root,"local.tmp");
            try {
                status.show("Reading local firmware…","正在读取本地固件…","");
                try(InputStream in=app.getContentResolver().openInputStream(local);
                    OutputStream out=new FileOutputStream(candidate)){
                    if(in==null)throw new IOException("Cannot open file");
                    byte[] buf=new byte[131072];
                    long count=0;
                    for(int n;(n=in.read(buf))!=-1;){
                        count+=n;
                        if(count>Firmware.SIZE)throw new IOException("Choose PW6 5.20.1");
                        out.write(buf,0,n);
                    }
                }
                f.verify(candidate);
                Files.move(candidate.toPath(),ota.toPath(),StandardCopyOption.REPLACE_EXISTING);
            } finally {candidate.delete();}
        }
        if(local==null){
            try {f.verify(ota);} catch(IOException error){ota.delete();throw error;}
        }
        try(InputStream recipe=app.getAssets().open("recipe")){f.extract(ota,recipe);}
        status.show("Creating your library…","正在创建图书馆…","");
        database(root,"cc");
        database(root,"dcm");
        for(String marker:new String[]{"runtime.ready","resources.ready"})new File(root,marker).delete();
        Files.write(new File(root,READY).toPath(),Firmware.SHA.getBytes("US-ASCII"));
        ota.delete();
    }
}
