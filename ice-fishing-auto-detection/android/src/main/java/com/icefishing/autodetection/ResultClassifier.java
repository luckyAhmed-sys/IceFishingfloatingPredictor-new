package com.icefishing.autodetection;

public class ResultClassifier {

    private static final int GRID = 96;

    // Initial estimated pointer sampling position.
    // These coordinates will need calibration against the game layout.
    private static final float POINTER_X = 0.50f;
    private static final float POINTER_Y = 0.22f;
    private static final int SAMPLE_RADIUS = 3;

    public static class Detection {
        public final String category;
        public final float confidence;

        Detection(String category, float confidence) {
            this.category = category;
            this.confidence = confidence;
        }
    }

    public Detection classify(byte[] rgb) {
        if (rgb == null || rgb.length != GRID * GRID * 3) {
            return null;
        }

        int cx = Math.round(POINTER_X * (GRID - 1));
        int cy = Math.round(POINTER_Y * (GRID - 1));

        long red = 0, green = 0, blue = 0;
        int count = 0;

        for (int y = cy - SAMPLE_RADIUS; y <= cy + SAMPLE_RADIUS; y++) {
            for (int x = cx - SAMPLE_RADIUS; x <= cx + SAMPLE_RADIUS; x++) {
                if (x < 0 || y < 0 || x >= GRID || y >= GRID) continue;

                int i = (y * GRID + x) * 3;

                red += rgb[i] & 255;
                green += rgb[i + 1] & 255;
                blue += rgb[i + 2] & 255;
                count++;
            }
        }

        if (count == 0) return null;

        float r = red / (float) count;
        float g = green / (float) count;
        float b = blue / (float) count;

        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float delta = max - min;

        float brightness = max / 255f;
        float saturation = max == 0 ? 0 : delta / max;

        if (saturation < 0.18f) {
            if (brightness >= 0.78f) {
                return new Detection("WHITE_LEAF", 0.80f);
            }

            if (brightness >= 0.25f && brightness <= 0.70f) {
                return new Detection("GRAY_LEAF", 0.80f);
            }

            return null;
        }

        float hue;

        if (delta == 0) {
            hue = 0;
        } else if (max == r) {
            hue = 60f * (((g - b) / delta) % 6f);
        } else if (max == g) {
            hue = 60f * (((b - r) / delta) + 2f);
        } else {
            hue = 60f * (((r - g) / delta) + 4f);
        }

        if (hue < 0) hue += 360f;

        if (hue >= 185 && hue <= 255 && saturation >= 0.30f) {
            return new Detection("LIL_BLUES", 0.80f);
        }

        if (hue >= 15 && hue <= 48 && saturation >= 0.35f) {
            return new Detection("BIG_ORANGES", 0.80f);
        }

        if ((hue <= 15 || hue >= 345) && saturation >= 0.35f) {
            return new Detection("HUGE_REDS", 0.80f);
        }

        return null;
    }
}
