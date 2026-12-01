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
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Locale;

/** Movable overlay with separate completed result, next-round signal, and measured prediction record. */
public class FloatingOverlayService extends Service {
    private static final String PREFS = "ice_predictor_overlay_v2";
    private static final String[] CATEGORIES = {"WHITE_LEAF", "GRAY_LEAF", "LIL_BLUES", "BIG_ORANGES", "HUGE_REDS"};

    private WindowManager windowManager;
    private LinearLayout panel;
    private WindowManager.LayoutParams layoutParams;
    private BroadcastReceiver receiver;
    private TextView lastResultView, signalView, accuracyView, statusView;
    private float downX, downY;
    private int startX, startY;
    private final ArrayList<String> history = new ArrayList<>();
    private String pendingPrediction;
    private int checkedPredictions, correctPredictions;

    private String label(String category) {
        if (category == null) return "—";
        switch (category) {
            case "WHITE_LEAF": return "WHITE LEAF";
            case "GRAY_LEAF": return "GRAY LEAF";
            case "LIL_BLUES": return "LIL' BLUES";
            case "BIG_ORANGES": return "BIG ORANGES";
            case "HUGE_REDS": return "HUGE REDS";
            default: return category;
        }
    }

    @Override public void onCreate() {
        super.onCreate();
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) { stopSelf(); return; }
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        loadState();

        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(18, 14, 18, 14);
        GradientDrawable background = new GradientDrawable();
        background.setColor(0xf018293b);
        background.setCornerRadius(18);
        background.setStroke(2, 0xff35c8ff);
        panel.setBackground(background);

        TextView title = make("ICE FISHING PREDICTOR", 16, 0xff35c8ff);
        lastResultView = make("LAST RESULT: WAITING", 14, 0xffffffff);
        signalView = make("NEXT ROUND SIGNAL: COLLECTING DATA", 14, 0xff42e6ad);
        statusView = make("STATUS: WAITING FOR WHEEL", 11, 0xffc0d4e6);
        accuracyView = make("PREDICTION ACCURACY: NOT YET AVAILABLE", 12, 0xffffd166);
        panel.addView(title);
        panel.addView(lastResultView);
        panel.addView(signalView);
        panel.addView(statusView);
        panel.addView(accuracyView);

