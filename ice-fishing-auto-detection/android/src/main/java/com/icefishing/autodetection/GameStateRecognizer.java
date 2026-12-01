package com.icefishing.autodetection;

import android.graphics.Bitmap;
import com.google.android.gms.tasks.Task;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/** On-device recognition of the two round-state labels visible in the supplied game recording. */
public final class GameStateRecognizer implements AutoCloseable {
    public enum State { UNKNOWN, PLACE_YOUR_BETS, NEXT_GAME_SOON }
    public interface Callback { void onState(State state); }
    private final TextRecognizer recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
    private final AtomicBoolean busy = new AtomicBoolean(false);

    public void recognize(Bitmap bitmap, Callback callback) {
        if (bitmap == null || callback == null || !busy.compareAndSet(false, true)) {
            if (bitmap != null && !bitmap.isRecycled()) bitmap.recycle();
            return;
        }
        Task<Text> task = recognizer.process(InputImage.fromBitmap(bitmap, 0));
        task.addOnSuccessListener(result -> {
            String text = result.getText().toUpperCase(Locale.US).replaceAll("[^A-Z ]", " ").replaceAll("\\s+", " ").trim();
            State state = State.UNKNOWN;
            if (text.contains("PLACE YOUR BETS") || (text.contains("PLACE") && text.contains("BETS"))) state = State.PLACE_YOUR_BETS;
            else if (text.contains("NEXT GAME SOON") || (text.contains("NEXT GAME") && text.contains("SOON"))) state = State.NEXT_GAME_SOON;
            callback.onState(state);
        }).addOnFailureListener(error -> callback.onState(State.UNKNOWN))
          .addOnCompleteListener(done -> { if (!bitmap.isRecycled()) bitmap.recycle(); busy.set(false); });
    }
    @Override public void close() { recognizer.close(); }
}
