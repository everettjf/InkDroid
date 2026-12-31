// SPDX-License-Identifier: GPL-3.0-or-later
package dev.inkdroid.nativehost;

import android.app.Activity;
import android.graphics.*;
import android.view.*;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import android.os.Bundle;
import android.system.Os;
import android.widget.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

public final class NativeHost extends Activity {
    File root;
    TextView text;
    PrintWriter log;
    String path;
    volatile boolean done;
    volatile Process engine;
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final byte[] gray=new byte[1080*1440];
    private final int[] rgb=new int[1080*1440];
    private ImageView page;
    private TextView counter;
    private Button previous,next,diagnostics;
    private LinearLayout reader;
    private ScrollView console;
    private int current=-1,total;
    private boolean loading;
    private DataOutputStream toPdf;
    private DataInputStream fromPdf;
    private int dp(int unit) {return Math.round(unit*getResources().getDisplayMetrics().density);}
    private Button button(String title) {
        Button b=new Button(this);
        b.setAllCaps(false);
        b.setText(title);
        b.setBackgroundColor(Color.TRANSPARENT);
        b.setTextColor(0xff174938);
        return b;
    }
    private void layout() {
        reader=new LinearLayout(this);
        reader.setOrientation(LinearLayout.VERTICAL);
        reader.setBackgroundColor(0xfff6f5ef);
        reader.setGravity(Gravity.CENTER);
        reader.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(0,i.getSystemWindowInsetTop(),0,i.getSystemWindowInsetBottom());
            return i;
        });
        TextView title=new TextView(this);
        title.setText("InkDroid  /  Native");
        title.setTextSize(24);
        title.setTypeface(Typeface.SERIF,Typeface.BOLD);
        title.setTextColor(0xff183c33);
        title.setPadding(0,dp(18),0,dp(10));
        title.setGravity(Gravity.CENTER);
        getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        reader.addView(title);
        page=new ImageView(this);
        reader.addView(page,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout bar=new LinearLayout(this);
        bar.setGravity(Gravity.CENTER);
        previous=button("Previous");
        previous.setOnClickListener(v->showPage(current-1));
        bar.addView(previous);
        counter=new TextView(this);
        counter.setText("Starting ARM32…");
        counter.setGravity(Gravity.CENTER);
        bar.addView(counter,dp(136),-2);
        next=button("Next");
        next.setOnClickListener(v->showPage(current+1));
        bar.addView(next);
        reader.addView(bar);
        diagnostics=button("Run system checks");
        diagnostics.setOnClickListener(v->{
            diagnostics.setEnabled(false);
            diagnostics.setText("Checks running…");
            setContentView(console);
            worker.execute(()->{
                try { test(); } catch(Exception e) {report(e.toString());}
                finally {runOnUiThread(()->{diagnostics.setEnabled(true);diagnostics.setText("Run system checks");});}
            });
        });
        reader.addView(diagnostics);
        page.setOnTouchListener((v,e)->{
            if(e.getAction()==MotionEvent.ACTION_UP)
                showPage(current+(e.getX()<v.getWidth()/3f?-1:1));
            return true;
        });
        setContentView(reader);
    }

    private void openSample() throws Exception {
        try(InputStream sample=getAssets().open("sample.pdf")) {
            Files.copy(sample,new File(root,"book.pdf").toPath(),StandardCopyOption.REPLACE_EXISTING);
        }
        engine=command(getApplicationInfo().nativeLibraryDir+"/librender.so")
            .redirectErrorStream(false).redirectError(new File(root,"render.log")).start();
        toPdf=new DataOutputStream(engine.getOutputStream());
        fromPdf=new DataInputStream(new BufferedInputStream(engine.getInputStream()));
        total=Integer.reverseBytes(fromPdf.readInt());
        if(total<1 || total>100000) throw new IOException("Invalid page count");
        runOnUiThread(()->showPage(Math.min(total-1,getPreferences(0).getInt("last",0))));
    }

    private void showPage(int i) {
        if(loading || done || i<0 || i>=total) return;
        loading=true;
        worker.execute(()->{
            try {
                long start=System.nanoTime();
                toPdf.writeInt(i);
                toPdf.flush();
                fromPdf.readFully(gray);
                for(int k=0;k<gray.length;k++) rgb[k]=0xff000000 | (gray[k]&255)*0x010101;
                Bitmap bitmap=Bitmap.createBitmap(rgb,1080,1440,Bitmap.Config.ARGB_8888);
                long ms=(System.nanoTime()-start)/1000000;
                runOnUiThread(()->{
                    android.util.Log.i("InkDroidNative","page="+(i+1)+" render_ms="+ms);
                    current=i;
                    loading=false;
                    page.setImageBitmap(bitmap);
                    counter.setText((i+1)+" / "+total+"   ·   "+ms+" ms");
                    getPreferences(0).edit().putInt("last",i).apply();
                });
            } catch(Exception e) {runOnUiThread(()->counter.setText("Render failed"));}
        });
    }

    @Override public void onBackPressed() {
        if(console.isAttachedToWindow()) setContentView(reader);
        else super.onBackPressed();
    }

    public void onCreate(Bundle b) {
        super.onCreate(b);
        root = getFilesDir();
        path = root+"/app/lib:"+root+"/app/lib/KPPReactNative:"+root+"/lib:"+root+"/usr/lib:"+root+"/usr/java/lib:"+root+"/usr/java/lib/server";
        ScrollView v = console = new ScrollView(this);
        text = new TextView(this);
        text.setPadding(44,140,44,140);
        text.setTextSize(16);
        text.setTextColor(0xff183c33);
        v.setBackgroundColor(0xfff5f4ef);
        v.addView(text);
        layout();
        worker.execute(() -> {
            try {
                PrintWriter w = new PrintWriter(new File(root,"report.txt"));
                log = w;
                report("InkDroid Native  /  PW6 5.20.1\nAndroid "+android.os.Build.VERSION.RELEASE+" • "+Os.uname().machine+" • "+(android.os.Process.is64Bit()?"64":"32")+" bit process");
                prepare();
                openSample();
            } catch (Exception e) { runOnUiThread(() -> counter.setText(e.toString())); }
        });
    }

    void report(String s) {
        log.println(s);
        log.flush();
        runOnUiThread(() -> text.append(s+"\n"));
    }

    void installFramework() throws Exception {
        try (BufferedReader r=new BufferedReader(new InputStreamReader(getAssets().open("resources")))) {
            for (String name; (name=r.readLine())!=null;) {
                File dest=new File(root,name);
                dest.getParentFile().mkdirs();
                try (InputStream src=getAssets().open(name)) {
                    Files.copy(src,dest.toPath(),StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
        File cache=new File(root,"var/log/osgicache");
        cache.mkdirs();
        java.nio.file.Path config=new File(root,"opt/amazon/ebook/bin/init.xargs").toPath();
        String options=new String(Files.readAllBytes(config))
            .replace("file:/opt/","file:"+root+"/opt/")
            .replace("/var/log/osgicache",cache.toString());
        Files.write(config,options.getBytes());
    }

    void framework() throws Exception {
        File ebook=new File(root,"opt/amazon/ebook");
        List<String> jars=new ArrayList<>();
        for (String sub:new String[]{"lib","booklet"}) {
            File[] files=new File(ebook,sub).listFiles();
            if (files==null) throw new IOException("Missing "+sub);
            for (File f:files) if(f.getName().endsWith(".jar")) jars.add(f.getAbsolutePath());
        }
        check("usr/java/bin/java","-Xmx48m","-XX:-UsePerfData",
            "-Djava.io.tmpdir="+root,"-Djava.library.path="+path,
            "-Dxargs="+ebook+"/bin/init.xargs","-Dconfig="+ebook+"/config/framework.conf",
            "-DPLATFORM_CLASS_FILE="+ebook+"/config/platform.conf",
            "-Dch.ethz.iks.concierge.decompressEmbedded=false",
            "-Dfeature.wifiPresent=false","-Dfeature.wanPresent=false",
            "-cp",String.join(":",jars),"ch.ethz.iks.concierge.framework.Framework");
    }

    void prepare() throws Exception {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(getAssets().open("paths")))) {
            for (String line; (line=r.readLine())!=null;) {
                String[] pair = line.split(" ");
                File target = new File(root,pair[0]);
                target.getParentFile().mkdirs();
                Files.deleteIfExists(target.toPath());
                Os.symlink(getApplicationInfo().nativeLibraryDir+"/"+pair[1],target.toString());
            }
        }
        for (String name : new String[]{"usr/java/lib/modules","usr/java/lib/jvm.cfg","usr/java/release"}) {
            try (InputStream in=getAssets().open(name)) {
                Files.copy(in,new File(root,name).toPath(),StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }

    ProcessBuilder command(String... args) {
        List<String> argv = new ArrayList<>(Arrays.asList(getApplicationInfo().nativeLibraryDir+"/libhost.so",root+"/lib/ld-linux-armhf.so.3","--library-path",path));
        if (!args[0].startsWith("--") && !args[0].startsWith("/")) {
            argv.add("--preload");
            argv.add(getApplicationInfo().nativeLibraryDir+"/libcompat.so");
        }
        argv.addAll(Arrays.asList(args));
        ProcessBuilder b = new ProcessBuilder(argv).directory(root).redirectErrorStream(true);
        Map<String,String> env=b.environment();
        env.clear();
        if(args[0].endsWith("/librender.so")) env.put("INK_READER","1");
        env.put("HOME",root.toString());
        env.put("TMPDIR",root.toString());
        env.put("LANG","C");
        env.put("GLIBC_TUNABLES","glibc.pthread.rseq=0");
        env.put("PATH",root+"/bin:"+root+"/usr/bin");
        env.put("DBUS_SESSION_BUS_ADDRESS","unix:path="+root+"/bus");
        env.put("DBUS_SYSTEM_BUS_ADDRESS","unix:path="+root+"/bus");
        env.put("INK_PROGRAM",root+"/"+args[0]);
        env.put("JAVA_HOME",root+"/usr/java");
        return b;
    }

    void check(String... args) throws Exception {
        if (done) return;
        boolean framework=Arrays.asList(args).contains("-cp");
        File output=new File(root,framework?"framework.log":"check-"+new File(args[0]).getName()+".log");
        long t=android.os.SystemClock.elapsedRealtime();
        Process p=command(args).redirectOutput(output).start();
        boolean exited=p.waitFor(4,TimeUnit.SECONDS);
        if (!exited) { p.destroyForcibly(); p.waitFor(300,TimeUnit.MILLISECONDS); }
        String s;
        try (FileInputStream f=new FileInputStream(output)) {
            byte[] data=new byte[1024];
            int n=f.read(data);
            s=n>0?new String(data,0,n).trim():"";
        }
        report("\n"+(framework?"Kindle Java framework":String.join(" ",args))+"  ["+(exited?p.exitValue():"4s timeout")+", "+(android.os.SystemClock.elapsedRealtime()-t)+"ms]\n"+s);
    }

    void test() throws Exception {
        installFramework();
        check("--version");
        check("bin/busybox","uname","-m");
        check("usr/bin/dbus-daemon","--version");
        check("usr/bin/Xorg","-version");
        check("usr/java/bin/java","-Xmx48m","-XX:-UsePerfData","-version");
        File cfg=new File(root,"bus.conf");
        try(PrintWriter f=new PrintWriter(cfg)) {
            f.println("<busconfig><type>session</type><listen>unix:path="+root+"/bus</listen>"+
                "<auth>EXTERNAL</auth><policy context='default'><allow user='*'/><allow own='*'/>"+
                "<allow send_destination='*'/><allow receive_sender='*'/></policy></busconfig>");
        }
        new File(root,"bus").delete();
        Process bus=command("usr/bin/dbus-daemon","--nofork","--config-file=bus.conf")
            .redirectOutput(new File(root,"bus.log")).start();
        try {
        Thread.sleep(250);
        check("usr/bin/dbus-send","--session","--print-reply","--dest=org.freedesktop.DBus","/","org.freedesktop.DBus.ListNames");
        check("usr/bin/lipc-probe","-l");
        framework();
        check("usr/bin/pdfreader","--help");
        check("usr/bin/Xorg","-noreset","-nolisten","tcp","-logfile",root+"/Xorg.log",":9");
        check("app/bin/KPPMainApp");
        check("usr/bin/kfxreader","--help");
        } finally { bus.destroyForcibly(); }
        report("End");
    }

    @Override public void onDestroy() {
        done=true;
        if(engine!=null)engine.destroy();
        worker.execute(()->{if(engine!=null)engine.destroy(); if(log!=null)log.close();});
        worker.shutdown();
        super.onDestroy();
    }
}
