package com.icefishing.autodetection;

import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.WindowManager;
import android.widget.TextView;

public class FloatingOverlayService extends Service {

    private static final String TAG = "IceFishingOverlay";

    private WindowManager windowManager;
    private TextView panel;
    private WindowManager.LayoutParams params;
    private BroadcastReceiver receiver;
    private float touchX, touchY;
    private int startX, startY;

    private final BroadcastReceiver statusReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null || panel == null) return;

            if (IceFishingAutoDetectionPlugin.ACTION_SCREEN_CHANGE.equals(intent.getAction())) {
                float difference = intent.getFloatExtra("difference", 0);
                panel.post(() -> panel.setText(
                    "ICE FISHING PREDICTOR\nScreen monitoring: ACTIVE\nScreen change: "
                    + String.format("%.2f", difference)
                    + "\nWaiting for game result..."
                ));
            } else if (IceFishingAutoDetectionPlugin.ACTION_DETECTION_RESULT.equals(intent.getAction())) {
                String category = intent.getStringExtra("category");
                float confidence = intent.getFloatExtra("confidence", 0);
                panel.post(() -> panel.setText(
                    "ICE FISHING PREDICTOR\nDetection received\nResult: "
                    + category + "\nConfidence: "
                    + String.format("%.1f%%", confidence * 100)
                ));
            }
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
            !Settings.canDrawOverlays(this)) {
            Log.e(TAG, "Overlay permission is NOT granted");
            stopSelf();
            return;
        }

        Log.i(TAG, "Overlay permission granted");
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        createPanel();
        registerStatusReceiver();
    }

    private void createPanel() {
        panel = new TextView(this);
        panel.setText("ICE FISHING PREDICTOR\nScreen monitoring: ACTIVE\nWaiting for game result...");
        panel.setTextColor(0xFFFFFFFF);
        panel.setTextSize(13);
        panel.setPadding(24, 18, 24, 18);
        panel.setGravity(Gravity.CENTER_VERTICAL);

        GradientDrawable background = new GradientDrawable();
        background.setColor(0xEE17212B);
        background.setCornerRadius(22);
        background.setStroke(2, 0xFF39B7A5);
        panel.setBackground(background);

        int overlayType = Build.VERSION.SDK_INT >= 26
            ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            : WindowManager.LayoutParams.TYPE_PHONE;

        params = new WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        );

        params.gravity = Gravity.TOP | Gravity.START;
        params.x = 24;
        params.y = 160;

        panel.setOnTouchListener((view, event) -> {
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    touchX = event.getRawX();
                    touchY = event.getRawY();
                    startX = params.x;
                    startY = params.y;
                    return true;

                case MotionEvent.ACTION_MOVE:
                    params.x = startX + (int) (event.getRawX() - touchX);
                    params.y = startY + (int) (event.getRawY() - touchY);
                    try {
                        windowManager.updateViewLayout(panel, params);
                    } catch (Exception ignored) {}
                    return true;
            }
            return false;
        });

        try {
            windowManager.addView(panel, params);
            Log.i(TAG, "Floating overlay added successfully");
        } catch (Exception e) {
            Log.e(TAG, "Unable to add floating overlay", e);
            stopSelf();
        }
    }

    private void registerStatusReceiver() {
        IntentFilter filter = new IntentFilter();
        filter.addAction(IceFishingAutoDetectionPlugin.ACTION_SCREEN_CHANGE);
        filter.addAction(IceFishingAutoDetectionPlugin.ACTION_DETECTION_RESULT);

        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(statusReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(statusReceiver, filter);
        }
        receiver = statusReceiver;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        if (receiver != null) {
            try { unregisterReceiver(receiver); } catch (Exception ignored) {}
            receiver = null;
        }
        if (panel != null && windowManager != null) {
            try { windowManager.removeView(panel); } catch (Exception ignored) {}
            panel = null;
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
