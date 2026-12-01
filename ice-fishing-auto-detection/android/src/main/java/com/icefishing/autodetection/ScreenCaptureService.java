package com.icefishing.autodetection;

import android.app.Notification;
import android.graphics.Bitmap;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;

public class ScreenCaptureService extends Service {
    private static final String TAG = "IceFishingCapture";
    private static final String CHANNEL = "ice_fishing_capture";
    private static final int NOTIFICATION_ID = 1001;
    private static final int MOVING_FRAMES_TO_START = 3;
    private static final int STABLE_FRAMES_TO_CLASSIFY = 18;
    private static final int SAME_RESULT_FRAMES = 4;
    private static final long NEW_ROUND_COOLDOWN_MS = 2500L;

    private MediaProjection projection;
    private VirtualDisplay display;
    private ImageReader reader;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final FrameProcessor processor = new FrameProcessor();
    private final ResultClassifier classifier = new ResultClassifier();
    private final GameStateRecognizer stateRecognizer = new GameStateRecognizer();
    private GameStateRecognizer.State gameState = GameStateRecognizer.State.UNKNOWN;
    private boolean roundArmed;
    private long lastOcrAt;
    private byte[] previous;
    private int stableFrames, movingFrames, sameCandidateFrames;
    private boolean roundMoving, resultSent;
    private String candidate;
    private long lastChangeBroadcast, roundStartedAt, lastResultAt;

