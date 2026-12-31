// SPDX-License-Identifier: GPL-3.0-or-later
package dev.inkdroid.app;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.net.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.concurrent.*;

public final class Reader extends Activity {
    private static volatile Process guest;
    private final ExecutorService events = Executors.newSingleThreadExecutor();
    private volatile LocalSocket socket;
    private volatile boolean closed;
    private File home;
    private Button action, save;
    private volatile boolean saving;
    private LinearLayout start;


    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private TextView status;
    private ImageView screen;
    private boolean touching;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        home = new File(getFilesDir(), "pw6");
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER);
        layout.setBackgroundColor(0xfff5f4ef);
        getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        start = new LinearLayout(this);
        start.setOrientation(LinearLayout.VERTICAL);
        start.setGravity(Gravity.CENTER);
        start.setPadding(dp(28),dp(28),dp(28),dp(28));
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(getApplicationInfo().loadIcon(getPackageManager()));
        start.addView(icon,dp(72),dp(72));
        TextView title = new TextView(this);
        title.setText("InkDroid");
        title.setTypeface(Typeface.SERIF,Typeface.BOLD);
        title.setTextSize(40);
        title.setGravity(Gravity.CENTER);
        title.setTextColor(0xff183c33);
        title.setPadding(0,dp(18),0,0);
        start.addView(title);
        status = new TextView(this);
        status.setGravity(Gravity.CENTER);
        status.setPadding(0,dp(10),0,dp(32));
        status.setTextSize(16);
        action = new Button(this);
        action.setAllCaps(false);
        action.setTextColor(Color.WHITE);
        action.setTextSize(17);
        action.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff183c33));
        action.setOnClickListener(v -> {
            if (home.isDirectory()) launch(null);
            else startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 1);
        });
        screen = new ImageView(this);
        screen.setScaleType(ImageView.ScaleType.FIT_CENTER);
        screen.setVisibility(View.GONE);
        start.addView(status);
        start.addView(action,dp(254),dp(64));
        TextView hint = new TextView(this);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0,dp(18),0,0);
        hint.setText("First startup can take several minutes.\nThe screen may briefly turn blank.");
        start.addView(hint);
        layout.addView(start);
        layout.addView(screen, new LinearLayout.LayoutParams(-1,0,1));
        save = new Button(this);
        save.setText("Save & close");
        save.setAllCaps(false);
        save.setTextColor(0xff183c33);
        save.setBackgroundColor(Color.TRANSPARENT);
        save.setOnClickListener(v -> saveAndClose());
        layout.addView(save,dp(230),dp(52));
        layout.setOnApplyWindowInsetsListener((v,insets) -> {
            v.setPadding(0,insets.getSystemWindowInsetTop(),0,insets.getSystemWindowInsetBottom());
            return insets;
        });
        setContentView(layout);
        ready(home.isDirectory() ? "Paperwhite 6  ·  5.20.1" :
            "Choose a trusted reader archive created with tools/pack.py.");
        if (guest != null && guest.isAlive()) launch(null);
    }

    private void ready(String message) {
        start.setVisibility(View.VISIBLE);
        save.setVisibility(View.GONE);
        status.setText(message);
        status.setVisibility(View.VISIBLE);
        action.setText(new File(home,"resume").exists() ? "Resume reading" :
                home.isDirectory() ? "Open reader" : "Import reader");
        action.setEnabled(true);
        action.setVisibility(View.VISIBLE);
        screen.setVisibility(View.GONE);
        screen.setKeepScreenOn(false);
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code,result,data);
        if (code==1 && result==RESULT_OK && data!=null && data.getData()!=null)
            launch(data.getData());
    }

    private void launch(Uri bundle) {
        action.setEnabled(false);
        status.setText(bundle==null ? "Starting Paperwhite 6…" : "Verifying reader files…");
        new Thread(() -> {
            try {
                synchronized (Reader.class) {
                    if (bundle!=null) {
                        try (InputStream in = getContentResolver().openInputStream(bundle)) {
                            Instance.install(home,in);
                        }
                    }
                    if (closed) return;
                    if (guest==null || !guest.isAlive()) {
                        File keys = new File(home,"keymaps");
                        if (!keys.isDirectory() && !keys.mkdir()) throw new IOException("Cannot install keymap");
                        try (InputStream src = getAssets().open("keymaps/en-us");
                             OutputStream dest = new FileOutputStream(new File(keys,"en-us"))) {
                            byte[] buf = new byte[8192];
                            for (int n; (n=src.read(buf))!=-1;) dest.write(buf,0,n);
                        }
                        guest = Instance.boot(home, getApplicationInfo().nativeLibraryDir + "/libink.so");
                    }
                }
                connect();
            } catch (Exception e) {
                android.util.Log.e("InkDroid","Reader stopped",e);
                if (!closed && !saving) runOnUiThread(() -> ready(e.toString()));
            } finally {
                disconnect();
            }
        }, "reader").start();
    }

    private void connect() throws Exception {
        LocalSocketAddress address = new LocalSocketAddress(new File(home,"panel").getPath(),
                LocalSocketAddress.Namespace.FILESYSTEM);
        for (int tries = 0; !closed; tries++) {
            if (!guest.isAlive()) {
                if (new File(home,"resume").delete())
                    throw new IOException("Could not resume. Open reader again for a cold boot.");
                throw new IOException("Runtime exited (" + guest.exitValue() + "). See runtime.log");
            }
            LocalSocket s = new LocalSocket();
            try { s.connect(address); }
            catch (IOException e) {
                s.close();
                if (tries>=150) throw e;
                Thread.sleep(200);
                continue;
            }
            socket = s;
            if (closed) return;
            Panel p = new Panel(s.getInputStream(),s.getOutputStream());
            new File(home,"resume").delete();
            Bitmap bitmap = Bitmap.createBitmap(p.width == 1280 && p.height == 1696 ? 1272 : p.width,p.height,Bitmap.Config.ARGB_8888);
            runOnUiThread(() -> {
                start.setVisibility(View.GONE);
                save.setVisibility(View.VISIBLE);
                action.setVisibility(View.GONE);
                screen.setVisibility(View.VISIBLE);
                screen.setKeepScreenOn(true);
                screen.setImageBitmap(bitmap);
                screen.setOnTouchListener((v,event) -> touch(p,event));
            });
            while (!closed) {
                p.readFrame();
                CountDownLatch drawn = new CountDownLatch(1);
                runOnUiThread(() -> {
                    bitmap.setPixels(p.pixels,0,p.width,0,0,bitmap.getWidth(),p.height);
                    screen.invalidate();
                    drawn.countDown();
                });
                drawn.await();
            }
            return;
        }
    }

    private boolean touch(Panel panel, MotionEvent event) {
        int mode = event.getActionMasked();
        if (mode==MotionEvent.ACTION_POINTER_UP || mode==MotionEvent.ACTION_POINTER_DOWN) return true;
        Matrix inverse = new Matrix();
        if (!screen.getImageMatrix().invert(inverse)) return false;
        float[] point = {event.getX(),event.getY()};
        inverse.mapPoints(point);
        if (mode==MotionEvent.ACTION_DOWN)
            touching = point[0]>=0 && point[0]<panel.width && point[1]>=0 && point[1]<panel.height;
        if (!touching) return false;
        boolean down = mode!=MotionEvent.ACTION_UP && mode!=MotionEvent.ACTION_CANCEL;
        touching = down;
        events.execute(() -> {
            try { panel.pointer((int)point[0],(int)point[1],down); }
            catch (IOException e) { android.util.Log.w("InkDroid","Touch disconnected",e); }
        });
        return true;
    }

    private void saveAndClose() {
        if (saving) return;
        saving = true;
        screen.setEnabled(false);
        save.setEnabled(false);
        save.setText("Saving…");
        events.execute(() -> {
            try {
                Checkpoint.save(home);
                if (!guest.waitFor(15, TimeUnit.SECONDS)) guest.destroy();
                runOnUiThread(this::finish);
            } catch (Exception e) {
                runOnUiThread(() -> {
                    saving = false;
                    screen.setEnabled(true);
                    save.setEnabled(true);
                    save.setText("Save & close");
                    if (!guest.isAlive()) ready("Reader closed. Check the saved session.");
                    Toast.makeText(this,e.toString(),Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private void disconnect() {
        LocalSocket s = socket;
        if (s!=null) try { s.close(); } catch (IOException ignored) {}
    }

    @Override public void onDestroy() {
        closed = true;
        disconnect();
        events.shutdownNow();
        if (isFinishing() && !saving && guest!=null) guest.destroy();
        super.onDestroy();
    }
}
