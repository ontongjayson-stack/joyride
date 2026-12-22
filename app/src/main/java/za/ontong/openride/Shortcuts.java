package za.ontong.openride;

import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.service.quicksettings.*;
import android.widget.*;

/** Widget and system tile toggle a quick session. Microphone listening always requires the app. */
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
    v.setTextViewText(R.id.milo_toggle, running() ? "Stop Milo" : "Start Milo");
    v.setOnClickPendingIntent(R.id.milo_toggle, toggle(c));
    m.updateAppWidget(ids, v);
  }

  public static final class Toggle extends Activity {
    @Override
    public void onCreate(android.os.Bundle b) {
      super.onCreate(b);
      if (b == null && Screen.unlocked(this)) {
        Controls c = Controls.instance;
        if (c == null) startActivity(new Intent(this, MainActivity.class));
        else if (c.running()) c.stop();
        else c.start(0, "");
      }
      finish();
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
