// SPDX-License-Identifier: GPL-3.0-or-later
package dev.inkdroid.app;

import java.awt.image.BufferedImage;
import java.io.File;
import java.net.*;
import java.nio.channels.*;
import javax.imageio.ImageIO;

public class PanelSmoke {
    public static void main(String[] args) throws Exception {
        try (SocketChannel s = SocketChannel.open(UnixDomainSocketAddress.of(args[0]))) {
            Panel p = new Panel(Channels.newInputStream(s), Channels.newOutputStream(s));
            p.readFrame();
            System.out.println(p.width + " x " + p.height);
            BufferedImage image = new BufferedImage(p.width,p.height,BufferedImage.TYPE_INT_RGB);
            image.setRGB(0,0,p.width,p.height,p.pixels,0,p.width);
            ImageIO.write(image,"png",new File(args[1]));
            if (args.length == 4) {
                int x = Integer.parseInt(args[2]), y = Integer.parseInt(args[3]);
                p.pointer(x,y,true);
                Thread.sleep(120);
                p.pointer(x,y,false);
                Thread.sleep(180);
            }
        }
    }
}
