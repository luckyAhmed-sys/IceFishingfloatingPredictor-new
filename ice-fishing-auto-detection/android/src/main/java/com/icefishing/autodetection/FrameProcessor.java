package com.icefishing.autodetection;

import android.media.Image;
import java.nio.ByteBuffer;

public class FrameProcessor {

    public static final int GRID_WIDTH = 96;
    public static final int GRID_HEIGHT = 96;

    private static final int TILES = 4;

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

        // Scan the complete screen without assuming wheel coordinates.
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

    public float calculateFrameDifference(
        byte[] previous, byte[] current
    ) {
        if (!validFrames(previous, current)) return 100f;

        long total = 0;

        for (int i = 0; i < current.length; i++) {
            total += Math.abs(
                (previous[i] & 255) - (current[i] & 255)
            );
        }

        return (float) total / current.length;
    }

    public float[] calculateTileDifferences(
        byte[] previous, byte[] current
    ) {
        float[] result = new float[TILES * TILES];

        if (!validFrames(previous, current)) return result;

        for (int ty = 0; ty < TILES; ty++) {
            for (int tx = 0; tx < TILES; tx++) {
                int xStart = tx * GRID_WIDTH / TILES;
                int xEnd = (tx + 1) * GRID_WIDTH / TILES;
                int yStart = ty * GRID_HEIGHT / TILES;
                int yEnd = (ty + 1) * GRID_HEIGHT / TILES;

                long total = 0;
                int count = 0;

                for (int y = yStart; y < yEnd; y++) {
                    for (int x = xStart; x < xEnd; x++) {
                        int i = (y * GRID_WIDTH + x) * 3;

                        for (int c = 0; c < 3; c++) {
                            total += Math.abs(
                                (previous[i + c] & 255) -
                                (current[i + c] & 255)
                            );
                            count++;
                        }
                    }
                }

                result[ty * TILES + tx] =
                    count == 0 ? 0f : (float) total / count;
            }
        }

        return result;
    }

    public String getMotionSummary(
        byte[] previous, byte[] current
    ) {
        float[] tiles = calculateTileDifferences(previous, current);

        StringBuilder summary = new StringBuilder();

        for (int y = 0; y < TILES; y++) {
            if (y > 0) summary.append(" | ");

            for (int x = 0; x < TILES; x++) {
                if (x > 0) summary.append(", ");

                summary.append("T")
                    .append(y * TILES + x + 1)
                    .append("=")
                    .append(String.format(
                        java.util.Locale.US,
                        "%.1f",
                        tiles[y * TILES + x]
                    ));
            }
        }

        return summary.toString();
    }

    private boolean validFrames(byte[] previous, byte[] current) {
        return previous != null &&
            current != null &&
            previous.length == current.length &&
            current.length == GRID_WIDTH * GRID_HEIGHT * 3;
    }

    public boolean isFrameStable(byte[] previous, byte[] current) {
        return calculateFrameDifference(previous, current) <= 8f;
    }

    public boolean hasSignificantChange(
        byte[] previous, byte[] current
    ) {
        return validFrames(previous, current) &&
            calculateFrameDifference(previous, current) >= 12f;
    }
}
