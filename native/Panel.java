// SPDX-License-Identifier: GPL-3.0-or-later
package dev.inkdroid.nativehost;

import android.graphics.*;
import android.view.MotionEvent;
import android.widget.ImageView;
import java.io.*;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.util.concurrent.atomic.AtomicBoolean;

// Xvfb's framebuffer file is an XWD header, a color table and BGRX pixels.
final class Panel extends ImageView implements Runnable {
    private final NativeHost activity;
    private final File file;
    private final DataOutputStream pointer;
    private final AtomicBoolean queued=new AtomicBoolean();
    private static final int W=1080,H=1440;
    private final Bitmap bitmap=Bitmap.createBitmap(W,H,Bitmap.Config.ARGB_8888);
    private final int[] pixels=new int[W*H];
    private final Matrix inverse=new Matrix();
    private final float[] xy=new float[2];
    private volatile boolean active=true;
    Panel(NativeHost a,File file,OutputStream pointer) {
        super(a);
        activity=a;
        this.file=file;
        this.pointer=new DataOutputStream(pointer);
        setScaleType(ScaleType.FIT_CENTER);
        setBackgroundColor(0xffeeeeea);
        setImageBitmap(bitmap);
    }
    void stop(){active=false;}
    @Override public boolean onTouchEvent(MotionEvent event){
        int action=event.getActionMasked();
        if(action==MotionEvent.ACTION_CANCEL)action=1;
        if(action>2 || !getImageMatrix().invert(inverse))return true;
        xy[0]=event.getX();xy[1]=event.getY();inverse.mapPoints(xy);
        try{
            pointer.writeInt(Integer.reverseBytes(action));
            pointer.writeInt(Integer.reverseBytes(Math.max(0,Math.min(W-1,(int)xy[0]))));
            pointer.writeInt(Integer.reverseBytes(Math.max(0,Math.min(H-1,(int)xy[1]))));
            pointer.flush();
        }catch(IOException e){stop();}
        return true;
    }
    @Override public void run(){
        try(RandomAccessFile raf=new RandomAccessFile(file,"r")){
            MappedByteBuffer data=raf.getChannel().map(FileChannel.MapMode.READ_ONLY,0,raf.length());
            int offset=data.getInt(0)+12*data.getInt(76);
            if(data.getInt(4)!=7 || data.getInt(16)!=W || data.getInt(20)!=H ||
               data.getInt(44)!=32 || data.getInt(48)!=4*W || offset<100 ||
               offset+4L*W*H!=data.limit())throw new IOException("Unexpected XWD format");
            data.position(offset);
            IntBuffer frame=data.slice().order(ByteOrder.LITTLE_ENDIAN).asIntBuffer();
            while(active && !activity.done){
                if(queued.compareAndSet(false,true)){
                    frame.rewind();
                    frame.get(pixels);
                    for(int i=0;i<pixels.length;i++)pixels[i]|=0xff000000;
                    post(()->{
                        bitmap.setPixels(pixels,0,W,0,0,W,H);
                        invalidate();
                        queued.set(false);
                    });
                }
                Thread.sleep(90);
            }
        }catch(Exception e){android.util.Log.e("InkDroidNative","Panel",e);}
    }
}
