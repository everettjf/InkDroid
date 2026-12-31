// SPDX-License-Identifier: GPL-3.0-or-later
package dev.inkdroid.app;

import java.io.*;
import java.util.Arrays;

public final class PanelTest {
    private static Panel connect(int x, ByteArrayOutputStream sent) throws IOException {
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        DataOutputStream server = new DataOutputStream(data);
        server.writeBytes("RFB 003.008\n");
        server.write(new byte[]{1,1});
        server.writeInt(0);
        server.writeShort(3);
        server.writeShort(2);
        server.write(new byte[16]);
        server.writeInt(0);
        server.writeByte(2); // Bell
        server.write(new byte[]{0,0,0,1});
        server.writeShort(x);
        server.writeShort(1);
        server.writeShort(2);
        server.writeShort(1);
        server.writeInt(0);
        server.write(new byte[]{3,2,1,0,6,5,4,0});
        return new Panel(new ByteArrayInputStream(data.toByteArray()),sent);
    }

    public static void main(String[] args) throws Exception {
        ByteArrayOutputStream sent = new ByteArrayOutputStream();
        Panel p = connect(1,sent);
        p.readFrame();
        if (!Arrays.equals(p.pixels,new int[]{0,0,0,0,0xff010203,0xff040506}))
            throw new AssertionError("Incorrect pixel layout");
        sent.reset();
        p.pointer(4,-1,true);
        p.pointer(1,1,false);
        if (!Arrays.equals(sent.toByteArray(),new byte[]{5,1,0,2,0,0,5,0,0,1,0,1}))
            throw new AssertionError("Incorrect pointer packet");
        try {
            connect(2,sent).readFrame();
            throw new AssertionError("Out of bounds rectangle accepted");
        } catch (IOException expected) {
            if (!expected.getMessage().contains("rectangle")) throw expected;
        }
        System.out.println("Panel tests passed");
    }
}
