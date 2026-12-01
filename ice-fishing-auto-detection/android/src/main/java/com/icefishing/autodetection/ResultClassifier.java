package com.icefishing.autodetection;

import java.util.HashMap;
import java.util.Map;

/** Classifies the sector directly beneath the game's fixed 12-o'clock pointer. */
public final class ResultClassifier {
    public static final class Detection {
        public final String category;
        public final float confidence, centerX, centerY, radius;
        Detection(String c,float q,WheelCalibration.Geometry g) {
            category=c; confidence=q; centerX=g.cx; centerY=g.cy; radius=g.radius;
        }
    }
    private final WheelCalibration calibration=new WheelCalibration();

    private static String colorClass(int r,int g,int b) {
        int max=Math.max(r,Math.max(g,b)), min=Math.min(r,Math.min(g,b));
        if(max<35) return null;
        float sat=(max-min)/(float)max, bright=max/255f;
        if(sat<.22f) {
            if(bright>.76f) return "WHITE_LEAF";
            if(bright>.25f && bright<.73f) return "GRAY_LEAF";
            return null;
        }
        float h;
        if(max==r) h=60f*(((g-b)/(float)(max-min))%6f);
        else if(max==g) h=60f*(((b-r)/(float)(max-min))+2f);
        else h=60f*(((r-g)/(float)(max-min))+4f);
        if(h<0) h+=360f;
        if(h>=185&&h<=255&&sat>.25f) return "LIL_BLUES";
        if(h>=15&&h<49&&sat>.30f) return "BIG_ORANGES";
        if((h<15||h>=345)&&sat>.30f) return "HUGE_REDS";
        return null;
    }
    private static String at(byte[] f,int x,int y) {
        if(x<0||y<0||x>=FrameProcessor.GRID_WIDTH||y>=FrameProcessor.GRID_HEIGHT) return null;
        int i=(y*FrameProcessor.GRID_WIDTH+x)*3;
        return colorClass(f[i]&255,f[i+1]&255,f[i+2]&255);
    }

    public Detection classify(byte[] frame) {
        WheelCalibration.Geometry g=calibration.locate(frame);
        if(g==null) return null;
        Map<String,Integer> votes=new HashMap<>();
        int valid=0;
        // The video shows the coloured result strip crossing the 12-o'clock
        // pointer. Sample several nearby points just inside the outer rim,
        // not the inner hub where all sectors converge.
        final float[] radial={.76f,.82f,.87f};
        final float[] angles={-2.5f,-1.25f,0f,1.25f,2.5f};
        for(float rf:radial) for(float deg:angles) {
            double a=Math.toRadians(-90.0+deg);
            int x=Math.round(g.cx+(float)Math.cos(a)*g.radius*rf);
            int y=Math.round(g.cy+(float)Math.sin(a)*g.radius*rf);
            String c=at(frame,x,y);
            if(c!=null) { votes.put(c,votes.getOrDefault(c,0)+1); valid++; }
        }
        String winner=null; int count=0;
        for(Map.Entry<String,Integer> e:votes.entrySet()) if(e.getValue()>count) { winner=e.getKey(); count=e.getValue(); }
        // Require a strong local majority; uncertain/covered pointer frames are ignored.
        if(winner==null || valid<6 || count<5 || count/(float)valid<.60f) return null;
        float confidence=Math.min(.98f,count/15f);
        return new Detection(winner,confidence,g);
    }
}
