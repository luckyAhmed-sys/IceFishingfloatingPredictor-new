package com.icefishing.autodetection;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import androidx.activity.result.ActivityResult;
import com.getcapacitor.*;
import com.getcapacitor.annotation.*;

@CapacitorPlugin(name = "IceFishingAutoDetection")
public class IceFishingAutoDetectionPlugin extends Plugin {
    public static final String ACTION_DETECTION_RESULT = "com.icefishing.autodetection.DETECTION_RESULT";
    public static final String ACTION_SCREEN_CHANGE = "com.icefishing.autodetection.SCREEN_CHANGE";
    private int resultCode, width, height, density;
    private Intent projectionData;
    private boolean receiverRegistered;

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (intent == null) return;
            if (ACTION_SCREEN_CHANGE.equals(intent.getAction())) {
                JSObject event = new JSObject();
                event.put("timestamp", intent.getLongExtra("timestamp", System.currentTimeMillis()));
                event.put("difference", intent.getFloatExtra("difference", 0f));
                notifyListeners("screenChange", event);
                return;
            }
            String category = intent.getStringExtra("category");
            if (category == null) return;
            JSObject event = new JSObject();
            event.put("category", category);
            event.put("confidence", intent.getFloatExtra("confidence", 0f));
            event.put("timestamp", intent.getLongExtra("timestamp", System.currentTimeMillis()));
            notifyListeners("detectionResult", event);
        }
    };

    @Override public void load() {
        super.load();
        IntentFilter filter = new IntentFilter(ACTION_SCREEN_CHANGE);
        filter.addAction(ACTION_DETECTION_RESULT);
        if (Build.VERSION.SDK_INT >= 33) getContext().registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
        else getContext().registerReceiver(receiver, filter);
        receiverRegistered = true;
    }

    @PluginMethod public void echo(PluginCall call) {
        JSObject result = new JSObject();
        result.put("value", call.getString("value", ""));
        call.resolve(result);
    }

    @PluginMethod public void requestScreenCapture(PluginCall call) {
        MediaProjectionManager manager = (MediaProjectionManager) getContext().getSystemService(Context.MEDIA_PROJECTION_SERVICE);
        if (manager == null) { call.reject("MediaProjection service unavailable"); return; }
        startActivityForResult(call, manager.createScreenCaptureIntent(), "capturePermissionResult");
    }

    @ActivityCallback private void capturePermissionResult(PluginCall call, ActivityResult result) {
        if (call == null) return;
        if (result.getResultCode() != Activity.RESULT_OK || result.getData() == null) {
            call.reject("Screen capture permission denied"); return;
        }
        resultCode = result.getResultCode();
        projectionData = result.getData();
        android.util.DisplayMetrics metrics = getContext().getResources().getDisplayMetrics();
        width = metrics.widthPixels; height = metrics.heightPixels; density = metrics.densityDpi;
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(getContext())) {
            Intent settingsIntent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getContext().getPackageName()));
            startActivityForResult(call, settingsIntent, "overlayPermissionResult");
            return;
        }
        startServices(call);
    }

    @ActivityCallback private void overlayPermissionResult(PluginCall call, ActivityResult result) {
        if (call == null) return;
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(getContext())) {
            call.reject("Allow Display over other apps, then try again"); return;
        }
        startServices(call);
    }

    private void startServices(PluginCall call) {
        Intent captureIntent = new Intent(getContext(), ScreenCaptureService.class);
        captureIntent.putExtra("resultCode", resultCode);
        captureIntent.putExtra("resultData", projectionData);
        captureIntent.putExtra("width", width);
        captureIntent.putExtra("height", height);
        captureIntent.putExtra("density", density);
        try {
            if (Build.VERSION.SDK_INT >= 26) getContext().startForegroundService(captureIntent);
            else getContext().startService(captureIntent);
            Intent overlayIntent = new Intent(getContext(), FloatingOverlayService.class);
            if (getContext().startService(overlayIntent) == null) throw new IllegalStateException("Overlay service did not start");
            JSObject response = new JSObject();
            response.put("success", true);
            response.put("message", "Screen capture and floating overlay start requested");
            call.resolve(response);
        } catch (Exception e) {
            getContext().stopService(new Intent(getContext(), ScreenCaptureService.class));
            getContext().stopService(new Intent(getContext(), FloatingOverlayService.class));
            call.reject("Could not start capture/overlay service: " + e.getMessage(), e);
        }
    }

    @PluginMethod public void stopScreenCapture(PluginCall call) {
        getContext().stopService(new Intent(getContext(), ScreenCaptureService.class));
        getContext().stopService(new Intent(getContext(), FloatingOverlayService.class));
        JSObject response = new JSObject();
        response.put("success", true);
        response.put("message", "Detection stopped");
        call.resolve(response);
    }

    @Override protected void handleOnDestroy() {
        if (receiverRegistered) {
            try { getContext().unregisterReceiver(receiver); } catch (Exception ignored) { }
            receiverRegistered = false;
        }
        super.handleOnDestroy();
    }
}
