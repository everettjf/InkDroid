// SPDX-License-Identifier: GPL-3.0-or-later
package dev.inkdroid.nativehost;

import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.security.*;
import java.util.zip.*;

/** Pinned PW6 5.20.1 only. No path or executable metadata comes from the network. */
final class Firmware {
    static final String URL_BIN="https://s3.amazonaws.com/firmwaredownloads/update_kindle_all_new_paperwhite_12th_5.20.1.bin";
    static final String CDN="https://d1s31zyz7dcc2d.cloudfront.net/2026/9/24/99ba95f8-709e-4ed4-91bd-298d7a1a64e4/update-J2001-bellatrix4_sangria-050-fwo_4893900050.bin";
    static final long SIZE=411848917L;
    static final String SHA="2720e427a5d2ea55fb534f85bf2b3a27cec6ee8da6895e81acdd1d00ef1d313c";
    private static final int BUFFER=128*1024;
    interface Status { void show(String english,String chinese,String detail) throws IOException; }
    private final Status status;
    private final File root;
    private final byte[] buffer=new byte[BUFFER];

    Firmware(File root, Status status){this.root=root;this.status=status;}

    static String hex(byte[] hash){
        StringBuilder s=new StringBuilder();
        for(byte b:hash)s.append(Integer.toHexString(256+(b&255)).substring(1));
        return s.toString();
    }
    void download(File file) throws Exception {
        try { downloadFrom(CDN,file); }
        catch(IOException error){
            if(error instanceof InterruptedIOException && !(error instanceof SocketTimeoutException))throw error;
            status.show("Retrying with Amazon S3…","正在通过亚马逊 S3 重试…","");
            downloadFrom(URL_BIN,file);
        }
    }
    private void downloadFrom(String url,File file) throws IOException {
        long offset=file.length();
        if(offset>SIZE){Files.delete(file.toPath());offset=0;}
        if(offset==SIZE)return;
        status.show("Connecting to Amazon…","正在连接亚马逊…","\nKindle Paperwhite · 5.20.1");
        HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();
        try {
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(20000);
            c.setReadTimeout(30000);
            c.setRequestProperty("Accept-Encoding","identity");
            if(offset!=0)c.setRequestProperty("Range","bytes="+offset+"-");
            int code=c.getResponseCode();
            if(code==200)offset=0;
            else if(code!=206 || !("bytes "+offset+"-"+(SIZE-1)+"/"+SIZE).equals(c.getHeaderField("Content-Range")))
                throw new IOException("Amazon HTTP "+code);
            if(c.getContentLengthLong()!=SIZE-offset)throw new IOException("Unexpected firmware size");
            try(InputStream in=c.getInputStream(); OutputStream out=new FileOutputStream(file,offset>0)){
                long last=0,start=System.nanoTime(),initial=offset;
                while(offset<SIZE){
                    int n=in.read(buffer,0,(int)Math.min(buffer.length,SIZE-offset));
                    if(n<0)throw new EOFException("Incomplete download");
                    out.write(buffer,0,n);
                    offset+=n;
                    if(System.nanoTime()-last>500000000L || offset==SIZE){
                        last=System.nanoTime();
                        long rate=(offset-initial)*1000000000L/Math.max(1,last-start)/1024;
                        status.show("Downloading from Amazon","正在从亚马逊下载","\n"+(offset>>20)+" / 393 MiB · "+offset*100/SIZE+"%\n"+rate+" KiB/s");
                    }
                }
            }
        } finally { c.disconnect(); }
    }

    void verify(File file) throws Exception {
        status.show("Verifying firmware…","正在校验固件…","");
        MessageDigest digest=MessageDigest.getInstance("SHA-256");
        try(InputStream in=new FileInputStream(file)){
            for(int n;(n=in.read(buffer))!=-1;)digest.update(buffer,0,n);
        }
        if(file.length()!=SIZE || !SHA.equals(hex(digest.digest())))
            throw new IOException("Firmware SHA-256 mismatch");
    }

    // FB03 recovery transport byte encoding, as documented by KindleTool.
    private static final class Recovery extends FilterInputStream {
        Recovery(InputStream in){super(in);}
        private static int unpack(int b){return (((b<<4)|(b>>>4))&255)^0xa7;}
        public int read() throws IOException {int b=in.read();return b<0?-1:unpack(b);}
        public int read(byte[] b,int off,int len)throws IOException {
            int n=in.read(b,off,len);
            for(int i=off;i<off+n;i++)b[i]=(byte)unpack(b[i]&255);
            return n;
        }
    }

