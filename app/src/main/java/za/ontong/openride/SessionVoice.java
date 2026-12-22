package za.ontong.openride;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;

/** One explicit choice shared by the app, home widget and tile. */
final class SessionVoice {
  static final String LIVE = "live", TRAINED = "trained", TAP = "tap";
  static final String[] PERMISSIONS = {
    Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS
  };

  static String saved(Context c) {
    return c.getSharedPreferences("voice", Context.MODE_PRIVATE).getString("mode", "");
  }

  static void remember(Context c, String mode) {
    c.getSharedPreferences("voice", Context.MODE_PRIVATE).edit().putString("mode", mode).apply();
  }

  static boolean allowed(Context c) {
    return c.checkSelfPermission(Manifest.permission.RECORD_AUDIO)
            == PackageManager.PERMISSION_GRANTED
        && c.getSystemService(NotificationManager.class).areNotificationsEnabled();
  }

  static void start(Activity a, Controls c, String selection, Runnable done) {
    remember(a, selection);
    if (!c.running() || TAP.equals(selection)) {
      done.run();
      return;
    }
    c.wakeEnabled = true;
    c.liveVoice = LIVE.equals(selection);
    c.voiceStatus = "Starting";
    c.bubble();
    ResultReceiver callback =
        new ResultReceiver(new Handler(a.getMainLooper())) {
          @Override
          protected void onReceiveResult(int result, Bundle data) {
            if (!a.isFinishing() && !a.isDestroyed()) done.run();
          }
        };
    try {
      a.startForegroundService(new Intent(a, WakeService.class).putExtra("ready", callback));
    } catch (RuntimeException e) {
      c.mute();
      c.toast("Android could not start the microphone. Check Milo permissions.");
      done.run();
    }
  }
}
