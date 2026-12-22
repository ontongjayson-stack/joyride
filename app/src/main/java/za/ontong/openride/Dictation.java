package za.ontong.openride;

import static za.ontong.openride.Ui.*;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.speech.*;

public final class Dictation extends Activity implements RecognitionListener {
  SpeechRecognizer recognizer;
  int ticket;
  boolean done;
  static Dictation active;

  static void cancelActive() {
    if (active != null) {
      active.done = true;
      if (active.recognizer != null) active.recognizer.cancel();
      active.finish();
    }
  }

  @Override
  public void onCreate(Bundle state) {
    super.onCreate(state);
    ticket = getIntent().getIntExtra("ticket", -1);
    if (Controls.instance == null || !Controls.instance.current(ticket) || !Screen.unlocked(this)) {
      finish();
      return;
    }
    active = this;
    getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
    android.widget.LinearLayout l = box(this, PANEL, 22);
    text(l, "Listening on this phone…", 20, WHITE);
    button(l, "Cancel", false, () -> finish());
    setContentView(l);
    if (!SpeechRecognizer.isOnDeviceRecognitionAvailable(this)) {
      end(null);
      return;
    }
    if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
        != PackageManager.PERMISSION_GRANTED)
      requestPermissions(new String[] {android.Manifest.permission.RECORD_AUDIO}, 1);
    else listen();
  }

  @Override
  public void onRequestPermissionsResult(int code, String[] ps, int[] results) {
    super.onRequestPermissionsResult(code, ps, results);
    if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) listen();
    else end(null);
  }

  void listen() {
    try {
      recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(this);
      recognizer.setRecognitionListener(this);
      recognizer.startListening(
          new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
              .putExtra(
                  RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
              .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true));
    } catch (RuntimeException e) {
      end(null);
    }
  }

  void end(String value) {
    if (done) return;
    done = true;
    Controls c = Controls.instance;
    if (c != null) c.dictated(ticket, value, getIntent().getBooleanExtra("handsFree", false));
    finish();
  }

  @Override
  public void onStop() {
    super.onStop();
    if (!done) end(null);
  }

  @Override
  public void onDestroy() {
    if (active == this) active = null;
    if (recognizer != null) recognizer.destroy();
    super.onDestroy();
  }

  @Override
  public void onResults(Bundle b) {
    java.util.ArrayList<String> results =
        b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
    end(results == null || results.isEmpty() ? null : results.get(0));
  }

  public void onError(int code) {
    end(null);
  }

  public void onReadyForSpeech(Bundle b) {
    if (!done && getIntent().getBooleanExtra("handsFree", false)) {
      try {
        android.media.ToneGenerator tone =
            new android.media.ToneGenerator(android.media.AudioManager.STREAM_MUSIC, 50);
        tone.startTone(android.media.ToneGenerator.TONE_PROP_BEEP, 90);
        new android.os.Handler(getMainLooper()).postDelayed(tone::release, 200);
      } catch (RuntimeException ignored) {
      }
    }
  }

  public void onBeginningOfSpeech() {}

  public void onRmsChanged(float f) {}

  public void onBufferReceived(byte[] b) {}

  public void onEndOfSpeech() {}

  public void onPartialResults(Bundle b) {}

  public void onEvent(int i, Bundle b) {}
}
