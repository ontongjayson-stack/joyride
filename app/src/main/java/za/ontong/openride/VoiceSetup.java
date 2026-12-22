package za.ontong.openride;

import static za.ontong.openride.Ui.*;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.speech.SpeechRecognizer;
import android.view.*;
import android.widget.*;
import java.util.concurrent.*;

final class VoiceSetup {
  private final MainActivity activity;
  private final Button train, forget;
  private final CheckBox enable;
  private final TextView detail;
  private final ExecutorService audio = Executors.newSingleThreadExecutor();
  private volatile int generation;
  private WakeWord profile;
  private AlertDialog dialog;
  private TextView prompt;
  private Button record;
  private boolean inSession;
  private static final int PERMISSIONS = 59;

  VoiceSetup(MainActivity a, LinearLayout parent) {
    activity = a;
    LinearLayout box = box(a, PANEL, 12);
    parent.addView(box);
    text(box, "Hey Milo", 19, MINT);
    detail = text(box, "", 14, WHITE);
    enable = new CheckBox(a);
    enable.setText("Listen during this session");
    enable.setTextColor(WHITE);
    enable.setChecked(false);
    enable.setSaveEnabled(false);
    box.addView(enable);
    train = button(box, "Teach my voice", false, this::train);
    forget =
        button(
            box,
            "Delete my voice profile",
            false,
            () -> {
              VoiceInput.file(a).delete();
              enable.setChecked(false);
              refresh();
            });
    refresh();
  }

  private boolean permissions() {
    return activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO)
            == PackageManager.PERMISSION_GRANTED
        && activity.getSystemService(NotificationManager.class).areNotificationsEnabled();
  }

  private boolean available() {
    if (!SpeechRecognizer.isOnDeviceRecognitionAvailable(activity)) {
      activity.toast("Android offline speech is unavailable. Use typed commands.");
      return false;
    }
    if (permissions()) return true;
    activity.requestPermissions(
        new String[] {Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS},
        PERMISSIONS);
    return false;
  }

  void granted(int request) {
    if (request != PERMISSIONS) return;
    if (!permissions()) {
      enable.setChecked(false);
      activity.toast("Hey Milo needs a microphone and visible notifications.");
      return;
    }
    if (!VoiceInput.file(activity).getBaseFile().isFile()) train();
    else activity.toast("Permissions ready. Tap again to continue.");
  }

  void refresh() {
    boolean saved = VoiceInput.file(activity).getBaseFile().isFile();
    Controls c = Controls.instance;
    boolean running = c != null && c.running();
    if (inSession && !running) enable.setChecked(false);
    inSession = running;
    detail.setText(
        running
            ? (c.wakeEnabled
                ? "Listening while the Milo bubble is idle. Say Hey Milo, wait for the beep, then"
                    + " speak."
                : "Wake word off for this session.")
            : saved
                ? "Profile ready. Say Hey Milo, pause for the beep, then speak. Listening stops on"
                    + " screen off or after 10 minutes."
                : "Optional • Record three examples in a quiet room. Only the sound patterns stay"
                    + " on this phone. A match opens the microphone for one command.");
    enable.setVisibility(saved && !running ? View.VISIBLE : View.GONE);
    train.setVisibility(running && !c.wakeEnabled ? View.GONE : View.VISIBLE);
    train.setText(running ? "Mute Hey Milo" : saved ? "Retrain Hey Milo" : "Teach my voice");
    forget.setVisibility(saved && !running ? View.VISIBLE : View.GONE);
  }

  boolean canStart() {
    return !enable.isChecked() || available();
  }

  boolean start(Controls c) {
    if (!enable.isChecked() || !c.running()) return false;
    enable.setChecked(false);
    c.wakeEnabled = true;
    try {
      android.os.ResultReceiver ready =
          new android.os.ResultReceiver(new android.os.Handler(activity.getMainLooper())) {
            @Override
            protected void onReceiveResult(int result, android.os.Bundle data) {
              if (activity.isFinishing() || activity.isDestroyed()) return;
              activity.refresh();
              if (result == 1 && c.running() && c.wakeEnabled && activity.hasWindowFocus())
                activity.moveTaskToBack(true);
            }
          };
      activity.startForegroundService(
          new Intent(activity, WakeService.class).putExtra("ready", ready));
      c.bubble();
      return true;
    } catch (RuntimeException ex) {
      c.mute();
      activity.toast("Wake word unavailable. Tap Milo instead.");
      return false;
    }
  }

  private void train() {
    Controls c = Controls.instance;
    if (c != null && c.running()) {
      c.mute();
      refresh();
      return;
    }
    if (!available()) return;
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
                      enable.setChecked(true);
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
