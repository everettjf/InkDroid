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
    private boolean chinese;
    private String tr(String english,String simplified){return chinese?simplified:english;}

    private String setupFailure(Exception error){
        String reason=String.valueOf(error.getMessage());
        if(!chinese)return reason.equals("null")?"Setup failed. Try again.":reason;
        switch(reason){
            case "Free up at least 2.2 GiB and try again":return "请至少预留 2.2 GiB 存储空间后重试。";
            case "Requires 4 KiB memory pages":return "本机需要使用 4 KiB 内存页。";
            case "Cannot open file":return "无法打开文件，请重新选择。";
            case "Choose PW6 5.20.1":
            case "Firmware SHA-256 mismatch":
            case "Unexpected firmware size":return "固件校验失败，请选择第 12 代 Paperwhite 的 5.20.1 原始固件。";
            case "Incomplete download":return "下载中断，请继续下载。";
            default:
                if(error instanceof java.net.SocketException || error instanceof java.net.UnknownHostException ||
                        error instanceof java.net.SocketTimeoutException || reason.startsWith("Amazon HTTP"))
                    return "无法连接亚马逊，请检查网络或选择本地固件。";
                return "初始化失败，请检查文件和存储空间后重试。";
        }
    }

    private String bookFailure(Exception error){
        if(!chinese)return "Import failed • "+error.getMessage();
        switch(String.valueOf(error.getMessage())){
            case "Encrypted books are unsupported":return "暂不支持加密图书。";
            case "Maximum book size is 128 MiB":return "单本图书不能超过 128 MiB。";
            case "Unable to read document":return "无法读取图书，请重新选择。";
            default:return "导入失败，请选择未加密的 MOBI6/7 图书（.mobi 或 .azw）。";
        }
    }

    private AppUpdates updates;

    @Override public void onWindowFocusChanged(boolean focused){
        super.onWindowFocusChanged(focused);
        if(focused && updates!=null)updates.present();
    }

    private Button settingsButton(){
        Button button=button(tr("Settings","设置"));
        button.setOnClickListener(v->updates.settings(this::showLanguage));
        return button;
    }

    private Button languageButton(){
        Button b=button(chinese?"中文":"EN");
        b.setContentDescription(tr("Language","语言"));
        b.setOnClickListener(v->showLanguage());
        return b;
    }

    private void showLanguage(){
        String[] choices={tr("System default","跟随系统"),"English","简体中文"};
        int selected=getPreferences(0).getInt("language",0);
        new android.app.AlertDialog.Builder(this)
            .setTitle(tr("Language","语言"))
            .setSingleChoiceItems(choices,selected,(d,i)->{
                d.dismiss();
                if(i==selected)return;
                getPreferences(0).edit().putInt("language",i).apply();
                recreate();
            }).show();
    }

    private boolean mobile,personal,returnToLibrary;
    @Override protected void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);
        state.putBoolean("library",returnToLibrary);
    }
    private boolean desktopMode(){return personal || getIntent().getBooleanExtra("desktop",false);}
    private boolean testInput(){return !personal && getIntent().getBooleanExtra("testInput",false);}
    File root;
    private final long started=android.os.SystemClock.elapsedRealtime();
    private long elapsed(){return android.os.SystemClock.elapsedRealtime()-started;}
    private void pickBook(){
        android.content.Intent pick=new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT);
        pick.addCategory(android.content.Intent.CATEGORY_OPENABLE);
        pick.setType("*/*");
        startActivityForResult(pick,42);
    }
    @Override protected void onActivityResult(int request,int result,android.content.Intent data){
        super.onActivityResult(request,result,data);
        if(request==43){
            if(result==RESULT_OK && data!=null && data.getData()!=null)startReader(data.getData());
            else chooseFirmware(null);
            return;
        }
        if(request!=42 || result!=RESULT_OK || data==null || data.getData()==null)return;
        worker.execute(()->{
            try{
                String title=new Library(this).add(data.getData());
                // KPP caches the catalog when the user first visits Library.
                // Recreate our offline session so it sees the committed row.
                runOnUiThread(()->{
                    if(done || isFinishing())return;
                    Toast.makeText(this,tr("In Library • ","已加入图书馆 · ")+title,Toast.LENGTH_LONG).show();
                    returnToLibrary=true;
                    recreate();
                });
            }catch(Exception e){
                runOnUiThread(()->Toast.makeText(this,bookFailure(e),Toast.LENGTH_LONG).show());
            }
        });
    }
    private void route(String view)throws Exception {
        launch("go","usr/bin/lipc-set-prop","com.lab126.KPPMainApp","go",
            "1:"+view+":1:app://com.lab126.KPPMainApp?view="+view).waitFor(2,TimeUnit.SECONDS);
    }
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
        if(desktopMode())finish();
        else if(console.isAttachedToWindow()) setContentView(reader);
        else super.onBackPressed();
    }

    public void onCreate(Bundle b) {
        super.onCreate(b);
        returnToLibrary=b!=null && b.getBoolean("library");
        root = getFilesDir();
        path = root+"/app/lib:"+root+"/app/lib/KPPReactNative:"+root+"/lib:"+root+"/usr/lib:"+root+"/usr/java/lib:"+root+"/usr/java/lib/server";
        ScrollView v = console = new ScrollView(this);
        text = new TextView(this);
        text.setPadding(44,140,44,140);
        text.setTextSize(16);
        text.setTextColor(0xff183c33);
        v.setBackgroundColor(0xfff5f4ef);
        v.addView(text);
        mobile=Setup.PACKAGE.equals(getPackageName());
        runtime=RuntimeHost.select(new File(getApplicationInfo().nativeLibraryDir),
                mobile && android.os.Process.is64Bit(),android.os.Build.SUPPORTED_32_BIT_ABIS);
        if(mobile)android.util.Log.i("InkDroid","Runtime "+(runtime.translated?"ARM64 DBT":"ARM32 native"));
        int pref=getPreferences(0).getInt("language",0);
        chinese=mobile && (pref==2 || (pref==0 &&
            "zh".equals(getResources().getConfiguration().getLocales().get(0).getLanguage())));
        if(mobile)updates=new AppUpdates(this,chinese);
        personal=mobile || getPackageName().equals("dev.inkdroid.reader");
        if(personal){
            text.setGravity(Gravity.CENTER);
            text.setTextSize(21);
            text.setTypeface(Typeface.SERIF);
            text.setText("InkDroid");
            v.setFillViewport(true);
            setContentView(console);
        }else layout();
        if(mobile && !Setup.ready(root))chooseFirmware(null);
        else startReader(null);
    }

    private void chooseFirmware(String error){
        if(done || isFinishing())return;
        console.setKeepScreenOn(false);
        int dp=Math.round(getResources().getDisplayMetrics().density);
        ScrollView page=new ScrollView(this);
        page.setFillViewport(true);
        page.setBackgroundColor(0xfff5f4ef);
        LinearLayout body=new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setGravity(Gravity.CENTER);
        body.setPadding(20*dp,24*dp,20*dp,24*dp);
        page.addView(body);
        TextView title=new TextView(this);
        title.setText("InkDroid");
        title.setTextSize(30);
        title.setGravity(Gravity.CENTER);
        title.setTypeface(Typeface.SERIF);
        title.setTextColor(0xff183c33);
        body.addView(title);
        TextView info=new TextView(this);
        info.setTextSize(16);
        info.setGravity(Gravity.CENTER);
        info.setTextColor(0xff40584f);
        info.setPadding(0,8*dp,0,10*dp);
        info.setText(tr("Kindle Paperwhite · 12th generation\nFirmware 5.20.1 · 2.2 GiB free space required","Kindle Paperwhite 第 12 代\n固件 5.20.1 · 需预留 2.2 GiB 空间"));
        body.addView(info);
        if(error!=null){
            TextView warning=new TextView(this);
            warning.setTextColor(0xff9d3625);
            warning.setText(error);
            warning.setGravity(Gravity.CENTER);
            body.addView(warning);
        }
        long saved=new File(root,"firmware.part").length();
        Button download=button(saved==Firmware.SIZE?tr("Verify and install download","校验并安装已下载的固件"):
                saved>0?tr("Resume download · "+(saved>>20)+" MiB saved","继续下载 · 已保存 "+(saved>>20)+" MiB"):tr("Download from Amazon · 393 MiB","从亚马逊下载 · 393 MiB"));
        Button local=button(tr("Choose a local .bin file","选择本地 .bin 文件"));
        for(Button option:new Button[]{download,local}){
            android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();
            bg.setCornerRadius(4*dp);
            bg.setStroke(1,0xff174938);
            bg.setColor(option==download?0xff174938:0xfff5f4ef);
            option.setBackground(bg);
            if(option==download)option.setTextColor(Color.WHITE);
            option.setMinHeight(50*dp);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
            lp.topMargin=4*dp;
            body.addView(option,lp);
        }
        download.setOnClickListener(v->startReader(null));
        local.setOnClickListener(v->startActivityForResult(
            new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(android.content.Intent.CATEGORY_OPENABLE).setType("*/*"),43));
        LinearLayout options=new LinearLayout(this);
        options.setGravity(Gravity.CENTER);
        options.addView(languageButton());
        options.addView(settingsButton());
        body.addView(options);
        setContentView(page);
    }

    private void startReader(android.net.Uri local){
        if(mobile && !Setup.ready(root)){
            setContentView(console);
            console.setKeepScreenOn(true);
        }
        worker.execute(() -> {
            try {
                if(mobile && !Setup.ready(root)){
                    try {
                        Setup.install(getApplicationContext(),local,(english,simplified,detail)->{
                            if(done)throw new InterruptedIOException("Setup stopped");
                            String message=tr(english,simplified)+detail;
                            runOnUiThread(()->text.setText("InkDroid"+"\n\n"+message+
                                    tr("\n\nKeep this screen open","\n\n请保持此页面打开")));
                        });
                    } catch(Exception e){
                        runOnUiThread(()->chooseFirmware(setupFailure(e)));
                        return;
                    }
                    runOnUiThread(()->console.setKeepScreenOn(false));
                }
                PrintWriter w = new PrintWriter(new File(root,"report.txt"));
                if(log!=null)log.close();
                log = w;
                report("InkDroid Native  /  PW6 5.20.1\nAndroid "+android.os.Build.VERSION.RELEASE+" • "+Os.uname().machine+" • "+(android.os.Process.is64Bit()?"64":"32")+" bit process");
                if(!personal && desktopMode())runOnUiThread(()->setContentView(console));
                prepare();
                if(desktopMode()) {
                    if(mobile)bootReader(); else desktop();
                } else openSample();
            } catch (Exception e) { runOnUiThread(() -> {if(!done){setContentView(console);text.append(tr(e.toString(),"\n启动失败，请重新打开应用。"));}}); }
        });
    }

    void report(String s) {
        log.println(s);
        log.flush();
        if(personal){
            String status=tr("Opening Kindle…","正在打开 Kindle…");
            if(s.startsWith("Preparing"))status=tr("Preparing your library…","正在准备图书馆…");
            if(s.startsWith("Starting"))status=tr(s,s.contains("again")?"正在重启 Kindle 主页…":
                    s.replace("Starting Kindle Home…","正在启动 Kindle 主页…").replace(" s elapsed"," 秒"));
            String label="InkDroid"+"\n\n"+status;
            runOnUiThread(()->text.setText(label));
        }else runOnUiThread(() -> text.append(s+"\n"));
    }

    void installFramework() throws Exception {
        File marker=new File(root,"resources.ready");
        long version=getPackageManager().getPackageInfo(getPackageName(),0).lastUpdateTime;
        if(marker.isFile() && new String(Files.readAllBytes(marker.toPath())).equals(Long.toString(version)))return;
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
        Files.write(marker.toPath(),Long.toString(version).getBytes());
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

    private RuntimeHost runtime;

    String guestLib(String name) {
        return (mobile?new File(root,"runtime").getPath():getApplicationInfo().nativeLibraryDir)+"/"+name;
    }

    void prepare() throws Exception {
        File prepared=new File(root,"runtime.ready");
        String version=runtime.executable.getPath()+"-"+getPackageManager().getPackageInfo(getPackageName(),0).lastUpdateTime;
        if(prepared.exists() && version.equals(new String(Files.readAllBytes(prepared.toPath()))))return;
        if(mobile)for(String name:getAssets().list("guest")){
            try(InputStream in=getAssets().open("guest/"+name)){
                Files.copy(in,new File(guestLib(name)).toPath(),StandardCopyOption.REPLACE_EXISTING);
            }
        }
        try (BufferedReader r = new BufferedReader(new InputStreamReader(getAssets().open("paths")))) {
            for (String line; (line=r.readLine())!=null;) {
                String[] pair = line.split(" ");
                File target = new File(root,pair[0]);
                target.getParentFile().mkdirs();
                Files.deleteIfExists(target.toPath());
                File bundled=new File(getApplicationInfo().nativeLibraryDir,pair[1]);
                File binary=mobile && !bundled.isFile()?new File(root,"runtime/"+pair[1]):bundled;
                if(!binary.isFile())throw new IOException("Missing "+pair[1]);
                Os.symlink(binary.toString(),target.toString());
            }
        }
        if(!mobile)for (String name : new String[]{"usr/java/lib/modules","usr/java/lib/jvm.cfg","usr/java/release"}) {
            try (InputStream in=getAssets().open(name)) {
                Files.copy(in,new File(root,name).toPath(),StandardCopyOption.REPLACE_EXISTING);
            }
        }
        Files.write(prepared.toPath(),version.getBytes());
    }

    ProcessBuilder command(String... args) {
        List<String> argv = new ArrayList<>(Arrays.asList(runtime.executable.getPath(),root+"/lib/ld-linux-armhf.so.3","--library-path",path));
        if (!args[0].startsWith("--") && !args[0].endsWith("/librender.so")) {
            argv.add("--preload");
            argv.add(guestLib(runtime.translated?"libcompat-dbt.so":"libcompat.so"));
        }
        argv.addAll(Arrays.asList(args));
        ProcessBuilder b = new ProcessBuilder(argv).directory(root).redirectErrorStream(true);
        Map<String,String> env=b.environment();
        env.clear();
        if(mobile)env.put("INK_OFFLINE","1");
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
        if(done)throw new InterruptedIOException("Session closed");
        session.removeIf(child->!child.isAlive());
        ProcessBuilder builder=command(args);
        Map<String,String> env=builder.environment();
        env.put("INK_SESSION","1");
        env.put("LUA_PATH",root+"/usr/lib/lua/?.lua;"+root+"/usr/lib/ccat/?.lua");
        env.put("LUA_CPATH",root+"/usr/lib/lua/?.so;"+root+"/usr/lib/ccat/?.so");
        env.put("ICU_DATA",root+"/usr/share/icu/65.1");
        env.put("INK_READER","1");
        env.put("INK_HOST",runtime.executable.getPath());
        env.put("INK_LIBS",path);
        env.put("INK_LD",root+"/lib/ld-linux-armhf.so.3");
        env.put("DISPLAY",":9");
        env.put("INK_AVAILABLE_KIB",Long.toString(Math.min(Integer.MAX_VALUE,root.getUsableSpace()/1024)));
        env.put("XDG_RUNTIME_DIR",root+"/run");
        env.put("LANG",chinese?"zh_CN.utf8":"en_US.utf8");
        if(chinese)env.put("LC_ALL","zh_CN.utf8");
        env.put("LANGUAGE",chinese?"zh_CN:zh":"en");
        env.put("LOCPATH",root+"/usr/lib/locale");
        env.put("PANGO_RC_FILE",root+"/pangorc");
        env.put("FONTCONFIG_FILE",root+"/fonts.conf");
        Process p=builder.redirectOutput(new File(root,name+".log")).start();
        session.add(p);
        if(done)p.destroyForcibly();
        return p;
    }

    // Wait for a painted navigation bar, not just a live process. The XWD
    // buffer can remain entirely blank for several seconds after JS starts.
    boolean homeDrawn() throws IOException {
        try(RandomAccessFile frame=new RandomAccessFile(new File(root,"tmp/Xvfb_screen0"),"r")){
            long offset=frame.length()-1080L*1440*4;
            if(offset<100)return false;
            frame.seek(offset+1220L*1080*4);
            byte[] data=new byte[1080*4*116];
            frame.readFully(data);
            int dark=0,light=0;
            for(int i=0;i<data.length;i+=32){
                if((data[i]&255)<64)dark++;
                if((data[i]&255)>192)light++;
            }
            return dark>100 && light>5000;
        }
    }

    private void bootReader() throws Exception {
        for(int attempt=0;attempt<2&&!done;attempt++){
            try {
                desktop();
                return;
            } catch(IOException failure){
                for(Process child:session)if(child.isAlive())child.destroyForcibly();
                for(Process child:session)child.waitFor(500,TimeUnit.MILLISECONDS);
                session.clear();
                if(done)return;
                if(attempt==1){
                    runOnUiThread(()->{
                        if(done||isFinishing())return;
                        new android.app.AlertDialog.Builder(this)
                            .setTitle(tr("Kindle Home could not start","无法启动 Kindle 主页"))
                            .setMessage(tr(failure.getMessage()+"\nYour books are still on this device.","图书仍保存在设备上，请重试。"))
                            .setPositiveButton(tr("Retry","重试"),(dialog,which)->recreate())
                            .setNegativeButton(tr("Exit","退出"),(dialog,which)->finish())
                            .setOnCancelListener(dialog->finish()).show();
                    });
                    return;
                }
                report("Starting Kindle Home again…");
                Thread.sleep(500);
            }
        }
    }

    void desktop() throws Exception {
        report("Preparing Kindle Library…");
        installFramework();
        for(String dir:new String[]{"tmp/.X11-unix","var/run","proc","var/lock","var/tmp","var/local/java/prefs/com.amazon.ebook.framework","var/local/ccat_forward","var/local/root","var/local/kpp","var/local/system","mnt/us/documents","mnt/us/documents/InkDroid.sdr","run","etc","tmp/root"})
            new File(root,dir).mkdirs();
        if(mobile){
            // 0.1.0 retained both message catalogs but only the English UTF-8
            // locale data. Keep existing libraries usable without another OTA.
            File zh=new File(root,"usr/lib/locale/zh_CN.utf8");
            if(chinese&&!zh.exists())Os.symlink("en_US.utf8",zh.toString());
            String locale=chinese?"zh_CN.UTF-8":"en_US.UTF-8";
            Files.write(new File(root,"var/local/system/locale").toPath(),
                ("LANG="+locale+"\nLC_ALL="+locale+"\n").getBytes());
        }
        Files.write(new File(root,"fonts.conf").toPath(),("<fontconfig><dir>"+root+"/usr/java/lib/fonts</dir><cachedir>"+root+"/tmp</cachedir></fontconfig>").getBytes());
        java.nio.file.Path modules=new File(root,"etc/pango/pango.modules").toPath();
        String pango=new String(Files.readAllBytes(modules));
        if(!pango.contains(root+"/usr/lib/pango"))
            Files.write(modules,pango.replace("/usr/lib/pango",root+"/usr/lib/pango").getBytes());
        Files.write(new File(root,"pangorc").toPath(),("[Pango]\nModuleFiles="+modules+"\n").getBytes());
        try(InputStream in=getAssets().open("sample.pdf")){
            Files.copy(in,new File(root,"mnt/us/documents/InkDroid.pdf").toPath(),StandardCopyOption.REPLACE_EXISTING);
        }
        try(InputStream in=getAssets().open("sample.azw")){
            Files.copy(in,new File(root,"mnt/us/documents/InkDroid.azw").toPath(),StandardCopyOption.REPLACE_EXISTING);
        }
        Library library=new Library(this);
        library.sample();
        library.refreshProgress();
        report("Resources ready • "+elapsed()+" ms");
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
        Files.deleteIfExists(new File(root,"tmp/Xvfb_screen0").toPath());
        Process x=launch("display","usr/bin/Xvfb",":9","-fbdir",root+"/tmp","-dpi","300","-screen","0","1080x1440x24","-nolisten","tcp","-nolisten","local","-noreset","-fp","built-ins","-xkbdir",root+"/usr/share/X11/xkb","-extension","GLX","-extension","MIT-SHM");
        for(int i=0;i<100 && x.isAlive() && !new File(root,"tmp/.X11-unix/X9").exists();i++)
            Thread.sleep(20);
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
        Thread.sleep(100);
        launch("dpi","usr/bin/devcap-get-feature","-i","screen","dpi");
        launch("lipc","usr/bin/lipc-daemon","-f","-p","etc/lipc-daemon-props.conf","-e","etc/lipc-daemon-events.conf");
        launch("config","usr/bin/register","-m","opt/var/local/reg/ServerConfig.db").waitFor(3,TimeUnit.SECONDS);
        launch("dynconfig","usr/bin/dynconfig");
        launch("register","usr/bin/register","app/registry/kppmainapp.install").waitFor(2,TimeUnit.SECONDS);
        launch("default","usr/bin/register","app/registry/kpp_home_default_app.install").waitFor(2,TimeUnit.SECONDS);
        launch("appmgr","usr/bin/appmgrd");

        if(testInput())launch("xev","usr/bin/xev","-geometry","600x600+220+400");
        Process home=launch("home","app/bin/KPPMainApp");
        launch("pdf","usr/bin/pdfreader");
        report("Kindle process started • "+elapsed()+" ms");

        if(!testInput()){
            long homeStart=elapsed();
            long deadline=homeStart+(mobile && !runtime.translated?15000:60000);
            long nextRoute=Long.MAX_VALUE;
            long nextReport=elapsed()+2000;
            boolean routed=false;
            while(!done && home.isAlive() && x.isAlive()){
                if(!routed && new String(Files.readAllBytes(new File(root,"home.log").toPath()))
                        .contains("Loading JS from file")){
                    report("Loading Home • "+elapsed()+" ms");
                    Thread.sleep(400);
                    if(done)return;
                    route(returnToLibrary?"KPP_LIBRARY":"KPP_HOME");
                    routed=true;
                    nextRoute=elapsed()+3000;
                }
                if(routed && homeDrawn())break;
                if(mobile && elapsed()>=nextRoute){
                    route(returnToLibrary?"KPP_LIBRARY":"KPP_HOME");
                    nextRoute=elapsed()+4000;
                }
                if(elapsed()>deadline)throw new IOException("Home did not draw. See home.log");
                if(elapsed()>=nextReport){
                    report("Starting Kindle Home… "+(elapsed()-homeStart)/1000+" s elapsed");
                    nextReport=elapsed()+3000;
                }
                Thread.sleep(100);
            }
        }
        if(!done && (!home.isAlive() || !x.isAlive()))throw new IOException("Kindle startup failed. See home.log and display.log");
        if(!done) {
            report("Display attached • "+elapsed()+" ms");
            if(mobile)android.util.Log.i("InkDroid","Display attached in "+elapsed()+" ms");
            Process input=launch("pointer",guestLib("libpointer.so"));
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
                Button add=button(tr("Import MOBI","导入 MOBI"));
                add.setOnClickListener(v->pickBook());
                controls.addView(add);
                Button close=button(tr("Close book","关闭图书"));
                close.setOnClickListener(v->sendReader("closeDocument",""));
                controls.addView(close);
                Button leave=button(tr("Exit","退出"));
                leave.setOnClickListener(v->finish());
                controls.addView(leave);
                if(mobile){
                    controls.addView(settingsButton());
                    float[] weights={1.27f,1.22f,.56f,.95f};
                    for(int i=0;i<controls.getChildCount();i++){
                        Button item=(Button)controls.getChildAt(i);
                        item.setMinWidth(0);
                        item.setPadding(0,0,0,0);
                        item.setLayoutParams(new LinearLayout.LayoutParams(0,-2,weights[i]));
                    }
                }
                display.addView(controls);
                returnToLibrary=false;
                setContentView(display);
                if(personal && !getPreferences(0).getBoolean("welcome",false)){
                    new android.app.AlertDialog.Builder(this)
                        .setTitle(tr("Your offline library","离线书库"))
                        .setMessage(tr("Tap Library to open the sample, or Import MOBI to add a DRM-free MOBI6/7 book. If Kindle asks you to sign in, tap Cancel. Your place is saved on this device as you read.","点图书馆打开示例书，或点导入 MOBI 添加未加密的 MOBI6/7 图书。如遇登录提示，请点取消。阅读进度会自动保存在本机。"))
                        .setPositiveButton(tr("Got it","知道了"),(dialog,which)->getPreferences(0).edit().putBoolean("welcome",true).apply())
                        .show();
                } else if(updates!=null)updates.onLaunch();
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
                runOnUiThread(()->Toast.makeText(this,tr(e.getMessage(),"阅读器暂不可用，请稍后重试。"),Toast.LENGTH_SHORT).show());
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
