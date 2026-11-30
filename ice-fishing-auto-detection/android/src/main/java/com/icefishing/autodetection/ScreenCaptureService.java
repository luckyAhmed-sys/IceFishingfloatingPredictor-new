package com.icefishing.autodetection;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.hardware.display.*;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.*;
import android.os.*;
import android.util.Log;

public class ScreenCaptureService extends Service {
    private static final String TAG = "IceFishingCapture";
    private static final String CHANNEL = "ice_fishing_capture";
    private MediaProjection projection;
    private VirtualDisplay display;
    private ImageReader reader;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final FrameProcessor processor = new FrameProcessor();
    private final ResultClassifier classifier = new ResultClassifier();
    private byte[] previous;
    private int stableFrames = 0;
    private boolean roundMoving = false;
    private boolean resultSent = false;
    private long lastChangeBroadcast = 0;

    @Override public void onCreate() {
        super.onCreate();
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel c = new NotificationChannel(CHANNEL,
                "Ice Fishing screen detection", NotificationManager.IMPORTANCE_LOW);
            getSystemService(NotificationManager.class).createNotificationChannel(c);
        }
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) { stopSelf(); return START_NOT_STICKY; }
        try {
            Notification.Builder nb = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
            Notification notification = nb.setContentTitle("Ice Fishing Predictor")
                .setContentText("Screen monitoring is active")
                .setSmallIcon(android.R.drawable.ic_menu_view).setOngoing(true).build();
            if (Build.VERSION.SDK_INT >= 29)
                startForeground(1001, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            else startForeground(1001, notification);

            int code = intent.getIntExtra("resultCode", 0);
            Intent data;
            if (Build.VERSION.SDK_INT >= 33)
                data = intent.getParcelableExtra("resultData", Intent.class);
            else data = intent.getParcelableExtra("resultData");
            int w = intent.getIntExtra("width", 0);
            int h = intent.getIntExtra("height", 0);
            int density = intent.getIntExtra("density", 0);
            if (data == null || w <= 0 || h <= 0 || density <= 0)
                throw new IllegalArgumentException("Missing screen-capture permission data or screen dimensions");

            MediaProjectionManager manager = (MediaProjectionManager)getSystemService(MEDIA_PROJECTION_SERVICE);
            projection = manager.getMediaProjection(code, data);
            if (projection == null) throw new IllegalStateException("MediaProjection could not start");

            projection.registerCallback(new MediaProjection.Callback() {
                @Override public void onStop() { stopCapture(); stopSelf(); }
            }, handler);

            previous = null; stableFrames = 0; roundMoving = false; resultSent = false;
            reader = ImageReader.newInstance(w, h, android.graphics.PixelFormat.RGBA_8888, 2);
            reader.setOnImageAvailableListener(r -> processLatestFrame(r), handler);
            display = projection.createVirtualDisplay("IceFishingScreen", w, h, density,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.getSurface(), null, handler);
            if (display == null) throw new IllegalStateException("Virtual display creation failed");
            Log.i(TAG, "Capture started");
        } catch (Exception e) {
            Log.e(TAG, "Unable to start capture", e);
            stopCapture(); stopForeground(true); stopSelf();
        }
        return START_NOT_STICKY;
    }

    private void processLatestFrame(ImageReader r) {
        Image image = null;
        try {
            image = r.acquireLatestImage();
            if (image == null) return;
            byte[] current = processor.extractRgbGrid(image);
            if (current == null) return;
            long now = System.currentTimeMillis();

            if (previous != null) {
                float diff = processor.calculateFrameDifference(previous, current);
                boolean changed = diff >= 12f;
                if (changed) {
                    roundMoving = true;
                    stableFrames = 0;
                } else if (diff <= 8f) {
                    stableFrames++;
                } else {
                    stableFrames = 0;
                }

                if (changed && now - lastChangeBroadcast > 900) {
                    lastChangeBroadcast = now;
                    Intent event = new Intent(IceFishingAutoDetectionPlugin.ACTION_SCREEN_CHANGE);
                    event.setPackage(getPackageName());
                    event.putExtra("timestamp", now);
                    event.putExtra("difference", diff);
                    sendBroadcast(event);
                }

                // One candidate result after motion settles. Pointer calibration still requires
                // validation against an actual settled game screenshot.
                if (roundMoving && !resultSent && stableFrames >= 10) {
                    ResultClassifier.Detection d = classifier.classify(current);
                    if (d != null && d.confidence >= 0.70f) {
                        Intent event = new Intent(IceFishingAutoDetectionPlugin.ACTION_DETECTION_RESULT);
                        event.setPackage(getPackageName());
                        event.putExtra("category", d.category);
                        event.putExtra("confidence", d.confidence);
                        event.putExtra("timestamp", now);
                        sendBroadcast(event);
                        resultSent = true;
                        roundMoving = false;
                        Log.i(TAG, "Candidate result: " + d.category);
                    }
                }
            }
            previous = current;
        } catch (Exception e) {
            Log.e(TAG, "Frame processing failed", e);
        } finally {
            if (image != null) image.close();
        }
    }

    private void stopCapture() {
        if (display != null) { display.release(); display = null; }
        if (reader != null) { reader.setOnImageAvailableListener(null, null); reader.close(); reader = null; }
        if (projection != null) {
            MediaProjection p = projection; projection = null;
            try { p.stop(); } catch (Exception ignored) {}
        }
    }

    @Override public void onDestroy() {
        stopCapture();
        stopForeground(true);
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }
}
