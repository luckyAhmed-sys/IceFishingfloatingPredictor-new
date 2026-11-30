package com.icefishing.autodetection;

import android.media.Image;
import java.nio.ByteBuffer;

public class FrameProcessor {
    public static final int GRID_WIDTH = 96, GRID_HEIGHT = 96;

    public byte[] extractRgbGrid(Image image) {
        if (image == null || image.getPlanes() == null || image.getPlanes().length == 0) return null;
        Image.Plane plane = image.getPlanes()[0];
        ByteBuffer b = plane.getBuffer().duplicate();
        int ps = plane.getPixelStride(), rs = plane.getRowStride();
        int w = image.getWidth(), h = image.getHeight(), base = b.position();
        if (w <= 0 || h <= 0 || ps < 3 || rs <= 0) return null;
        byte[] out = new byte[GRID_WIDTH * GRID_HEIGHT * 3];
        for (int gy=0; gy<GRID_HEIGHT; gy++) {
            int y = Math.min(h-1, gy*h/GRID_HEIGHT);
            for (int gx=0; gx<GRID_WIDTH; gx++) {
                int x = Math.min(w-1, gx*w/GRID_WIDTH);
                int src = base + y*rs + x*ps;
                if (src < 0 || src+2 >= b.limit()) return null;
                int dst = (gy*GRID_WIDTH+gx)*3;
                out[dst]=b.get(src); out[dst+1]=b.get(src+1); out[dst+2]=b.get(src+2);
            }
        }
        return out;
    }

    public float calculateFrameDifference(byte[] a, byte[] b) {
        if (!valid(a,b)) return 100f;
        long sum=0;
        for (int i=0;i<b.length;i++) sum += Math.abs((a[i]&255)-(b[i]&255));
        return (float)sum/b.length;
    }
    public boolean isFrameStable(byte[] a, byte[] b) { return calculateFrameDifference(a,b) <= 8f; }
    public boolean hasSignificantChange(byte[] a, byte[] b) { return valid(a,b) && calculateFrameDifference(a,b) >= 12f; }
    private boolean valid(byte[] a, byte[] b) {
        return a != null && b != null && a.length == b.length &&
            b.length == GRID_WIDTH*GRID_HEIGHT*3;
    }
}
