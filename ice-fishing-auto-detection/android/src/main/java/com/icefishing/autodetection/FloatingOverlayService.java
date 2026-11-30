package com.icefishing.autodetection;

import android.app.Service;
import android.content.*;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.TextView;

public class FloatingOverlayService extends Service {
    private WindowManager wm;
    private TextView panel;
    private WindowManager.LayoutParams lp;
    private BroadcastReceiver receiver;
    private float downX,downY; private int startX,startY;

    @Override public void onCreate() {
        super.onCreate();
        if(Build.VERSION.SDK_INT>=23 && !Settings.canDrawOverlays(this)) { stopSelf(); return; }
        wm=(WindowManager)getSystemService(WINDOW_SERVICE);
        panel=new TextView(this);
        panel.setText("ICE FISHING PREDICTOR\nMonitoring active\nWaiting for settled result...");
        panel.setTextColor(0xffffffff); panel.setTextSize(13); panel.setPadding(22,16,22,16);
        panel.setGravity(Gravity.CENTER);
        GradientDrawable bg=new GradientDrawable(); bg.setColor(0xee17212b);
        bg.setCornerRadius(20); bg.setStroke(2,0xff39b7a5); panel.setBackground(bg);
        int type=Build.VERSION.SDK_INT>=26?WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY:
            WindowManager.LayoutParams.TYPE_PHONE;
        lp=new WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT);
        lp.gravity=Gravity.TOP|Gravity.START; lp.x=24; lp.y=160;
        panel.setOnTouchListener((v,e)->{
            if(e.getAction()==MotionEvent.ACTION_DOWN){downX=e.getRawX();downY=e.getRawY();startX=lp.x;startY=lp.y;return true;}
            if(e.getAction()==MotionEvent.ACTION_MOVE){lp.x=startX+(int)(e.getRawX()-downX);lp.y=startY+(int)(e.getRawY()-downY);try{wm.updateViewLayout(panel,lp);}catch(Exception ignored){}return true;}
            return e.getAction()==MotionEvent.ACTION_UP;
        });
        try { wm.addView(panel,lp); } catch(Exception e) { stopSelf(); return; }
        receiver=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){
            if(i==null||panel==null)return;
            if(IceFishingAutoDetectionPlugin.ACTION_DETECTION_RESULT.equals(i.getAction())){
                String cat=i.getStringExtra("category"); float conf=i.getFloatExtra("confidence",0);
                panel.setText("ICE FISHING PREDICTOR\nLAST RESULT: "+cat+
                    "\nSignal confidence: "+String.format(java.util.Locale.US,"%.0f%%",conf*100));
            } else if(IceFishingAutoDetectionPlugin.ACTION_SCREEN_CHANGE.equals(i.getAction())){
                panel.setText("ICE FISHING PREDICTOR\nMonitoring active\nWaiting for wheel to settle...");
            }
        }};
        IntentFilter f=new IntentFilter(); f.addAction(IceFishingAutoDetectionPlugin.ACTION_SCREEN_CHANGE);
        f.addAction(IceFishingAutoDetectionPlugin.ACTION_DETECTION_RESULT);
        if(Build.VERSION.SDK_INT>=33)registerReceiver(receiver,f,Context.RECEIVER_NOT_EXPORTED); else registerReceiver(receiver,f);
    }
    @Override public int onStartCommand(Intent i,int flags,int id){return START_NOT_STICKY;}
    @Override public void onDestroy(){
        if(receiver!=null)try{unregisterReceiver(receiver);}catch(Exception ignored){}
        if(panel!=null&&wm!=null)try{wm.removeView(panel);}catch(Exception ignored){}
        panel=null; super.onDestroy();
    }
    @Override public IBinder onBind(Intent i){return null;}
}
