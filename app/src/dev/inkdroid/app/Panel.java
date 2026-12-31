// SPDX-License-Identifier: GPL-3.0-or-later
package dev.inkdroid.app;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** RFB 3.8 over the instance's private local socket. Only raw pixels are requested. */
final class Panel {
    final DataInputStream in;
    final DataOutputStream out;
    final int width, height;
    final int[] pixels;
    private final byte[] row;

    Panel(InputStream input, OutputStream output) throws IOException {
        in = new DataInputStream(new BufferedInputStream(input, 65536));
        out = new DataOutputStream(new BufferedOutputStream(output));
        byte[] banner = new byte[12];
        in.readFully(banner);
        if (!Arrays.equals(banner, "RFB 003.008\n".getBytes(StandardCharsets.US_ASCII)))
            throw new IOException("Expected RFB 3.8");
        out.write(banner);
        out.flush();
        boolean local = false;
        for (int n = in.readUnsignedByte(); n > 0; n--) local |= in.readUnsignedByte() == 1;
        if (!local) throw new IOException("Unexpected local socket configuration");
        out.writeByte(1);
        out.flush();
        if (in.readInt() != 0) throw new IOException("Panel handshake failed");
        out.writeByte(1);
        out.flush();
        width = in.readUnsignedShort();
        height = in.readUnsignedShort();
        if (width < 1 || height < 1 || width > 3000 || height > 3000)
            throw new IOException("Invalid size");
        skip(16);
        skip(in.readInt());
        pixels = new int[width * height];
        row = new byte[4 * width];
        out.write(new byte[]{0,0,0,0,32,24,0,1,0,-1,0,-1,0,-1,16,8,0,0,0,0});
        out.write(new byte[]{2,0,0,1,0,0,0,0});
        request(false);
    }

    private void skip(int n) throws IOException {
        if (n < 0 || n > 1048576) throw new IOException("Bad message length");
        in.readFully(new byte[n]);
    }

    private synchronized void request(boolean incremental) throws IOException {
        out.writeByte(3);
        out.writeBoolean(incremental);
        out.writeInt(0);
        out.writeShort(width);
        out.writeShort(height);
        out.flush();
    }

    synchronized void pointer(int x, int y, boolean down) throws IOException {
        out.writeByte(5);
        out.writeBoolean(down);
        out.writeShort(Math.max(0, Math.min(width - 1, x)));
        out.writeShort(Math.max(0, Math.min(height - 1, y)));
        out.flush();
    }

    void readFrame() throws IOException {
        for (;;) {
            int type = in.readUnsignedByte();
            if (type == 0) break;
            if (type == 2) continue;
            if (type != 3) throw new IOException("Unknown panel message " + type);
            skip(3);
            skip(in.readInt());
        }
        in.readByte();
        for (int n = in.readUnsignedShort(); n > 0; n--) {
            int x = in.readUnsignedShort(), y = in.readUnsignedShort();
            int w = in.readUnsignedShort(), h = in.readUnsignedShort();
            if (in.readInt() != 0 || x+w > width || y+h > height)
                throw new IOException("Bad panel rectangle");
            for (int j = 0; j < h; j++) {
                in.readFully(row, 0, w*4);
                int pos = (y+j)*width+x;
                for (int i = 0; i < w*4; i += 4)
                    pixels[pos++] = 0xff000000 | (row[i+2]&255)<<16 | (row[i+1]&255)<<8 | (row[i]&255);
            }
        }
        request(true);
    }
}
