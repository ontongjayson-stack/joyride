package za.ontong.openride;

import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.service.quicksettings.*;
import android.widget.*;

/** Both shortcuts use the voice option chosen by the user. */
public final class Shortcuts extends AppWidgetProvider {
  static boolean running() {
    return Controls.instance != null && Controls.instance.running();
  }

  static PendingIntent toggle(Context c) {
    return PendingIntent.getActivity(
        c,
        47,
        new Intent(c, Toggle.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS),
        PendingIntent.FLAG_IMMUTABLE);
  }

  static void update(Context c) {
    try {
      AppWidgetManager m = AppWidgetManager.getInstance(c);
      if (m != null)
        new Shortcuts().onUpdate(c, m, m.getAppWidgetIds(new ComponentName(c, Shortcuts.class)));
      TileService.requestListeningState(c, new ComponentName(c, QuickTile.class));
    } catch (RuntimeException ignored) {
    }
  }

  @Override
  public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
    if (ids == null || ids.length == 0) return;
    RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.milo_widget);
    Controls service = Controls.instance;
    String label =
        running()
            ? ("Stop Milo · " + (service.wakeEnabled ? service.voiceStatus : "Mic off"))
            : "Start Milo";
    v.setTextViewText(R.id.milo_toggle, label);
    v.setOnClickPendingIntent(R.id.milo_toggle, toggle(c));
    m.updateAppWidget(ids, v);
  }

  public static final class Toggle extends Activity {
    private boolean begun;
    private String requested;

    @Override
    protected void onCreate(android.os.Bundle state) {
      super.onCreate(state);
      android.widget.TextView label = new android.widget.TextView(this);
      label.setPadding(36, 36, 36, 36);
      label.setText("Milo • Starting…");
      setContentView(label);
      if (state != null) finish();
    }

    @Override
    protected void onResume() {
      super.onResume();
      if (begun || isFinishing()) return;
      begun = true;
      if (!Screen.unlocked(this)) {
        finish();
        return;
      }
      Controls c = Controls.instance;
      if (c == null) {
        startActivity(new Intent(this, MainActivity.class));
        finish();
        return;
      }
      if (c.running()) {
        c.stop();
        finish();
        return;
      }
      String choice = SessionVoice.saved(this);
      if (choice.isEmpty()) {
        new AlertDialog.Builder(this)
            .setTitle("How should Milo start?")
            .setMessage(
                "Hands-free listens on this phone for short commands like “Open YouTube” while"
                    + " idle. Nearby voices can trigger it. Stops on screen off or after 10"
                    + " minutes. Your choice applies to the widget and tile.")
            .setPositiveButton("Hands-free", (d, w) -> begin(SessionVoice.LIVE))
            .setNegativeButton("Tap only", (d, w) -> begin(SessionVoice.TAP))
            .setOnCancelListener(d -> finish())
            .show();
      } else begin(choice);
    }

    private void begin(String mode) {
      if (!SessionVoice.TAP.equals(mode) && !SessionVoice.allowed(this)) {
        requested = mode;
        requestPermissions(SessionVoice.PERMISSIONS, 86);
        return;
      }
      Controls c = Controls.instance;
      if (c == null || c.running() || !Screen.unlocked(this)) {
        finish();
        return;
      }
      c.start(0, "");
      SessionVoice.start(this, c, mode, this::finish);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] p, int[] r) {
      super.onRequestPermissionsResult(code, p, r);
      if (code == 86 && requested != null && SessionVoice.allowed(this)) {
        getWindow()
            .getDecorView()
            .post(
                () -> {
                  if (!isFinishing() && !isDestroyed()) begin(requested);
                });
      } else {
        Toast.makeText(
                this,
                "Enable microphone and notifications in Milo or choose tap only.",
                Toast.LENGTH_LONG)
            .show();
        finish();
      }
    }
  }

  public static final class QuickTile extends TileService {
    @Override
    public void onStartListening() {
      Tile t = getQsTile();
      if (t == null) return;
      t.setLabel("Milo");
      t.setSubtitle(running() ? "Stop session" : "Quick commands");
      t.setState(running() ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
      t.updateTile();
    }

    @Override
    public void onClick() {
      if (isLocked()) {
        unlockAndRun(this::open);
        return;
      }
      open();
    }

    private void open() {
      if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(toggle(this));
      else
        startActivityAndCollapse(
            new Intent(this, Toggle.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }
  }

  static void tile(Activity a) {
    try {
      a.getSystemService(StatusBarManager.class)
          .requestAddTileService(
              new ComponentName(a, QuickTile.class),
              "Milo",
              Icon.createWithResource(a, R.drawable.milo_status),
              a.getMainExecutor(),
              ignored -> {});
    } catch (RuntimeException e) {
      Toast.makeText(a, "Edit Quick Settings to add Milo.", Toast.LENGTH_SHORT).show();
    }
  }

  static void widget(Activity a) {
    AppWidgetManager m = AppWidgetManager.getInstance(a);
    if (m == null
        || !m.isRequestPinAppWidgetSupported()
        || !m.requestPinAppWidget(new ComponentName(a, Shortcuts.class), null, null))
      Toast.makeText(a, "Use the launcher widget menu to add Milo.", Toast.LENGTH_SHORT).show();
  }
}
