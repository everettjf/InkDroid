// SPDX-License-Identifier: GPL-3.0-or-later
package dev.inkdroid.nativehost;
import java.io.*;
import java.nio.file.Files;
import java.util.zip.ZipFile;

public class FirmwareTest {
    public static void main(String[] args)throws Exception {
        File root=Files.createTempDirectory(new File(args[1]).toPath(),"pw6-").toFile();
        File ota=new File(root,"test.bin");
        Firmware f=new Firmware(root,(en,zh,detail)->{});
        Files.write(ota.toPath(),new byte[]{1});
        try {f.verify(ota);throw new AssertionError("Corrupt OTA accepted");}
        catch(IOException expected){if(!expected.getMessage().contains("SHA-256"))throw expected;}
        Files.delete(ota.toPath());
        if(args.length==3)ota=new File(args[2]);
        else {
            Firmware interrupted=new Firmware(root,(en,zh,detail)->{
                if(otaFile(root).length()>4194304)throw new InterruptedIOException("stop");
            });
            try {interrupted.download(ota);throw new AssertionError("Expected interruption");}
            catch(InterruptedIOException expected){if(!"stop".equals(expected.getMessage()))throw expected;}
            System.out.println("Resuming after "+ota.length()+" bytes");
            f.download(ota);
        }
        f.verify(ota);
        try(ZipFile apk=new ZipFile(args[0])){
            f.extract(ota,apk.getInputStream(apk.getEntry("assets/recipe")));
        }
        System.out.println("Verified extraction in "+root);
    }
    private static File otaFile(File root){return new File(root,"test.bin");}
}
