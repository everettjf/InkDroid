// SPDX-License-Identifier: GPL-3.0-or-later
package dev.inkdroid.nativehost;

import android.content.ContentValues;
import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.*;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.UUID;

// Only local, unencrypted MOBI6/7 files. Keep the original filename out of
// guest paths and LIPC messages. The internal title is for display only.
final class Library {
    private final Context app;
    private final File dir,books;
    Library(Context app) {
        this.app=app;
        dir=new File(app.getFilesDir(),"offline");
        books=new File(app.getFilesDir(),"mnt/us/documents");
    }
    void prepare() throws IOException {
        dir.mkdirs();
        books.mkdirs();
        for(String name:new String[]{"cc.db","dcm.db"}) {
            File dest=new File(dir,name);
            if(dest.exists())continue;
            File tmp=File.createTempFile("empty",".db",dir);
            try(InputStream in=Setup.PACKAGE.equals(app.getPackageName())?new FileInputStream(new File(app.getFilesDir(),name)):app.getAssets().open(name)) {
                Files.copy(in,tmp.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                Files.move(tmp.toPath(),dest.toPath());
            } finally { tmp.delete(); }
        }
        // Offline KPP checks the migration queue even with no cloud account.
        try(SQLiteDatabase db=open()){
            db.execSQL("CREATE TABLE IF NOT EXISTS Locale(locale)");
            db.execSQL("INSERT INTO Locale SELECT 'C' WHERE NOT EXISTS(SELECT 1 FROM Locale)");
            db.execSQL("CREATE TABLE IF NOT EXISTS MigrationConfig(setting TEXT PRIMARY KEY NOT NULL,value INTEGER DEFAULT 0)");
            db.execSQL("INSERT OR IGNORE INTO MigrationConfig VALUES ('migrationVersion',4),('isAuditLogEnabled',0),('areAuditLogTriggersSuppressed',0),('dbCreatedWithAuditLogOn',0)");
            db.execSQL("CREATE TABLE IF NOT EXISTS AuditLog(id INTEGER PRIMARY KEY, changeType, externalId, status, retries, requestType, creationTime, version, statusPriority, j_mergeChanges, row_deleted, changeTypePriority)");
        }
    }
    private SQLiteDatabase open(){
        return SQLiteDatabase.openDatabase(new File(dir,"cc.db").getPath(),null,
                SQLiteDatabase.OPEN_READWRITE|SQLiteDatabase.NO_LOCALIZED_COLLATORS);
    }

    static String title(File book) throws IOException {
        try(RandomAccessFile in=new RandomAccessFile(book,"r")) {
            in.seek(60);
            if(in.readLong()!=0x424f4f4b4d4f4249L)throw invalid();
            in.seek(76);
            int records=in.readUnsignedShort();
            long start=Integer.toUnsignedLong(in.readInt());
            in.readInt();
            long end=Integer.toUnsignedLong(in.readInt());
            if(records<2 || start<78+8L*records || end>in.length() || end-start<116)throw invalid();
            in.seek(start);
            int compression=in.readUnsignedShort();
            if(compression!=1 && compression!=2 && compression!=17480)throw invalid();
            in.seek(start+12);
            if(in.readUnsignedShort()!=0)throw new IOException("Encrypted books are unsupported");
            in.seek(start+16);
            if(in.readInt()!=0x4d4f4249)throw invalid();
            long header=Integer.toUnsignedLong(in.readInt());
            in.seek(start+28);
            int encoding=in.readInt();
            in.seek(start+36);
            int version=in.readInt();
            if(version<6 || version>7)throw invalid();
            in.seek(start+84);
            long pos=Integer.toUnsignedLong(in.readInt());
            int size=in.readInt();
            if(header<84 || pos<header+16 || size<1 || size>4096 || start+pos+size>end)throw invalid();
            byte[] data=new byte[size];
            in.seek(start+pos);
            in.readFully(data);
            String title=new String(data,encoding==1252?Charset.forName("windows-1252"):StandardCharsets.UTF_8)
                .replaceAll("\\p{Cntrl}"," ").trim();
            if(title.isEmpty())throw invalid();
            return title;
        } catch(EOFException e) { throw invalid(); }
    }

    private static IOException invalid(){
        return new IOException("Choose an unencrypted MOBI6/7 book (.mobi or .azw)");
    }

    String add(Uri source) throws Exception {
        prepare();
        File temp=File.createTempFile("import",".part",books);
        try {
            MessageDigest digest=MessageDigest.getInstance("SHA-256");
            try(InputStream in=app.getContentResolver().openInputStream(source);
                OutputStream out=new FileOutputStream(temp)){
                if(in==null)throw new IOException("Unable to read document");
                byte[] data=new byte[65536];
                long count=0;
                for(int n;(n=in.read(data))!=-1;){
                    count+=n;
                    if(count>128L*1024*1024)throw new IOException("Maximum book size is 128 MiB");
                    out.write(data,0,n);
                    digest.update(data,0,n);
                }
            }
            String title=title(temp);
            String id=UUID.nameUUIDFromBytes(digest.digest()).toString();
            String key=id.replace("-","");
            File dest=new File(books,key+".azw");
            boolean created=!dest.isFile();
            if(created)Files.move(temp.toPath(),dest.toPath());
            try {
                Files.createDirectories(new File(books,key+".sdr").toPath());
                index(id,key,title,dest.length());
            } catch(Exception e) {
                if(created)dest.delete();
                throw e;
            }
            return title;
        } finally { temp.delete(); }
    }
    // The Kindle catalog is a presentation cache. Never restore from its
    // rounded percentage. KPP emits MOBI byte positions, independent of font size.
    void refreshProgress() {
        File[] positions=dir.listFiles((base,name)->name.matches("(InkDroid|[a-f0-9]{32})[.]azw[.]pos"));
        if(positions==null || positions.length==0)return;
        try(SQLiteDatabase db=open()){
            db.beginTransaction();
            try{
                for(File progress:positions){
                    String file=progress.getName().replace(".pos","");
                    try(RandomAccessFile book=new RandomAccessFile(new File(books,file),"r")){
                        if(progress.length()>10)continue;
                        long pos=Long.parseLong(new String(Files.readAllBytes(progress.toPath()),StandardCharsets.US_ASCII));
                        book.seek(78);
                        book.seek(Integer.toUnsignedLong(book.readInt())+4);
                        long length=Integer.toUnsignedLong(book.readInt());
                        if(pos<1 || pos>length)continue;
                        db.execSQL("UPDATE Entries SET p_percentFinished=?,p_lastAccessedPosition=? WHERE p_location=?",
                            new Object[]{Math.min(100,Math.round(100.0*pos/length)),Long.toString(pos),"/mnt/us/documents/"+file});
                    } catch(IOException|NumberFormatException ignored){ /* Keep the remaining books usable. */ }
                }
                db.setTransactionSuccessful();
            }finally{db.endTransaction();}
        }
    }

    void sample() throws Exception {
        prepare();
        File sample=new File(books,"InkDroid.azw");
        index("b713fb7d-fc8f-4a96-b2fe-c21a3dc08805","InkDroid",title(sample),sample.length());
    }
    private void index(String id,String key,String title,long bytes) throws Exception {
        ContentValues row=new ContentValues();
        row.put("p_uuid",id);
        row.put("p_type","Entry:Item");
        row.put("p_location","/mnt/us/documents/"+key+".azw");
        row.put("p_cdeKey",key.equals("InkDroid")?"INKDROID01":key);
        row.put("p_cdeType","PDOC");
        row.put("p_mimeType","application/x-mobipocket-ebook");
        row.put("p_titles_0_nominal",title);
        row.put("p_titles_0_collation",title);
        row.put("p_titleCount",1);
        row.put("j_titles",new JSONArray().put(new JSONObject().put("nominal",title).put("collation",title)).toString());
        row.put("j_credits","[]");
        row.put("j_collections","[]");
        row.put("p_diskUsage",bytes);
        row.put("p_contentSize",bytes);
        long now=System.currentTimeMillis()/1000;
        for(String name:new String[]{"lastAccess","modificationTime","purchaseDate","lastOpenTime"})
            row.put("p_"+name,now);
        for(String name:new String[]{"isArchived","isDRMProtected","isDownloading","isUpdateAvailable",
                "percentFinished","contentState","isTestData","readState","creditCount","collectionCount"})
            row.put("p_"+name,0);
        for(String name:new String[]{"isVisibleInHome","isLatestItem","isProcessed"})row.put("p_"+name,1);
        try(SQLiteDatabase db=open()){
            try(android.database.Cursor found=db.query("Entries",new String[]{"p_uuid"},"p_uuid=?",
                    new String[]{id},null,null,null)){
                if(found.moveToFirst())return;
            }
            db.insertOrThrow("Entries",null,row);
        }
    }
}
