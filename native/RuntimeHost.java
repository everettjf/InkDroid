// SPDX-License-Identifier: GPL-3.0-or-later
package dev.inkdroid.nativehost;

import java.io.File;
import java.util.Arrays;

/** Android extracts both hosts for multiArch packages when both ABIs exist. */
final class RuntimeHost {
    final File executable;
    final boolean translated;

    private RuntimeHost(File file,boolean translate){
        executable=file;
        translated=translate;
    }

    static RuntimeHost select(File primary,boolean is64Bit,String[] supported32){
        File host=new File(primary,"libhost.so");
        if(!is64Bit)return new RuntimeHost(host,false);
        File arm=new File(primary.getParentFile(),"arm/libhost.so");
        if(Arrays.asList(supported32).contains("armeabi-v7a") && arm.isFile() && arm.canExecute())
            return new RuntimeHost(arm,false);
        return new RuntimeHost(host,true);
    }
}
