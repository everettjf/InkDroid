// SPDX-License-Identifier: GPL-3.0-or-later
package dev.inkdroid.app;

import java.io.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;
import org.json.JSONObject;

final class Instance {
    private static final String[] FILES = {"bl2.img","tee.img","quickboot.img","u-boot.bin","disk.qcow2"};

    static void install(File home, InputStream source) throws Exception {
        File stage = new File(home.getParentFile(), "staging");
        if (home.exists()) throw new IOException("Reader already installed");
        if (!stage.isDirectory() && !stage.mkdir()) throw new IOException("Cannot create staging directory");
        try (ZipInputStream z = new ZipInputStream(new BufferedInputStream(source))) {
            expect(z, "manifest.json");
            ByteArrayOutputStream manifest = new ByteArrayOutputStream();
            copy(z, manifest, 16384);
            JSONObject data = new JSONObject(manifest.toString("UTF-8"));
            if (!"kindle-paperwhite-6".equals(data.getString("model")) ||
                !"5.20.1".equals(data.getString("version"))) throw new IOException("Expected PW6 5.20.1");
            for (String name : FILES) {
                expect(z, name);
                try (FileOutputStream dest = new FileOutputStream(new File(stage,name))) {
                    String actual = copy(z, dest, name.endsWith(".qcow2") ? 4L<<30 : 8L<<20);
                    if (!actual.equals(data.getJSONObject("sha256").getString(name)))
                        throw new IOException("Bad checksum for " + name);
                    dest.getFD().sync();
                }
            }
            if (z.getNextEntry()!=null || !stage.renameTo(home)) throw new IOException("Cannot install reader");
        } finally {
            if (stage.exists()) {
                for (String name : FILES) new File(stage,name).delete();
                stage.delete();
            }
        }
    }

    private static void expect(ZipInputStream z,String name) throws IOException {
        ZipEntry item = z.getNextEntry();
        if (item==null || !name.equals(item.getName())) throw new IOException("Expected " + name);
    }

    private static String copy(InputStream in, OutputStream out,long remaining) throws Exception {
        byte[] buf = new byte[131072];
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        for (int n; (n=in.read(buf))!=-1;) {
            if ((remaining-=n)<0) throw new IOException("File too large");
            digest.update(buf,0,n);
            out.write(buf,0,n);
        }
        StringBuilder hex = new StringBuilder();
        for (byte b : digest.digest()) hex.append(String.format(Locale.ROOT,"%02x",b & 255));
        return hex.toString();
    }

    static Process boot(File home,String executable) throws IOException {
        new File(home,"panel").delete();
        new File(home,"control").delete();
        ProcessBuilder b = new ProcessBuilder(executable,
            "-L",".","-accel","tcg,thread=multi,tb-size=128",
            "-machine","mt8113-bellatrix4,board=sangria,boot-stage=u-boot,bl2=bl2.img,tee=tee.img,quickboot=quickboot.img,device-profile=production",
            "-m","2G","-bios","u-boot.bin",
            "-drive","file=disk.qcow2,if=sd,index=0,format=qcow2,cache=writethrough",
            "-qmp","unix:control,server=on,wait=off",
            "-serial","file:serial.log","-display","none","-nic","none","-vnc","unix:panel");
        if (new File(home,"resume").isFile()) {
            b.command().add("-loadvm");
            b.command().add("reading");
        }
        b.environment().put("TMPDIR",home.getAbsolutePath());
        return b.directory(home).redirectErrorStream(true).redirectOutput(new File(home,"runtime.log")).start();
    }
}
