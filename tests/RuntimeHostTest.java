// SPDX-License-Identifier: GPL-3.0-or-later
package dev.inkdroid.nativehost;

import java.io.File;
import java.nio.file.Files;

public class RuntimeHostTest {
    private static void check(File primary,boolean is64,String[] abis,File expected,boolean dbt){
        RuntimeHost chosen=RuntimeHost.select(primary,is64,abis);
        if(!chosen.executable.equals(expected)||chosen.translated!=dbt)
            throw new AssertionError(chosen.executable+" DBT="+chosen.translated);
    }

    public static void main(String[] args)throws Exception{
        File dir=Files.createTempDirectory("inkdroid-host").toFile();
        File arm=new File(dir,"arm"),arm64=new File(dir,"arm64");
        File nativeHost=new File(arm,"libhost.so"),translator=new File(arm64,"libhost.so");
        String[] dual={"armeabi-v7a","armeabi"};
        try {
            check(arm,false,dual,nativeHost,false);
            check(arm64,true,dual,translator,true);
            Files.createDirectory(arm.toPath());
            Files.createFile(nativeHost.toPath());
            check(arm64,true,dual,translator,true);
            if(!nativeHost.setExecutable(true))throw new AssertionError("chmod");
            check(arm64,true,dual,nativeHost,false);
            check(arm64,true,new String[0],translator,true);
            check(arm64,true,new String[]{"x86"},translator,true);
        } finally {
            Files.deleteIfExists(nativeHost.toPath());
            Files.deleteIfExists(arm.toPath());
            Files.deleteIfExists(dir.toPath());
        }
        System.out.println("6 runtime selection checks passed");
    }
}
