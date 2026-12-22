package za.ontong.openride;

import static za.ontong.openride.Ui.*;

import android.app.*;
import android.content.*;
import android.speech.SpeechRecognizer;
import android.view.*;
import android.widget.*;
import java.util.concurrent.*;

final class VoiceSetup {
  private final MainActivity activity;
  private final Button train, forget;
  private final RadioGroup choices;
  private final RadioButton live, trained, tap;
  private final TextView detail;
  private final ExecutorService audio = Executors.newSingleThreadExecutor();
  private volatile int generation;
  private WakeWord profile;
  private AlertDialog dialog;
  private TextView prompt;
  private Button record;
  private boolean starting, training;
  private static final int PERMISSIONS = 59;

  VoiceSetup(MainActivity a, LinearLayout parent) {
    activity = a;
    LinearLayout box = box(a, PANEL, 12);
    parent.addView(box);
    text(box, "Voice control", 19, MINT);
    detail = text(box, "", 14, WHITE);
    choices = new RadioGroup(a);
    box.addView(choices);
    live = option("Hands-free • say Open YouTube");
    trained = option("Trained Hey Milo • wait for the beep");
    tap = option("Tap only • microphone off");
    String mode = SessionVoice.saved(a);
    if (SessionVoice.TRAINED.equals(mode) && VoiceInput.file(a).getBaseFile().isFile())
      trained.setChecked(true);
    else if (mode.isEmpty() || SessionVoice.LIVE.equals(mode)) live.setChecked(true);
    else tap.setChecked(true);
    choices.setOnCheckedChangeListener(
        (group, id) -> {
          SessionVoice.remember(a, selection());
          activity.refresh();
        });
    train = button(box, "Teach my voice", false, this::train);
    forget =
        button(
            box,
            "Delete my voice profile",
            false,
            () -> {
              VoiceInput.file(a).delete();
              if (trained.isChecked()) tap.setChecked(true);
              refresh();
            });
    refresh();
  }

  private RadioButton option(String label) {
    RadioButton r = new RadioButton(activity);
    r.setId(View.generateViewId());
    r.setTextColor(WHITE);
    r.setText(label);
    r.setSaveEnabled(false);
    r.setMinHeight(dp(activity, 46));
    choices.addView(r);
    return r;
  }

  String startLabel() {
    return live.isChecked()
        ? "Start hands-free"
        : trained.isChecked() ? "Start with wake word" : "Start Milo • tap only";
  }

  void sync() {
    String mode = SessionVoice.saved(activity);
    if (mode.equals(SessionVoice.TAP)) tap.setChecked(true);
    if (mode.equals(SessionVoice.LIVE)) live.setChecked(true);
    if (mode.equals(SessionVoice.TRAINED) && VoiceInput.file(activity).getBaseFile().isFile())
      trained.setChecked(true);
  }

  private String selection() {
    return live.isChecked()
        ? SessionVoice.LIVE
        : trained.isChecked() ? SessionVoice.TRAINED : SessionVoice.TAP;
  }

  private boolean available() {
    if (SessionVoice.allowed(activity)) return true;
    activity.requestPermissions(SessionVoice.PERMISSIONS, PERMISSIONS);
    return false;
  }

  void granted(int request) {
    if (request != PERMISSIONS) return;
    boolean resume = starting, teach = training;
    starting = false;
    training = false;
    if (!SessionVoice.allowed(activity)) {
      activity.toast("Voice needs microphone access and visible notifications.");
      return;
    }
    if (teach) train();
    else if (resume) activity.resumeVoiceStart();
  }

  void refresh() {
    boolean saved = VoiceInput.file(activity).getBaseFile().isFile();
    Controls c = Controls.instance;
    boolean running = c != null && c.running();
    detail.setText(
        running
            ? (c.wakeEnabled
                ? c.voiceStatus + " • " + (c.liveVoice ? "Hands-free" : "Trained wake word")
                : "Microphone off")
            : live.isChecked()
                ? "Say “Milo, open WhatsApp”, “Hey Milo, open YouTube” or just “Open YouTube”."
                    + " Nearby voices can trigger launches. For longer requests say Hey Milo,"
                    + " pause, then dictate. Listening stops after 10 minutes or screen off."
                : trained.isChecked()
                    ? "Say Hey Milo, wait for the beep, then speak. Your voice patterns stay on"
                        + " this phone."
                    : "Choose Hands-free for local listening with no training, or train your own"
                        + " wake sound. The choice also applies to the widget and Quick"
                        + " Settings.");
    choices.setVisibility(running ? View.GONE : View.VISIBLE);
    trained.setVisibility(saved ? View.VISIBLE : View.GONE);
    train.setVisibility(running && !c.wakeEnabled ? View.GONE : View.VISIBLE);
    train.setText(
        running ? "Mute microphone" : saved ? "Retrain Hey Milo" : "Teach my voice (optional)");
    forget.setVisibility(saved && !running ? View.VISIBLE : View.GONE);
  }

  boolean canStart() {
    if (tap.isChecked()) return true;
    if (available()) return true;
    starting = true;
    return false;
  }

  void start(Controls c) {
    SessionVoice.start(
        activity,
        c,
        selection(),
        () -> {
          activity.refresh();
          if (c.running()) activity.moveTaskToBack(true);
        });
  }

  private void train() {
    Controls c = Controls.instance;
    if (c != null && c.running()) {
      c.mute();
      refresh();
      return;
    }
    if (!SpeechRecognizer.isOnDeviceRecognitionAvailable(activity)) {
      activity.toast("Use Hands-free instead. Offline dictation is unavailable.");
      return;
    }
    if (!available()) {
      training = true;
      return;
    }
    profile = new WakeWord();
    LinearLayout box = box(activity, PANEL, 18);
    text(box, "Teach Milo your voice", 20, MINT);
    prompt = text(box, "Tap Record and say “Hey Milo” once, then pause.", 16, WHITE);
    record = button(box, "Record 1 of 3", true, this::capture);
    dialog =
        new AlertDialog.Builder(activity).setView(box).setNegativeButton("Cancel", null).create();
    dialog.setOnDismissListener(
        d -> {
          generation++;
          profile = null;
        });
    dialog.show();
  }

  private void capture() {
    int id = ++generation;
    record.setEnabled(false);
    prompt.setText("Listening… Say “Hey Milo” once.");
    audio.execute(
        () -> {
          try {
            float[][] sample = VoiceInput.listen(() -> generation == id, 6, null);
            activity.runOnUiThread(
                () -> {
                  if (id != generation) return;
                  boolean accepted = profile.add(sample);
                  if (profile.size() == 3) {
                    try {
                      VoiceInput.save(activity, profile);
                      trained.setChecked(true);
                      refresh();
                      activity.toast("Ready. Start Milo, say Hey Milo and wait for the beep.");
                    } catch (java.io.IOException ex) {
                      activity.toast("Could not save voice patterns.");
                    }
                    dialog.dismiss();
                    return;
                  }
                  prompt.setText(
                      accepted
                          ? "Got it. Repeat at your usual speed."
                          : "Too noisy, short or different. Try again.");
                  record.setText("Record " + (profile.size() + 1) + " of 3");
                  record.setEnabled(true);
                });
          } catch (RuntimeException ex) {
            activity.runOnUiThread(
                () -> {
                  if (id == generation) {
                    dialog.dismiss();
                    activity.toast("Microphone busy or unavailable.");
                  }
                });
          }
        });
  }

  void pause() {
    if (dialog != null && dialog.isShowing()) dialog.dismiss();
  }

  void destroy() {
    pause();
    audio.shutdownNow();
  }
}