    @Override public void onCreate() {
        super.onCreate();
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(CHANNEL, "Ice Fishing screen detection", NotificationManager.IMPORTANCE_LOW);
            getSystemService(NotificationManager.class).createNotificationChannel(channel);
        }
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) { stopSelf(); return START_NOT_STICKY; }
        try {
            Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
            Notification notification = builder.setContentTitle("Ice Fishing Predictor")
                    .setContentText("Screen monitoring active; waiting for wheel movement")
                    .setSmallIcon(android.R.drawable.ic_menu_view).setOngoing(true).build();
            if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            else startForeground(NOTIFICATION_ID, notification);

            int code = intent.getIntExtra("resultCode", 0);
            Intent data = Build.VERSION.SDK_INT >= 33
                    ? intent.getParcelableExtra("resultData", Intent.class)
                    : intent.getParcelableExtra("resultData");
            int width = intent.getIntExtra("width", 0);
            int height = intent.getIntExtra("height", 0);
            int density = intent.getIntExtra("density", 0);
            if (data == null || width <= 0 || height <= 0 || density <= 0) throw new IllegalArgumentException("Missing screen capture permission or dimensions");

            projection = ((MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE)).getMediaProjection(code, data);
            if (projection == null) throw new IllegalStateException("MediaProjection unavailable");
            projection.registerCallback(new MediaProjection.Callback() {
                @Override public void onStop() { stopCapture(); stopSelf(); }
            }, handler);

            resetRoundState();
            reader = ImageReader.newInstance(width, height, android.graphics.PixelFormat.RGBA_8888, 3);
            reader.setOnImageAvailableListener(this::processLatestFrame, handler);
            display = projection.createVirtualDisplay("IceFishingScreen", width, height, density,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.getSurface(), null, handler);
            if (display == null) throw new IllegalStateException("Virtual display creation failed");
        } catch (Exception e) {
            Log.e(TAG, "Capture startup failed", e);
            stopCapture();
            stopForeground(true);
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    private void resetRoundState() {
        previous = null;
        stableFrames = 0;
        movingFrames = 0;
        sameCandidateFrames = 0;
        roundMoving = false;
        resultSent = false;
        candidate = null;
        roundStartedAt = 0L;
        gameState = GameStateRecognizer.State.UNKNOWN;
        roundArmed = false;
        lastOcrAt = 0L;
    }

    private void processLatestFrame(ImageReader source) {
        Image image = null;
        try {
            image = source.acquireLatestImage();
            if (image == null) return;
            byte[] current = processor.extractRgbGrid(image);
            if (current == null) return;
            long now = System.currentTimeMillis();
            // OCR is throttled and performed on an independent full-resolution bitmap.
            if (now - lastOcrAt >= 900L) {
                lastOcrAt = now;
                Bitmap ocrBitmap = processor.extractBitmap(image);
                stateRecognizer.recognize(ocrBitmap, state -> {
                    if (state != GameStateRecognizer.State.UNKNOWN) {
                        gameState = state;
                        if (state == GameStateRecognizer.State.PLACE_YOUR_BETS && resultSent) {
                            roundArmed = true;
                            resultSent = false;
                            roundMoving = false;
                            stableFrames = movingFrames = sameCandidateFrames = 0;
                            candidate = null;
                            Log.i(TAG, "New betting phase recognized; next result armed");
                        } else if (state == GameStateRecognizer.State.PLACE_YOUR_BETS && !resultSent) {
                            roundArmed = true;
                        }
                    }
                });
            }

            if (previous != null) {
                float difference = processor.calculateFrameDifference(previous, current);
                boolean changed = processor.hasSignificantChange(previous, current);
                boolean stable = processor.isFrameStable(previous, current);

                if (changed) {
                    movingFrames++;
                    stableFrames = 0;
                    sameCandidateFrames = 0;
                    candidate = null;
                    if (now - lastChangeBroadcast > 1000L) {
                        lastChangeBroadcast = now;
                        Intent event = new Intent(IceFishingAutoDetectionPlugin.ACTION_SCREEN_CHANGE);
                        event.setPackage(getPackageName());
                        event.putExtra("timestamp", now);
                        event.putExtra("difference", difference);
                        sendBroadcast(event);
                    }
                    if (movingFrames >= MOVING_FRAMES_TO_START) {
                        if (roundArmed && !resultSent && !roundMoving) {
                            roundMoving = true;
                            roundStartedAt = now;
                            Log.i(TAG, "New wheel movement sequence detected");
                        }
                    }
                } else {
                    movingFrames = 0;
                    if (stable) stableFrames++;
                    else {
                        stableFrames = 0;
                        sameCandidateFrames = 0;
                        candidate = null;
                    }
                }

                if (roundMoving && roundArmed && !resultSent && gameState == GameStateRecognizer.State.NEXT_GAME_SOON
                        && stableFrames >= STABLE_FRAMES_TO_CLASSIFY && now - roundStartedAt >= 1200L
                        && now - lastResultAt >= NEW_ROUND_COOLDOWN_MS) {
                    ResultClassifier.Detection detection = classifier.classify(current);
                    if (detection != null && detection.confidence >= 0.58f) {
                        if (detection.category.equals(candidate)) sameCandidateFrames++;
                        else { candidate = detection.category; sameCandidateFrames = 1; }
                        if (sameCandidateFrames >= SAME_RESULT_FRAMES) {
                            Intent event = new Intent(IceFishingAutoDetectionPlugin.ACTION_DETECTION_RESULT);
                            event.setPackage(getPackageName());
                            event.putExtra("category", detection.category);
                            event.putExtra("confidence", detection.confidence);
                            event.putExtra("timestamp", now);
                            event.putExtra("centerX", detection.centerX);
                            event.putExtra("centerY", detection.centerY);
                            event.putExtra("radius", detection.radius);
                            sendBroadcast(event);
                            resultSent = true;
                            roundArmed = false;
                            roundMoving = false;
                            lastResultAt = now;
                            Log.i(TAG, "Settled result: " + detection.category + " confidence=" + detection.confidence
                                    + " wheel=" + detection.centerX + "," + detection.centerY + " r=" + detection.radius);
                        }
                    } else {
                        candidate = null;
                        sameCandidateFrames = 0;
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
            MediaProjection old = projection;
            projection = null;
            try { old.stop(); } catch (Exception ignored) { }
        }
    }

    @Override public void onDestroy() {
        stopCapture();
        stateRecognizer.close();
        stopForeground(true);
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
