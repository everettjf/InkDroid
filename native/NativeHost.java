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
    Panel panel;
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
        Button desktop=button("Kindle desktop · experimental");
        desktop.setOnClickListener(v->{
            startActivity(new android.content.Intent(this,NativeHost.class).putExtra("desktop",true));
        });
        reader.addView(desktop);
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
        if(getIntent().getBooleanExtra("desktop",false))finish();
        else if(console.isAttachedToWindow()) setContentView(reader);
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
                if(getIntent().getBooleanExtra("desktop",false)) {
                    runOnUiThread(()->setContentView(console));
                    desktop();
                } else openSample();
            } catch (Exception e) { runOnUiThread(() -> {if(!done){setContentView(console);text.append(e.toString());}}); }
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
        String[] params={"usr/java/bin/java","-Xmx96m","-DEXCLUDE_SERVICES=","-DJVM_MODE=limited","--add-exports=java.base/sun.net.www.protocol.https=ALL-UNNAMED",
            "--add-exports=java.base/sun.net.www.protocol.http=ALL-UNNAMED",
            "--add-exports=java.base/sun.security.util=ALL-UNNAMED","-Ddebug=1","-Djava.security.manager=allow","-Djava.security.policy="+root+"/usr/java/lib/security/java.policy","-Dpolicy.home="+ebook+"/security","-XX:-UsePerfData",
            "-Djava.io.tmpdir="+root,"-Djava.library.path="+path,
            "-Dxargs="+ebook+"/bin/init.xargs","-Dconfig="+ebook+"/config/framework.conf",
            "-DPLATFORM_CLASS_FILE="+ebook+"/config/platform.conf",
            "-Dch.ethz.iks.concierge.decompressEmbedded=false",
            "-Dfeature.wifiPresent=false","-Dfeature.wanPresent=false",
            "-cp",String.join(":",jars),"ch.ethz.iks.concierge.framework.Framework"};
        if(session.isEmpty())check(params); else launch("framework",params);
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
        if (!args[0].startsWith("--") && !args[0].endsWith("/librender.so")) {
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

    Process startBus() throws Exception {
        File cfg=new File(root,"bus.conf");
        try(PrintWriter f=new PrintWriter(cfg)) {
            f.println("<busconfig><type>session</type><listen>unix:path="+root+"/bus</listen>"+
                "<auth>EXTERNAL</auth><policy context='default'><allow user='*'/><allow own='*'/>"+
                "<allow send_destination='*'/><allow receive_sender='*'/></policy></busconfig>");
        }
        new File(root,"bus").delete();
        ProcessBuilder bus=command("usr/bin/dbus-daemon","--nofork","--config-file=bus.conf");
        bus.environment().put("INK_SESSION","1");
        return bus.redirectOutput(new File(root,"bus.log")).start();
    }
    final List<Process> session=new java.util.concurrent.CopyOnWriteArrayList<>();
    Process launch(String name,String... args) throws Exception {
        ProcessBuilder builder=command(args);
        Map<String,String> env=builder.environment();
        env.put("INK_SESSION","1");
        env.put("LUA_PATH",root+"/usr/lib/lua/?.lua;"+root+"/usr/lib/ccat/?.lua");
        env.put("LUA_CPATH",root+"/usr/lib/lua/?.so;"+root+"/usr/lib/ccat/?.so");
        env.put("ICU_DATA",root+"/usr/share/icu/65.1");
        env.put("INK_READER","1");
        env.put("INK_HOST",getApplicationInfo().nativeLibraryDir+"/libhost.so");
        env.put("INK_LIBS",path);
        env.put("INK_LD",root+"/lib/ld-linux-armhf.so.3");
        env.put("DISPLAY",":9");
        env.put("INK_AVAILABLE_KIB",Long.toString(Math.min(Integer.MAX_VALUE,root.getUsableSpace()/1024)));
        env.put("XDG_RUNTIME_DIR",root+"/run");
        env.put("LANG","en_US.utf8");
        env.put("LANGUAGE","en");
        env.put("LOCPATH",root+"/usr/lib/locale");
        env.put("PANGO_RC_FILE",root+"/pangorc");
        env.put("FONTCONFIG_FILE",root+"/fonts.conf");
        Process p=builder.redirectOutput(new File(root,name+".log")).start();
        session.add(p);
        if(done)p.destroyForcibly();
        return p;
    }

    void desktop() throws Exception {
        report("Installing Kindle resources…");
        installFramework();
        for(String dir:new String[]{"tmp/.X11-unix","var/run","proc","var/lock","var/tmp","var/local/java/prefs/com.amazon.ebook.framework","var/local/ccat_forward","var/local/root","var/local/kpp","var/local/system","mnt/us/documents","mnt/us/documents/InkDroid.sdr","run","etc","tmp/root"})
            new File(root,dir).mkdirs();
        Files.write(new File(root,"fonts.conf").toPath(),("<fontconfig><dir>"+root+"/usr/java/lib/fonts</dir><dir>/system/fonts</dir><cachedir>"+root+"/tmp</cachedir></fontconfig>").getBytes());
        java.nio.file.Path modules=new File(root,"etc/pango/pango.modules").toPath();
        Files.write(modules,new String(Files.readAllBytes(modules)).replace("/usr/lib/pango",root+"/usr/lib/pango").getBytes());
        Files.write(new File(root,"pangorc").toPath(),("[Pango]\nModuleFiles="+modules+"\n").getBytes());
        try(InputStream in=getAssets().open("sample.pdf")){
            Files.copy(in,new File(root,"mnt/us/documents/InkDroid.pdf").toPath(),StandardCopyOption.REPLACE_EXISTING);
        }
        try(InputStream in=getAssets().open("sample.azw")){
            Files.copy(in,new File(root,"mnt/us/documents/InkDroid.azw").toPath(),StandardCopyOption.REPLACE_EXISTING);
        }
        Files.deleteIfExists(new File(root,"tmp/.X11-unix/X9").toPath());
        for(String db:new String[]{"var/local/appreg.db","var/local/root/sysreg.db"}) {
            File dest=new File(root,db);
            if(!dest.exists()) Files.copy(new File(root,"opt/var/local/reg/prereg.db").toPath(),dest.toPath());
        }
        // Like system.conf, each boot creates a fresh local IPC token.
        byte[] token=new byte[32];
        new java.security.SecureRandom().nextBytes(token);
        Files.write(new File(root,"tmp/session_token").toPath(),Base64.getEncoder().encode(token));
        Files.write(new File(root,"var/local/CHROME_CONFIG").toPath(),
                "isKPPChromeEnabled=true\nchromeReleaseVersion=2\nchromeVersionOnLastBoot=0\n".getBytes());
        new File(root,"var/local/ENABLE_KPPREADER").createNewFile();
        if(done)return;
        Process bus=startBus();
        session.add(bus);
        if(done){bus.destroyForcibly();return;}
        Process x=launch("display","usr/bin/Xvfb",":9","-fbdir",root+"/tmp","-dpi","300","-screen","0","1080x1440x24","-nolisten","tcp","-nolisten","local","-noreset","-fp","built-ins","-xkbdir",root+"/usr/share/X11/xkb","-extension","GLX","-extension","MIT-SHM");
        Thread.sleep(1500);
        if(!x.isAlive())throw new IOException("X11 startup failed. See display.log");
        // Synthetic identity for the offline test device.
        Files.write(new File(root,"proc/usid").toPath(),"INKDROID00000001".getBytes());
        Files.write(new File(root,"proc/board_id").toPath(),"P003RV0000000000".getBytes());
        Files.write(new File(root,"proc/device_type_id").toPath(),"3J5".getBytes());
        Files.write(new File(root,"proc/product_name").toPath(),new byte[0]);
        Files.deleteIfExists(new File(root,"var/lock/devcap_shared_data_lock").toPath());
        try(RandomAccessFile fb=new RandomAccessFile(new File(root,"tmp/fb0"),"rw")){fb.setLength(1080*1440);}
        new File(root,"tmp/varlocal-size").createNewFile();
        for(File file:new File(root,"tmp").listFiles())if(file.getName().startsWith("shm-"))Files.deleteIfExists(file.toPath());
        launch("devcap","usr/bin/devcap-daemon");
        Thread.sleep(300);
        launch("dpi","usr/bin/devcap-get-feature","-i","screen","dpi");
        launch("lipc","usr/bin/lipc-daemon","-f","-p","etc/lipc-daemon-props.conf","-e","etc/lipc-daemon-events.conf");
        launch("config","usr/bin/register","-m","opt/var/local/reg/ServerConfig.db").waitFor(3,TimeUnit.SECONDS);
        launch("dynconfig","usr/bin/dynconfig");
        launch("register","usr/bin/register","app/registry/kppmainapp.install").waitFor(2,TimeUnit.SECONDS);
        launch("default","usr/bin/register","app/registry/kpp_home_default_app.install").waitFor(2,TimeUnit.SECONDS);
        launch("appmgr","usr/bin/appmgrd");

        if(getIntent().getBooleanExtra("testInput",false))launch("xev","usr/bin/xev","-geometry","600x600+220+400");
        Process home=launch("home","app/bin/KPPMainApp");
        launch("pdf","usr/bin/pdfreader");
        Thread.sleep(1800);

        if(!getIntent().getBooleanExtra("testInput",false)){
            for(int i=0;i<100 && !done && home.isAlive();i++){
                String logText=new String(Files.readAllBytes(new File(root,"home.log").toPath()));
                if(logText.contains("Loading JS from file")){
                    Thread.sleep(4000);
                    if(done)return;
                    launch("go","usr/bin/lipc-set-prop","com.lab126.KPPMainApp","go","1:KPP_HOME:1:app://com.lab126.KPPMainApp?view=KPP_HOME");
                    for(int retry=0;retry<20 && !done;retry++){
                        Thread.sleep(500);
                        if(new String(Files.readAllBytes(new File(root,"home.log").toPath()))
                                .contains("Active KPP view set to KPP_HOME"))break;
                    }
                    Thread.sleep(1200);
                    break;
                }
                if(i%10==0)report("Waiting for Kindle Home… "+i+" s");
                Thread.sleep(1000);
            }
        }
        if(!done && (!home.isAlive() || !x.isAlive()))throw new IOException("Kindle startup failed. See home.log and display.log");
        if(!done) {
            Process input=launch("pointer",getApplicationInfo().nativeLibraryDir+"/libpointer.so");
            runOnUiThread(()->{
                if(done)return;
                panel=new Panel(this,new File(root,"tmp/Xvfb_screen0"),input.getOutputStream());
                LinearLayout display=new LinearLayout(this);
                display.setOrientation(LinearLayout.VERTICAL);
                display.setBackgroundColor(0xffeeeeea);
                display.setOnApplyWindowInsetsListener((v,i)->{
                    v.setPadding(0,i.getSystemWindowInsetTop(),0,i.getSystemWindowInsetBottom());
                    return i;
                });
                display.addView(panel,new LinearLayout.LayoutParams(-1,0,1));
                LinearLayout controls=new LinearLayout(this);
                controls.setGravity(Gravity.CENTER);
                Button sample=button("Open field notes");
                sample.setOnClickListener(v->sendReader("openDocumentWithParams",
                    "{\"uri\":\"file:///mnt/us/documents/InkDroid.azw\",\"bookFormat\":\"mobi7\",\"position\":\"0\",\"asin\":\"INKDROID01\",\"cdeType\":\"PDOC\"}"));
                controls.addView(sample);
                Button close=button("Close book");
                close.setOnClickListener(v->sendReader("closeDocument",""));
                controls.addView(close);
                Button leave=button("Exit");
                leave.setOnClickListener(v->finish());
                controls.addView(leave);
                display.addView(controls);
                setContentView(display);
                new Thread(panel,"X11 display").start();
            });
        }
    }

    void sendReader(String property,String value) {
        worker.execute(()->{
            try {
                Process request=launch("request","usr/bin/lipc-set-prop","com.lab126.kppReader",property,value);
                if(!request.waitFor(5,TimeUnit.SECONDS) || request.exitValue()!=0) {
                    request.destroyForcibly();
                    throw new IOException("Reader unavailable");
                }
            } catch(Exception e) {
                runOnUiThread(()->Toast.makeText(this,e.getMessage(),Toast.LENGTH_SHORT).show());
            }
        });
    }

    void test() throws Exception {
        installFramework();
        check("--version");
        check("bin/busybox","uname","-m");
        check("usr/bin/dbus-daemon","--version");
        check("usr/bin/Xorg","-version");
        check("usr/java/bin/java","-Xmx48m","-XX:-UsePerfData","-version");
        Process bus=startBus();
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
        if(panel!=null)panel.stop();
        for(Process p:session)p.destroyForcibly();
        if(engine!=null)engine.destroy();
        worker.execute(()->{if(engine!=null)engine.destroy(); if(log!=null)log.close();});
        worker.shutdown();
        super.onDestroy();
    }
}
