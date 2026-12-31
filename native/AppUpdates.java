// SPDX-License-Identifier: GPL-3.0-or-later
package dev.inkdroid.nativehost;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.*;
import android.net.Uri;
import android.widget.Toast;
import java.io.IOException;
import org.json.*;

final class AppUpdates {
    private final Activity activity;
    private final SharedPreferences prefs;
    private final boolean chinese;
    private final String installed;
    private boolean checking,manual,cancelled;
    private AlertDialog progress;
    private ReleaseCheck.Update pending;
    private boolean downloadable,failed;

    AppUpdates(Activity a,boolean zh){
        activity=a;
        prefs=a.getSharedPreferences("app_updates",Context.MODE_PRIVATE);
        chinese=zh;
        try {installed=a.getPackageManager().getPackageInfo(a.getPackageName(),0).versionName;}
        catch(android.content.pm.PackageManager.NameNotFoundException impossible){
            throw new IllegalStateException(impossible);
        }
    }

    private String tr(String en,String zh){return chinese?zh:en;}
    private boolean enabled(){return prefs.getBoolean("auto",true);}
    private boolean closed(){return activity.isFinishing()||activity.isDestroyed();}
    private AlertDialog.Builder dialog(){return new AlertDialog.Builder(activity);}

    void settings(Runnable language){
        String[] options={tr("Language","语言"),tr("Check for updates","检查更新"),
            tr("Daily update check","每天检查更新")+"   "+(enabled()?tr("On","已开启"):tr("Off","已关闭")),
            tr("Release notes","版本说明")};
        dialog().setTitle("InkDroid "+installed).setItems(options,(d,i)->{
            switch(i){
                case 0:language.run();break;
                case 1:check(true);break;
                case 2:
                    prefs.edit().putBoolean("auto",!enabled()).apply();
                    settings(language);
                    break;
                case 3:open(ReleaseCheck.BASE+"tag/v"+installed);break;
            }
        }).show();
    }

    private static final ReleaseCheck.Source GITHUB=new ReleaseCheck.Source(){
        public String redirect()throws IOException{return ReleaseCheck.latestRedirect();}
        public String apiTag()throws IOException{
            try {
                JSONObject release=new JSONObject(ReleaseCheck.latestJson());
                if(release.getBoolean("draft")||release.getBoolean("prerelease"))
                    throw new IOException("Not a stable release");
                return release.getString("tag_name");
            } catch(JSONException bad){throw new IOException(bad);}
        }
    };

    void onLaunch(){
        if(enabled() && ReleaseCheck.due(System.currentTimeMillis(),prefs.getLong("checked",0)))check(false);
    }

    private void check(boolean requested){
        if(requested){
            manual=true;cancelled=false;
            progress=dialog().setMessage(tr("Checking GitHub for updates…","正在从 GitHub 检查更新…"))
                    .setCancelable(false).setNegativeButton(tr("Cancel","取消"),(d,i)->{manual=false;cancelled=true;}).show();
        }
        if(checking)return;
        checking=true;
        new Thread(()->{
            try {
                ReleaseCheck.Update update=ReleaseCheck.check(installed,GITHUB);
                boolean apk=update!=null && ReleaseCheck.available(update);
                activity.runOnUiThread(()->finish(update,apk,false));
            } catch(IOException|RuntimeException e){
                activity.runOnUiThread(()->finish(null,false,true));
            }
        },"InkDroid-update").start();
    }

    private void finish(ReleaseCheck.Update update,boolean apk,boolean error){
        if(closed())return;
        checking=false;
        if(progress!=null){progress.dismiss();progress=null;}
        long now=System.currentTimeMillis();
        if(!error)prefs.edit().putLong("checked",now).apply();
        if(cancelled)return;
        if(!manual && (!enabled()||update==null))return;
        if(update!=null && !ReleaseCheck.offer(update.version,manual,prefs.getString("skip",""),
                prefs.getString("later",""),prefs.getLong("until",0),now))return;
        pending=update;
        downloadable=apk;
        failed=error;
        present();
    }

    void present(){
        if(closed() || !activity.hasWindowFocus() || (pending==null&&!manual) || checking)return;
        boolean explicit=manual;
        manual=false;
        ReleaseCheck.Update release=pending;
        pending=null;
        if(failed){
            dialog().setTitle(tr("Could not check for updates","检查更新失败"))
                .setMessage(tr("Check your connection to GitHub and try again.","请检查网络能否访问 GitHub，然后重试。"))
                .setPositiveButton(tr("Retry","重试"),(d,i)->check(true))
                .setNegativeButton(tr("Cancel","取消"),null).show();
        }else if(release==null){
            dialog().setMessage(tr("InkDroid "+installed+" is up to date.","InkDroid "+installed+" 已是最新版本。"))
                .setPositiveButton(tr("OK","确定"),null).show();
        }else if(explicit||enabled()){
            String message=tr("Installed version: ","当前版本：")+installed+"\n\n"+
                tr("Open the APK in your browser and install it over InkDroid. Keep the existing app to preserve your books.",
                   "请在浏览器下载 APK，打开后确认覆盖安装。请勿卸载原应用，以免丢失书库。");
            AlertDialog.Builder b=dialog().setTitle(tr("InkDroid "+release.version+" available","发现新版本 "+release.version))
                .setMessage(message)
                .setPositiveButton(downloadable?tr("Download","下载更新"):tr("View release","查看版本"),
                        (d,i)->open(downloadable?release.apk:release.page));
            if(explicit){
                b.setNegativeButton(tr("Cancel","取消"),null);
                if(downloadable)b.setNeutralButton(tr("Release notes","版本说明"),(d,i)->open(release.page));
            } else {
                b.setNeutralButton(tr("Skip version","跳过此版"),(d,i)->prefs.edit().putString("skip",release.version).apply())
                 .setNegativeButton(tr("Tomorrow","明天提醒"),(d,i)->prefs.edit().putString("later",release.version)
                    .putLong("until",System.currentTimeMillis()+ReleaseCheck.DAY).apply());
            }
            b.show();
        }
    }

    private void open(String url){
        try {activity.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}
        catch(ActivityNotFoundException e){
            Toast.makeText(activity,tr("No browser available","没有可用的浏览器"),Toast.LENGTH_LONG).show();
        }
    }
}
