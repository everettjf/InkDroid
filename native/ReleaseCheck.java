// SPDX-License-Identifier: GPL-3.0-or-later
package dev.inkdroid.nativehost;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/** The only accepted release format is InkDroid's stable vMAJOR.MINOR.PATCH. */
final class ReleaseCheck {
    static final String BASE="https://github.com/everettjf/InkDroid/releases/";
    static final String API="https://api.github.com/repos/everettjf/InkDroid/releases/latest";
    static final long DAY=86400000L;
    private static final String NUMBER="(0|[1-9][0-9]{0,9})";
    private static final Pattern VERSION=Pattern.compile(NUMBER+"[.]"+NUMBER+"[.]"+NUMBER);

    static final class Update {
        final String version, page, apk;
        Update(String version){
            this.version=version;
            page=BASE+"tag/v"+version;
            apk=BASE+"download/v"+version+"/InkDroid-"+version+".apk";
        }
    }

    interface Source {
        String redirect() throws IOException;
        String apiTag() throws IOException;
    }

    static String parseTag(String tag)throws IOException {
        if(tag==null || !tag.startsWith("v") || !VERSION.matcher(tag.substring(1)).matches())
            throw new IOException("Invalid release tag");
        return tag.substring(1);
    }

    static String fromLocation(String location)throws IOException {
        String prefix=BASE+"tag/";
        String relative="/everettjf/InkDroid/releases/tag/";
        if(location!=null && location.startsWith(relative))location="https://github.com"+location;
        if(location==null || !location.startsWith(prefix))throw new IOException("Unexpected release URL");
        return parseTag(location.substring(prefix.length()));
    }

    static boolean newer(String candidate,String installed)throws IOException {
        if(!VERSION.matcher(candidate).matches() || !VERSION.matcher(installed).matches())
            throw new IOException("Invalid version");
        String[] left=candidate.split("[.]"),right=installed.split("[.]");
        for(int i=0;i<3;i++){
            long a=Long.parseLong(left[i]),b=Long.parseLong(right[i]);
            if(a!=b)return a>b;
        }
        return false;
    }

    static Update check(String installed,Source source)throws IOException {
        String latest;
        try {latest=fromLocation(source.redirect());}
        catch(IOException unavailable){latest=parseTag(source.apiTag());}
        return newer(latest,installed)?new Update(latest):null;
    }

    static boolean due(long now,long last){
        return last<=0 || now<last || now-last>=DAY;
    }

    static boolean offer(String version,boolean manual,String skip,String later,long until,long now){
        return manual || (!version.equals(skip) &&
                (!version.equals(later) || until<=now || until-now>DAY));
    }

    static HttpURLConnection open(String address,String method)throws IOException {
        HttpURLConnection c=(HttpURLConnection)new URL(address).openConnection();
        c.setInstanceFollowRedirects(false);
        c.setUseCaches(false);
        c.setConnectTimeout(6000);
        c.setReadTimeout(6000);
        c.setRequestProperty("User-Agent","InkDroid-Android");
        c.setRequestMethod(method);
        return c;
    }

    static String latestRedirect()throws IOException {
        HttpURLConnection c=open(BASE+"latest","HEAD");
        try {
            int code=c.getResponseCode();
            if(code!=301 && code!=302 && code!=307 && code!=308)throw new IOException("HTTP "+code);
            return c.getHeaderField("Location");
        } finally {c.disconnect();}
    }

    static String read(InputStream in)throws IOException {
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        byte[] buf=new byte[4096];
        for(int n;(n=in.read(buf))!=-1;){
            if(out.size()+n>256*1024)throw new IOException("Release response too large");
            out.write(buf,0,n);
        }
        return out.toString(StandardCharsets.UTF_8.name());
    }

    static String latestJson()throws IOException {
        HttpURLConnection c=open(API,"GET");
        try {
            c.setRequestProperty("Accept","application/vnd.github+json");
            if(c.getResponseCode()!=200)throw new IOException("Release API unavailable");
            try(InputStream in=c.getInputStream()){return read(in);}
        } finally {c.disconnect();}
    }

    // Only probe the canonical file. The browser handles GitHub's signed download redirect.
    static boolean available(Update update){
        try {
            HttpURLConnection c=open(update.apk,"HEAD");
            try {
                int code=c.getResponseCode();
                return code==200 || code==302 || code==307;
            } finally {c.disconnect();}
        } catch(IOException e){return false;}
    }
}
