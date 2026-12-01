package com.icefishing.autodetection;

/** Video-calibrated wheel locator. Coordinates are in the 180x400 RGB grid. */
public final class WheelCalibration {
    public static final class Geometry {
        public final float cx, cy, radius, score;
        Geometry(float x, float y, float r, float s) { cx=x; cy=y; radius=r; score=s; }
    }

    // Measured from the supplied gameplay recording: NEXT GAME SOON layout and
    // PLACE YOUR BETS layout respectively (720x1600 source -> 180x400 grid).
    private static final float[][] VIDEO_LAYOUTS = {
        {90f, 132f, 91f},
        {90f, 95f, 69f}
    };

    private static float luminance(byte[] d, int x, int y) {
        int i=(y*FrameProcessor.GRID_WIDTH+x)*3;
        return .2126f*(d[i]&255)+.7152f*(d[i+1]&255)+.0722f*(d[i+2]&255);
    }
    private static float sample(byte[] d, int x, int y) {
        if(x<1||y<1||x>=FrameProcessor.GRID_WIDTH-1||y>=FrameProcessor.GRID_HEIGHT-1) return -1;
        return luminance(d,x,y);
    }

    private static Geometry scoreCandidate(byte[] rgb,int cx,int cy,int radius) {
        float score=0; int n=0;
        // Sample 32 radial positions across the visible rim; avoid the pointer at 12 o'clock.
        for(int k=0;k<32;k++) {
            double a=2.0*Math.PI*(k+.5)/32.0;
            float dx=(float)Math.cos(a), dy=(float)Math.sin(a);
            int x1=Math.round(cx+(radius-2)*dx), y1=Math.round(cy+(radius-2)*dy);
            int x2=Math.round(cx+(radius+2)*dx), y2=Math.round(cy+(radius+2)*dy);
            float in=sample(rgb,x1,y1), out=sample(rgb,x2,y2);
            if(in>=0&&out>=0) { score+=Math.abs(in-out); n++; }
        }
        if(n<27) return null;
        return new Geometry(cx,cy,radius,score/n);
    }

    public Geometry locate(byte[] rgb) {
        if(rgb==null || rgb.length!=FrameProcessor.GRID_WIDTH*FrameProcessor.GRID_HEIGHT*3) return null;
        Geometry best=null;
        // Search only near the two geometries actually visible in the supplied video.
        // This avoids matching unrelated circles elsewhere on the screen and cuts CPU cost.
        for(float[] layout:VIDEO_LAYOUTS) {
            int bx=Math.round(layout[0]), by=Math.round(layout[1]), br=Math.round(layout[2]);
            for(int cy=by-5;cy<=by+5;cy+=2) {
                for(int cx=bx-4;cx<=bx+4;cx+=2) {
                    for(int r=br-5;r<=br+5;r+=2) {
                        Geometry g=scoreCandidate(rgb,cx,cy,r);
                        if(g!=null && (best==null || g.score>best.score)) best=g;
                    }
                }
            }
        }
        return best!=null && best.score>=7.0f ? best : null;
    }
}
