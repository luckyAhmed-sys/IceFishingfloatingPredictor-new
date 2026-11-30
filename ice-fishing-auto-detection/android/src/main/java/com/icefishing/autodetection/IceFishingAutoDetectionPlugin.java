package com.icefishing.autodetection;

import android.app.Activity;
import android.content.*;
import android.hardware.display.DisplayManager;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import androidx.activity.result.ActivityResult;
import com.getcapacitor.*;
import com.getcapacitor.annotation.*;

@CapacitorPlugin(name="IceFishingAutoDetection")
public class IceFishingAutoDetectionPlugin extends Plugin {
    public static final String ACTION_DETECTION_RESULT="com.icefishing.autodetection.DETECTION_RESULT";
    public static final String ACTION_SCREEN_CHANGE="com.icefishing.autodetection.SCREEN_CHANGE";
    private int resultCode,width,height,density;
    private Intent projectionData;
    private boolean receiverRegistered=false;

    private final BroadcastReceiver receiver=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){
            if(i==null)return;
            if(ACTION_SCREEN_CHANGE.equals(i.getAction())){
                JSObject o=new JSObject(); o.put("timestamp",i.getLongExtra("timestamp",System.currentTimeMillis()));
                o.put("difference",i.getFloatExtra("difference",0)); notifyListeners("screenChange",o); return;
            }
            String cat=i.getStringExtra("category"); if(cat==null)return;
            JSObject o=new JSObject(); o.put("category",cat);
            o.put("confidence",i.getFloatExtra("confidence",0));
            o.put("timestamp",i.getLongExtra("timestamp",System.currentTimeMillis()));
            notifyListeners("detectionResult",o);
        }
    };

    @Override public void load(){
        super.load(); IntentFilter f=new IntentFilter(ACTION_SCREEN_CHANGE); f.addAction(ACTION_DETECTION_RESULT);
        if(Build.VERSION.SDK_INT>=33)getContext().registerReceiver(receiver,f,Context.RECEIVER_NOT_EXPORTED);
        else getContext().registerReceiver(receiver,f);
        receiverRegistered=true;
    }

    @PluginMethod public void echo(PluginCall call){JSObject o=new JSObject();o.put("value",call.getString("value",""));call.resolve(o);}

    @PluginMethod public void requestScreenCapture(PluginCall call){
        MediaProjectionManager m=(MediaProjectionManager)getContext().getSystemService(Context.MEDIA_PROJECTION_SERVICE);
        if(m==null){call.reject("MediaProjection service unavailable");return;}
        startActivityForResult(call,m.createScreenCaptureIntent(),"capturePermissionResult");
    }

    @ActivityCallback private void capturePermissionResult(PluginCall call,ActivityResult result){
        if(call==null)return;
        if(result.getResultCode()!=Activity.RESULT_OK||result.getData()==null){call.reject("Screen capture permission denied");return;}
        resultCode=result.getResultCode(); projectionData=result.getData();
        android.util.DisplayMetrics dm=getContext().getResources().getDisplayMetrics();
        width=dm.widthPixels;height=dm.heightPixels;density=dm.densityDpi;
        if(Build.VERSION.SDK_INT>=23&&!Settings.canDrawOverlays(getContext())){
            Intent s=new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getContext().getPackageName()));
            startActivityForResult(call,s,"overlayPermissionResult"); return;
        }
        startServices(call);
    }

    @ActivityCallback private void overlayPermissionResult(PluginCall call,ActivityResult result){
        if(call==null)return;
        if(Build.VERSION.SDK_INT>=23&&!Settings.canDrawOverlays(getContext())){call.reject("Allow Display over other apps, then try again");return;}
        startServices(call);
    }

    private void startServices(PluginCall call){
        try{
            Intent cap=new Intent(getContext(),ScreenCaptureService.class);
            cap.putExtra("resultCode",resultCode);cap.putExtra("resultData",projectionData);
            cap.putExtra("width",width);cap.putExtra("height",height);cap.putExtra("density",density);
            if(Build.VERSION.SDK_INT>=26)getContext().startForegroundService(cap);else getContext().startService(cap);
            Intent overlay=new Intent(getContext(),FloatingOverlayService.class);
            if(getContext().startService(overlay)==null)throw new IllegalStateException("Overlay service did not start");
            JSObject o=new JSObject();o.put("success",true);o.put("message","Capture and overlay start requested");call.resolve(o);
        }catch(Exception e){call.reject("Could not start capture/overlay service: "+e.getMessage(),e);}
    }

    @PluginMethod public void stopScreenCapture(PluginCall call){
        getContext().stopService(new Intent(getContext(),ScreenCaptureService.class));
        getContext().stopService(new Intent(getContext(),FloatingOverlayService.class));
        JSObject o=new JSObject();o.put("success",true);o.put("message","Detection stopped");call.resolve(o);
    }

    @Override protected void handleOnDestroy(){
        if(receiverRegistered){try{getContext().unregisterReceiver(receiver);}catch(Exception ignored){}receiverRegistered=false;}
        super.handleOnDestroy();
    }
}
