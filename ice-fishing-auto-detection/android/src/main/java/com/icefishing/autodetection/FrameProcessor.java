package com.icefishing.autodetection;

import android.media.Image;
import java.nio.ByteBuffer;

public class FrameProcessor {

    public static final int GRID_WIDTH = 96;
    public static final int GRID_HEIGHT = 96;

    public byte[] extractRgbGrid(Image image) {
        if (image == null) return null;

        Image.Plane[] planes = image.getPlanes();
        if (planes == null || planes.length == 0) return null;

        Image.Plane plane = planes[0];
        ByteBuffer buffer = plane.getBuffer().duplicate();

        int pixelStride = plane.getPixelStride();
        int rowStride = plane.getRowStride();
        int width = image.getWidth();
        int height = image.getHeight();

        if (width <= 0 || height <= 0 ||
            pixelStride < 3 || rowStride <= 0) return null;

        int base = buffer.position();

        byte[] rgb = new byte[GRID_WIDTH * GRID_HEIGHT * 3];

        for (int gy = 0; gy < GRID_HEIGHT; gy++) {
            int y = Math.min(height - 1, gy * height / GRID_HEIGHT);

            for (int gx = 0; gx < GRID_WIDTH; gx++) {
                int x = Math.min(width - 1, gx * width / GRID_WIDTH);

                int src = base + y * rowStride + x * pixelStride;

                if (src < 0 || src + 2 >= buffer.limit()) return null;

                int dst = (gy * GRID_WIDTH + gx) * 3;

                rgb[dst] = buffer.get(src);
                rgb[dst + 1] = buffer.get(src + 1);
                rgb[dst + 2] = buffer.get(src + 2);
            }
        }

        return rgb;
    }

    public float calculateFrameDifference(byte[] previous, byte[] current) {
        if (previous == null || current == null ||
            previous.length != current.length || current.length == 0) {
            return 100f;
        }

        long total = 0;

        for (int i = 0; i < current.length; i++) {
            total += Math.abs(
                (previous[i] & 255) - (current[i] & 255)
            );
        }

        return (float) total / current.length;
    }

    public boolean isFrameStable(byte[] previous, byte[] current) {
        return calculateFrameDifference(previous, current) <= 8f;
    }

    public boolean hasSignificantChange(byte[] previous, byte[] current) {
        if (previous == null || current == null ||
            previous.length != current.length) return false;

        return calculateFrameDifference(previous, current) >= 12f;
    }
}