    private void image(File ota,File image) throws Exception {
        status.show("Unpacking Kindle software…","正在解包 Kindle 固件…","");
        try(FileInputStream src=new FileInputStream(ota)){
            src.getChannel().position(131392);
            try(DataInputStream tar=new DataInputStream(new GZIPInputStream(new Recovery(src),BUFFER))){
                byte[] header=new byte[512];
                while(true){
                    tar.readFully(header);
                    String name=new String(header,0,100,"US-ASCII").trim();
                    if(name.isEmpty())throw new IOException("Missing rootfs");
                    if(name.equals("rootfs.img.gz")||name.equals("./rootfs.img.gz"))break;
                    long size=Long.parseLong(new String(header,124,12,"US-ASCII").trim(),8);
                    for(long left=(size+511)&~511L;left>0;){
                        int n=tar.read(buffer,0,(int)Math.min(left,BUFFER));
                        if(n<0)throw new EOFException();
                        left-=n;
                    }
                }
                MessageDigest md=MessageDigest.getInstance("SHA-256");
                try(InputStream gz=new GZIPInputStream(tar,BUFFER);
                    OutputStream out=new DigestOutputStream(new FileOutputStream(image),md)){
                    long size=0;
                    for(int n;(n=gz.read(buffer))!=-1;){
                        out.write(buffer,0,n);
                        if((size>>23)!=((size+n)>>23))status.show("Unpacking Kindle software","正在解包 Kindle 固件","\n"+((size+n)>>20)+" / 768 MiB");
                        size+=n;
                    }
                }
                if(!hex(md.digest()).equals("17638e0a6903294f33478e50f47173704cb04a7b7d238c065f414a733d857d89"))
                    throw new IOException("Root filesystem mismatch");
            }
        }
    }

    private File expand(String name) throws Exception {
        File source=new File(root,name), expanded=new File(root,name+".data");
        Inflater z=new Inflater();
        byte[] block=new byte[BUFFER];
        try(FileInputStream in=new FileInputStream(source); OutputStream out=new FileOutputStream(expanded)){
            in.getChannel().position(96);
            int end=0;
            while(true){
                if(z.needsInput()){
                    int n=in.read(buffer);
                    if(n<0)break;
                    end=n;
                    z.setInput(buffer,0,n);
                }
                int count=z.inflate(block);
                out.write(block,0,count);
                if(z.finished()){
                    int remaining=z.getRemaining();
                    z.reset();
                    if(remaining>0)z.setInput(buffer,end-remaining,remaining);
                }else if(count==0&&!z.needsInput())throw new IOException("Invalid volume");
            }
        } finally {z.end();}
        return expanded;
    }
    void extract(File ota,InputStream recipe) throws Exception {
        File img=new File(root,"pw6.img");
        File fonts=null, locale=null;
        try(BufferedReader lines=new BufferedReader(new InputStreamReader(recipe))){
            image(ota,img);
            int index=0;
            for(String line;(line=lines.readLine())!=null;){
                if(index++%40==0)status.show("Preparing Kindle files…","正在准备 Kindle 文件…","\n"+index+" / 2,075");
                String[] row=line.split(" ",5);
                File source=img;
                if(row[0].equals("fonts")){
                    if(fonts==null)fonts=expand("usr/java/lib/fonts.sqsh");
                    source=fonts;
                } else if(row[0].equals("locale")){
                    if(locale==null)locale=expand("usr/lib/locale.sqsh");
                    source=locale;
                }
                File dest=new File(root,row[4]);
                dest.getParentFile().mkdirs();
                File tmp=new File(root,"install.tmp");
                MessageDigest md=MessageDigest.getInstance("SHA-256");
                int patch=row[2].equals("-")?-1:Integer.parseInt(row[2]);
                try(RandomAccessFile in=new RandomAccessFile(source,"r");
                    OutputStream out=new DigestOutputStream(new FileOutputStream(tmp),md)){
                    int pos=0;
                    if(!row[3].equals("-"))for(String range:row[3].split(",")){
                        String[] pair=range.split(":");
                        in.seek(Long.parseLong(pair[0]));
                        int left=Integer.parseInt(pair[1]);
                        while(left>0){
                            int n=Math.min(left,BUFFER);
                            in.readFully(buffer,0,n);
                            if(patch>=pos && patch<pos+n)buffer[patch-pos]&=~1;
                            out.write(buffer,0,n);
                            left-=n;pos+=n;
                        }
                    }
                }
                if(!hex(md.digest()).equals(row[1]))throw new IOException("Verification failed: "+row[4]);
                if(row[4].startsWith("runtime/")&&!tmp.setReadOnly())throw new IOException("Cannot protect library");
                Files.move(tmp.toPath(),dest.toPath(),StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            img.delete();
            for(String name:new String[]{"usr/java/lib/fonts.sqsh","usr/lib/locale.sqsh"}){
                new File(root,name).delete();
                new File(root,name+".data").delete();
            }
        }
    }
}
