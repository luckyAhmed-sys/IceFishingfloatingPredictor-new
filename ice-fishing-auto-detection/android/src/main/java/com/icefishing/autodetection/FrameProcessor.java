package com.icefishing.autodetection;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.media.Image;
import java.nio.ByteBuffer;

/** Converts captured frames and measures changes only inside the calibrated wheel. */
public final class FrameProcessor {
    public static final int GRID_WIDTH = 180;
    public static final int GRID_HEIGHT = 400;
    private static final int RGB_CHANNELS = 3;
    private final WheelCalibration calibration = new WheelCalibration();

    public byte[] extractRgbGrid(Image image) {
        if (image == null || image.getPlanes() == null || image.getPlanes().length == 0) return null;
        Image.Plane plane = image.getPlanes()[0];
        ByteBuffer buffer = plane.getBuffer().duplicate();
        int pixelStride = plane.getPixelStride(), rowStride = plane.getRowStride();
        int width = image.getWidth(), height = image.getHeight(), base = buffer.position();
        if (width <= 0 || height <= 0 || pixelStride < 4 || rowStride <= 0) return null;
        byte[] output = new byte[GRID_WIDTH * GRID_HEIGHT * RGB_CHANNELS];
        for (int gy = 0; gy < GRID_HEIGHT; gy++) {
            int y = Math.min(height - 1, (int) ((gy + .5) * height / GRID_HEIGHT));
            for (int gx = 0; gx < GRID_WIDTH; gx++) {
                int x = Math.min(width - 1, (int) ((gx + .5) * width / GRID_WIDTH));
                int source = base + y * rowStride + x * pixelStride;
                if (source < base || source + 2 >= buffer.limit()) return null;
                int target = (gy * GRID_WIDTH + gx) * RGB_CHANNELS;
                output[target] = buffer.get(source); output[target + 1] = buffer.get(source + 1); output[target + 2] = buffer.get(source + 2);
            }
        }
        return output;
    }

    /** Makes an independent full-resolution bitmap before the Image is closed. */
    public Bitmap extractBitmap(Image image) {
        if (image == null || image.getPlanes() == null || image.getPlanes().length == 0) return null;
        Image.Plane plane = image.getPlanes()[0];
        ByteBuffer buffer = plane.getBuffer().duplicate();
        int width = image.getWidth(), height = image.getHeight();
        int pixelStride = plane.getPixelStride(), rowStride = plane.getRowStride(), base = buffer.position();
        if (width <= 0 || height <= 0 || pixelStride < 4 || rowStride <= 0) return null;
        int[] pixels = new int[width * height];
        for (int y = 0; y < height; y++) {
            int row = base + y * rowStride;
            for (int x = 0; x < width; x++) {
                int i = row + x * pixelStride;
                if (i + 2 >= buffer.limit()) return null;
                pixels[y * width + x] = Color.rgb(buffer.get(i) & 255, buffer.get(i + 1) & 255, buffer.get(i + 2) & 255);
            }
        }
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        bitmap.setPixels(pixels, 0, width, 0, 0, width, height);
        return bitmap;
    }

    /** Difference of corresponding pixels inside the wheel disk only. */
    public float calculateFrameDifference(byte[] a, byte[] b) {
        if (!valid(a) || !valid(b)) return 0f;
        WheelCalibration.Geometry ga = calibration.locate(a), gb = calibration.locate(b);
        if (ga == null || gb == null) return 0f;
        if (Math.abs(ga.cx - gb.cx) > 3f || Math.abs(ga.cy - gb.cy) > 3f || Math.abs(ga.radius - gb.radius) > 4f) return 0f;
        int cx = Math.round((ga.cx + gb.cx) / 2f), cy = Math.round((ga.cy + gb.cy) / 2f);
        float radius = Math.min(ga.radius, gb.radius) * .88f;
        long sum = 0; int samples = 0;
        int minX = Math.max(0, (int)(cx-radius)), maxX = Math.min(GRID_WIDTH-1, (int)(cx+radius));
        int minY = Math.max(0, (int)(cy-radius)), maxY = Math.min(GRID_HEIGHT-1, (int)(cy+radius));
        for (int y=minY; y<=maxY; y+=2) for (int x=minX; x<=maxX; x+=2) {
            int dx=x-cx, dy=y-cy; if (dx*dx+dy*dy > radius*radius) continue;
            int i=(y*GRID_WIDTH+x)*RGB_CHANNELS;
            sum += Math.abs((a[i]&255)-(b[i]&255));
            sum += Math.abs((a[i+1]&255)-(b[i+1]&255));
            sum += Math.abs((a[i+2]&255)-(b[i+2]&255)); samples += 3;
        }
        return samples == 0 ? 0f : (float)sum/samples;
    }
    public boolean isFrameStable(byte[] a, byte[] b) { return calculateFrameDifference(a,b) <= 2.2f; }
    public boolean hasSignificantChange(byte[] a, byte[] b) { return calculateFrameDifference(a,b) >= 5.0f; }
    private boolean valid(byte[] a) { return a != null && a.length == GRID_WIDTH*GRID_HEIGHT*RGB_CHANNELS; }
}