        int type = Build.VERSION.SDK_INT >= 26
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY : WindowManager.LayoutParams.TYPE_PHONE;
        layoutParams = new WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT, type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT);
        layoutParams.gravity = Gravity.TOP | Gravity.START;
        layoutParams.x = 18;
        layoutParams.y = 150;

        panel.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View view, MotionEvent event) {
                if (event.getAction() == MotionEvent.ACTION_DOWN) {
                    downX = event.getRawX(); downY = event.getRawY();
                    startX = layoutParams.x; startY = layoutParams.y;
                    return true;
                }
                if (event.getAction() == MotionEvent.ACTION_MOVE) {
                    layoutParams.x = startX + (int) (event.getRawX() - downX);
                    layoutParams.y = startY + (int) (event.getRawY() - downY);
                    try { windowManager.updateViewLayout(panel, layoutParams); } catch (Exception ignored) { }
                    return true;
                }
                return event.getAction() == MotionEvent.ACTION_UP;
            }
        });

        try { windowManager.addView(panel, layoutParams); }
        catch (Exception e) { android.util.Log.e("IceFishingOverlay", "Unable to add overlay", e); stopSelf(); return; }

        receiver = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                if (intent == null) return;
                if (IceFishingAutoDetectionPlugin.ACTION_SCREEN_CHANGE.equals(intent.getAction())) {
                    statusView.setText("STATUS: WHEEL MOVING / WAITING TO SETTLE");
                    return;
                }
                if (IceFishingAutoDetectionPlugin.ACTION_DETECTION_RESULT.equals(intent.getAction())) {
                    String actual = intent.getStringExtra("category");
                    if (actual == null || !isKnownCategory(actual)) return;
                    float confidence = intent.getFloatExtra("confidence", 0f);
                    recordActual(actual);
                    lastResultView.setText("LAST RESULT: " + label(actual));
                    statusView.setText("STATUS: SETTLED RESULT · IMAGE SCORE " + Math.round(confidence * 100) + "%");
                    refreshAccuracy();
                }
            }
        };
        IntentFilter filter = new IntentFilter();
        filter.addAction(IceFishingAutoDetectionPlugin.ACTION_SCREEN_CHANGE);
        filter.addAction(IceFishingAutoDetectionPlugin.ACTION_DETECTION_RESULT);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(receiver, filter);
        refreshSignal();
        refreshAccuracy();
    }

    private boolean isKnownCategory(String category) {
        for (String value : CATEGORIES) if (value.equals(category)) return true;
        return false;
    }

    private TextView make(String text, int size, int color) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextColor(color);
        view.setTextSize(size);
        view.setPadding(2, 5, 2, 5);
        return view;
    }

    private void recordActual(String actual) {
        // Compare the previous round's signal with this newly completed outcome.
        if (pendingPrediction != null) {
            checkedPredictions++;
            if (pendingPrediction.equals(actual)) correctPredictions++;
            pendingPrediction = null;
        }
        history.add(0, actual);
        while (history.size() > 500) history.remove(history.size() - 1);
        refreshSignal();
        saveState();
    }

    private void refreshSignal() {
        if (history.size() < 12) {
            pendingPrediction = null;
            signalView.setText("NEXT ROUND SIGNAL: NEED " + (12 - history.size()) + " MORE RESULTS");
            saveState();
            return;
        }

        double[] scores = new double[CATEGORIES.length];
        int total = history.size();
        for (int i = 0; i < CATEGORIES.length; i++) {
            int count = countCategory(CATEGORIES[i], total);
            scores[i] += 0.45 * (count + 1.0) / (total + CATEGORIES.length);
        }

        int recentWindow = Math.min(20, history.size());
        for (int i = 0; i < CATEGORIES.length; i++) {
            int count = countCategory(CATEGORIES[i], recentWindow);
            scores[i] += 0.35 * (count + 1.0) / (recentWindow + CATEGORIES.length);
        }

        // Estimate which category has historically preceded the latest observed category.
        int transitions = 0;
        int[] transitionCounts = new int[CATEGORIES.length];
        String latest = history.get(0);
        for (int j = 1; j < history.size(); j++) {
            if (latest.equals(history.get(j))) {
                String preceding = history.get(j - 1);
                for (int k = 0; k < CATEGORIES.length; k++) {
                    if (CATEGORIES[k].equals(preceding)) { transitionCounts[k]++; transitions++; break; }
                }
            }
        }
        if (transitions >= 4) {
            for (int i = 0; i < CATEGORIES.length; i++)
                scores[i] += 0.20 * (transitionCounts[i] + 1.0) / (transitions + CATEGORIES.length);
        }

        double sum = 0;
        for (double score : scores) sum += score;
        int best = 0;
        for (int i = 0; i < scores.length; i++) {
            scores[i] = scores[i] / sum * 100.0;
            if (scores[i] > scores[best]) best = i;
        }
        pendingPrediction = CATEGORIES[best];
        String dataDepth = history.size() < 30 ? "LOW DATA" : history.size() < 60 ? "LIMITED DATA" : "MORE DATA";
        signalView.setText("NEXT ROUND SIGNAL: " + label(pendingPrediction) + " (MODEL SHARE "
                + String.format(Locale.US, "%.1f", scores[best]) + "%) · " + dataDepth);
        saveState();
    }

    private int countCategory(String category, int limit) {
        int count = 0;
        for (int i = 0; i < limit; i++) if (category.equals(history.get(i))) count++;
        return count;
    }

    private void refreshAccuracy() {
        if (checkedPredictions == 0) {
            accuracyView.setText("PREDICTION ACCURACY: NOT YET AVAILABLE (0 CHECKED)");
        } else {
            accuracyView.setText("PREDICTION ACCURACY: "
                    + String.format(Locale.US, "%.1f", 100.0 * correctPredictions / checkedPredictions)
                    + "% · " + correctPredictions + " / " + checkedPredictions + " CORRECT");
        }
    }

    private void loadState() {
        android.content.SharedPreferences prefs = getSharedPreferences(PREFS, 0);
        try {
            org.json.JSONArray array = new org.json.JSONArray(prefs.getString("history", "[]"));
            for (int i = 0; i < array.length(); i++) {
                String item = array.getString(i);
                if (isKnownCategory(item)) history.add(item);
            }
        } catch (Exception ignored) { }
        checkedPredictions = prefs.getInt("checked", 0);
        correctPredictions = prefs.getInt("correct", 0);
        pendingPrediction = prefs.getString("pending", null);
        if (checkedPredictions < 0 || correctPredictions < 0 || correctPredictions > checkedPredictions) {
            checkedPredictions = 0; correctPredictions = 0;
        }
    }

    private void saveState() {
        org.json.JSONArray array = new org.json.JSONArray();
        for (String item : history) array.put(item);
        getSharedPreferences(PREFS, 0).edit()
                .putString("history", array.toString())
                .putInt("checked", checkedPredictions)
                .putInt("correct", correctPredictions)
                .putString("pending", pendingPrediction)
                .apply();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) { return START_NOT_STICKY; }

    @Override public void onDestroy() {
        if (receiver != null) try { unregisterReceiver(receiver); } catch (Exception ignored) { }
        if (panel != null && windowManager != null) try { windowManager.removeView(panel); } catch (Exception ignored) { }
        panel = null;
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
