package com.icefishing.autodetection;

public class ResultClassifier {
    private static final int GRID = 96;
    // Initial estimated sample point near the fixed top pointer; must be calibrated on-device.
    private static final float POINTER_X = 0.50f, POINTER_Y = 0.22f;
    private static final int RADIUS = 3;

    public static class Detection {
        public final String category;
        public final float confidence;
        Detection(String c, float f) { category=c; confidence=f; }
    }

    public Detection classify(byte[] rgb) {
        if (rgb == null || rgb.length != GRID*GRID*3) return null;
        int cx=Math.round(POINTER_X*(GRID-1)), cy=Math.round(POINTER_Y*(GRID-1));
        long rr=0,gg=0,bb=0; int n=0;
        for(int y=cy-RADIUS;y<=cy+RADIUS;y++) for(int x=cx-RADIUS;x<=cx+RADIUS;x++) {
            if(x<0||y<0||x>=GRID||y>=GRID) continue;
            int i=(y*GRID+x)*3; rr+=rgb[i]&255; gg+=rgb[i+1]&255; bb+=rgb[i+2]&255; n++;
        }
        if(n==0) return null;
        float r=rr/(float)n,g=gg/(float)n,b=bb/(float)n;
        float max=Math.max(r,Math.max(g,b)), min=Math.min(r,Math.min(g,b));
        float delta=max-min, sat=max==0?0:delta/max, bright=max/255f;
        if(sat<0.18f) {
            if(bright>=0.78f) return new Detection("WHITE_LEAF",0.72f);
            if(bright>=0.25f&&bright<=0.70f) return new Detection("GRAY_LEAF",0.70f);
            return null;
        }
        float hue;
        if(delta==0) hue=0;
        else if(max==r) hue=60f*(((g-b)/delta)%6f);
        else if(max==g) hue=60f*(((b-r)/delta)+2f);
        else hue=60f*(((r-g)/delta)+4f);
        if(hue<0) hue+=360f;
        if(hue>=185&&hue<=255&&sat>=0.30f) return new Detection("LIL_BLUES",0.72f);
        if(hue>=15&&hue<=48&&sat>=0.35f) return new Detection("BIG_ORANGES",0.72f);
        if((hue<=15||hue>=345)&&sat>=0.35f) return new Detection("HUGE_REDS",0.72f);
        return null;
    }
}
