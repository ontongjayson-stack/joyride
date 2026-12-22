package za.ontong.openride;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.os.*;
import java.util.concurrent.*;

/** Starts only from a visible, user-initiated session. Never restarts on boot or process death. */
public final class WakeService extends Service {
  static final String CHANNEL = "milo_voice";
  private static final int NOTICE = 41;
  private static WakeService current;
  private final ExecutorService audio = Executors.newSingleThreadExecutor();
  private final Handler main = new Handler(Looper.getMainLooper());
  private volatile int epoch;
  private volatile boolean listening;
  private WakeWord model;
  private HandsFree handsFree;
  private Controls owner;

  static void pause() {
    if (current != null) {
      current.listening = false;
      current.epoch++;
    }
  }

  static void close() {
    if (current != null) {
      pause();
      current.stopSelf();
      current = null;
    }
  }

  static void resume(Controls c) {
    if (current != null && current.owner == c && c.readyToWake()) current.arm();
  }

  private Notification notification() {
    NotificationManager nm = getSystemService(NotificationManager.class);
    nm.createNotificationChannel(
        new NotificationChannel(CHANNEL, "Hey Milo", NotificationManager.IMPORTANCE_LOW));
    PendingIntent open =
        PendingIntent.getActivity(
            this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
    PendingIntent mute =
        PendingIntent.getService(
            this,
            1,
            new Intent(this, WakeService.class).setAction("mute"),
            PendingIntent.FLAG_IMMUTABLE);
    PendingIntent stop =
        PendingIntent.getService(
            this,
            2,
            new Intent(this, WakeService.class).setAction("stop"),
            PendingIntent.FLAG_IMMUTABLE);
    return new Notification.Builder(this, CHANNEL)
        .setSmallIcon(R.drawable.milo_status)
        .setContentTitle("Milo • " + (owner == null ? "Starting" : owner.voiceStatus))
        .setContentText("Local listening while idle • tap to manage")
        .setContentIntent(open)
        .setOngoing(true)
        .setCategory(Notification.CATEGORY_SERVICE)
        .addAction(new Notification.Action.Builder(null, "Mute", mute).build())
        .addAction(new Notification.Action.Builder(null, "Stop session", stop).build())
        .build();
  }

  @Override
  public int onStartCommand(Intent i, int flags, int startId) {
    Controls c = Controls.instance;
    if (i == null || c == null || !c.running()) {
      stopSelf();
      return START_NOT_STICKY;
    }
    if ("stop".equals(i.getAction())) {
      c.stop();
      stopSelf();
      return START_NOT_STICKY;
    }
    if ("mute".equals(i.getAction())) {
      c.mute();
      stopSelf();
      return START_NOT_STICKY;
    }
    if (!c.wakeEnabled) {
      stopSelf();
      return START_NOT_STICKY;
    }
    ResultReceiver ready = i.getParcelableExtra("ready", ResultReceiver.class);
    try {
      owner = c;
      startForeground(NOTICE, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
      if (!c.liveVoice) model = VoiceInput.load(this);
      current = this;
      resume(c);
      if (ready != null) ready.send(1, null);
    } catch (Exception ex) {
      c.mute();
      if (ready != null) ready.send(0, null);
      c.toast("Could not enable Hey Milo. Check microphone access and retrain.");
      stopSelf();
    }
    return START_NOT_STICKY;
  }

  private void state(int token, String value) {
    main.post(
        () -> {
          if (current != this || epoch != token || !owner.readyToWake()) return;
          owner.voiceState(value);
          getSystemService(NotificationManager.class).notify(NOTICE, notification());
          if (value.equals("Mic busy") || value.equals("No audio"))
            owner.toast(
                "No microphone input. Pause screen recording or other calls and try again.");
        });
  }

  private void arm() {
    if (listening) return;
    listening = true;
    int token = ++epoch;
    boolean continuous = owner.liveVoice;
    audio.execute(
        () -> {
          try {
            String command;
            if (continuous) {
              if (handsFree == null) handsFree = new HandsFree(this);
              command =
                  handsFree.listen(() -> listening && epoch == token, value -> state(token, value));
            } else {
              state(token, "Wake on");
              command =
                  VoiceInput.listen(() -> listening && epoch == token, 600, model) != null
                      ? "listen"
                      : null;
            }
            if (epoch != token || !listening) return;
            main.post(
                () -> {
                  if (current != this || epoch != token || !owner.readyToWake()) return;
                  pause();
                  if (command == null) {
                    resume(owner);
                    return;
                  }
                  owner.voiceState("Working");
                  owner.heard(command);
                });
          } catch (Exception | LinkageError | OutOfMemoryError ex) {
            main.post(
                () -> {
                  if (current != this || token != epoch) return;
                  owner.mute();
                  owner.toast(
                      continuous && handsFree == null
                          ? "Could not load offline speech. Check storage and memory."
                          : "Microphone or voice engine unavailable. Tap Milo to type.");
                });
          }
        });
  }

  @Override
  public void onDestroy() {
    if (current == this) {
      current = null;
      if (owner != null) owner.wakeEnabled = false;
    }
    listening = false;
    epoch++;
    audio.execute(
        () -> {
          if (handsFree != null) {
            handsFree.close();
            handsFree = null;
          }
        });
    audio.shutdown();
    main.removeCallbacksAndMessages(null);
    stopForeground(STOP_FOREGROUND_REMOVE);
    super.onDestroy();
  }

  @Override
  public IBinder onBind(Intent i) {
    return null;
  }
}
