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
        .setContentTitle("Hey Milo is on")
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
      startForeground(NOTICE, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
      model = VoiceInput.load(this);
      owner = c;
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

  private void arm() {
    if (listening) return;
    listening = true;
    int token = ++epoch;
    audio.execute(
        () -> {
          try {
            while (listening && epoch == token) {
              float[][] part = VoiceInput.listen(() -> listening && epoch == token, 600, model);
              if (epoch != token || !listening) return;
              if (part != null) {
                main.post(
                    () -> {
                      if (current != this || epoch != token || !owner.readyToWake()) return;
                      pause();
                      owner.speak(true);
                    });
                return;
              }
            }
          } catch (RuntimeException ex) {
            main.post(
                () -> {
                  if (current != this || token != epoch) return;
                  owner.mute();
                  owner.toast("Microphone unavailable. Tap Milo to type.");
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
    audio.shutdownNow();
    main.removeCallbacksAndMessages(null);
    stopForeground(STOP_FOREGROUND_REMOVE);
    super.onDestroy();
  }

  @Override
  public IBinder onBind(Intent i) {
    return null;
  }
}
