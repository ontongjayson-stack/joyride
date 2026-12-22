package za.ontong.openride;

import static za.ontong.openride.Ui.*;

import android.accessibilityservice.AccessibilityService;
import android.content.*;
import android.content.pm.*;
import android.os.*;
import android.widget.*;
import java.util.*;

/** Session-bound driver. The model never sees the app list, chat text, recipient or message. */
final class Journey {
  final Controls c;
  final Goal goal;
  final int ticket;
  final Handler main = new Handler(Looper.getMainLooper());
  private String pkg = "";
  private Navigator nav;
  private long deadline;
  private int launchWait, lastWindow = -1;
  private boolean seen, retried;
  private Apps.App launching;
  private TextView status;

  Journey(Controls service, Goal task, int ticket) {
    c = service;
    goal = task;
    this.ticket = ticket;
  }

  boolean live() {
    return c.current(ticket) && c.journey == this;
  }

  void cancel() {
    main.removeCallbacksAndMessages(null);
  }

  void later(Runnable r, long ms) {
    main.postDelayed(
        () -> {
          if (live()) guard(r);
        },
        ms);
  }

  void guard(Runnable r) {
    if (!live()) return;
    try {
      if (!Screen.unlocked(c)) {
        c.stop();
        return;
      }
      r.run();
    } catch (RuntimeException ex) {
      end("Android could not complete this action.");
    }
  }

  void end(String message) {
    if (live()) {
      c.toast(message);
      c.bubble();
    }
  }

  void progress(String what) {
    if (status == null || !status.isAttachedToWindow()) {
      LinearLayout l = box(c, PANEL, 10);
      status = text(l, what, 15, MINT);
      button(l, "Cancel task", false, c::bubble);
      c.show(l, false, false);
    } else status.setText(what);
  }

  List<Apps.App> catalog() {
    PackageManager pm = c.getPackageManager();
    Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
    LinkedHashMap<ComponentName, Apps.App> apps = new LinkedHashMap<>();
    for (ResolveInfo item :
        pm.queryIntentActivities(launcher, PackageManager.ResolveInfoFlags.of(0))) {
      ActivityInfo a = item.activityInfo;
      if (a == null
          || !a.exported
          || !a.enabled
          || !a.applicationInfo.enabled
          || a.packageName.equals(c.getPackageName())) continue;
      ComponentName component = new ComponentName(a.packageName, a.name);
      apps.put(
          component,
          new Apps.App(
              a.packageName,
              item.loadLabel(pm).toString(),
              a.applicationInfo.loadLabel(pm).toString(),
              a.name));
    }
    // Some launchers have additional activity aliases. Exclude synthetic Settings entries.
    try {
      for (LauncherActivityInfo a :
          c.getSystemService(LauncherApps.class)
              .getActivityList(null, android.os.Process.myUserHandle())) {
        ComponentName comp = a.getComponentName();
        if (apps.containsKey(comp)
            || comp.getPackageName().equals(c.getPackageName())
            || comp.getClassName().contains("AppDetailsActivity")) continue;
        try {
          ActivityInfo info = pm.getActivityInfo(comp, PackageManager.ComponentInfoFlags.of(0));
          if (info.exported && info.enabled && info.applicationInfo.enabled)
            apps.put(
                comp,
                new Apps.App(
                    comp.getPackageName(),
                    a.getLabel().toString(),
                    a.getApplicationInfo().loadLabel(pm).toString(),
                    comp.getClassName()));
        } catch (PackageManager.NameNotFoundException ignored) {
        }
      }
    } catch (SecurityException ignored) {
    }
    return new ArrayList<>(apps.values());
  }

  void start() {
    guard(
        () -> {
          deadline = SystemClock.elapsedRealtime() + 60000;
          if (goal.app.isEmpty()) {
            pkg = Surface.foreground(c);
            if (pkg.isEmpty() || Screen.blocked(pkg) || pkg.equals(c.getPackageName())) {
              end("Open an ordinary app first.");
              return;
            }
            beginNavigation(false);
            return;
          }
          progress("Looking for " + goal.app + "…");
          later(
              () -> {
                Apps.Matches found = Apps.find(goal.app, catalog());
                if (found.exact) {
                  launch(found.items.get(0));
                  return;
                }
                if (found.items.isEmpty()) {
                  if (!goal.launchOnly() || goal.whatsapp()) {
                    end("No matching launchable app in this profile.");
                    return;
                  }
                  homeIcons();
                  return;
                }
                LinearLayout l = c.panel();
                text(l, "Which app?", 20, WHITE);
                for (Apps.App a : found.items) {
                  button(l, a.label + "\n" + a.pkg, false, () -> guard(() -> launch(a)));
                }
                c.finishPanel(l, false);
              },
              60);
        });
  }

  void homeIcons() {
    Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
    ResolveInfo h = c.getPackageManager().resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY);
    if (h == null || h.activityInfo == null || h.activityInfo.packageName.equals("android")) {
      end("No matching app in this profile.");
      return;
    }
    pkg = h.activityInfo.packageName;
    if (!pkg.equals(Surface.foreground(c))
        && !c.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)) {
      end("Could not open the home screen.");
      return;
    }
    progress("Checking home pages for " + goal.app + "…");
    beginNavigation(true);
  }

  void launch(Apps.App a) {
    pkg = a.pkg;
    launching = a;
    progress("Opening " + a.label + "…");
    if (!pkg.equals(Surface.foreground(c))) {
      try {
        c.startActivity(
            Intent.makeMainActivity(new ComponentName(pkg, a.activity))
                .addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
      } catch (ActivityNotFoundException | SecurityException e) {
        if (!retry()) return;
      }
    }
    beginNavigation(false);
  }

  boolean retry() {
    retried = true;
    Intent i = c.getPackageManager().getLaunchIntentForPackage(pkg);
    if (i == null) {
      end("Android did not expose a launch activity.");
      return false;
    }
    c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    return true;
  }

  void beginNavigation(boolean icons) {
    boolean wa = pkg.equals("com.whatsapp") || pkg.equals("com.whatsapp.w4b");
    if (goal.message && !wa) {
      end("Wrong messaging app. Nothing sent.");
      return;
    }
    nav = new Navigator(goal, wa, icons);
    later(this::tick, 520);
  }

  void tick() {
    if (SystemClock.elapsedRealtime() > deadline) {
      end("Task timed out. No further actions.");
      return;
    }
    String current = Surface.foreground(c);
    if (!pkg.equals(current)) {
      if (seen) {
        end("You left the app. Task cancelled.");
        return;
      }
      if (++launchWait == 6 && !retried && launching != null && !retry()) return;
      if (launchWait >= 14) {
        end("Android did not bring the requested app forward.");
        return;
      }
      later(this::tick, 350);
      return;
    }
    seen = true;
    if (goal.launchOnly() && !nav.icons) {
      c.bubble();
      return;
    }
    Surface s = Surface.read(c, pkg, goal, nav.whatsapp, nav.icons);
    if (s == null) {
      end("The screen is protected or no longer available.");
      return;
    }
    Navigator.Op op = nav.next(s.page);
    switch (op) {
      case STOP -> {
        end(nav.reason);
        return;
      }
      case DONE -> {
        end("Opened " + goal.target + ".");
        return;
      }
      case WAIT -> {
        later(this::tick, 380);
        return;
      }
      case REVIEW -> {
        reviewMatch(s);
        return;
      }
      case CONFIRM -> {
        reviewSend(s);
        return;
      }
      case SEND -> {
        end("A fresh send confirmation is required.");
        return;
      }
      case BACK -> {
        progress("Returning to the chat list…");
        if (!c.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)) {
          end("Could not return to Chats.");
          return;
        }
      }
      case OPEN -> {
        progress("Checking the chat for " + goal.target + "…");
        if (!s.click(s.matches.get(0))) {
          end("The contact moved. Nothing sent.");
          return;
        }
      }
      case SEARCH -> {
        progress("Trying search…");
        if (!s.click(s.search)) nav.unavailable(op);
      }
      case PICKER -> {
        progress("Looking in WhatsApp contacts…");
        if (!s.click(s.picker)) nav.unavailable(op);
      }
      case QUERY -> {
        progress("Searching for " + goal.target + "…");
        if (!s.write(s.field, goal.target)) nav.unavailable(op);
      }
      case NEXT, PREVIOUS -> {
        progress(nav.icons ? "Checking the next home page…" : "Looking through more results…");
        if (!s.move(op == Navigator.Op.NEXT)) nav.unavailable(op);
      }
      case DRAFT -> {
        if (!nav.sameChat(s.page) || !s.write(s.composer, goal.body)) {
          end("Could not safely prepare the draft.");
          return;
        }
        lastWindow = s.window;
        progress("Verifying the draft…");
      }
    }
    later(this::tick, op == Navigator.Op.QUERY ? 800 : 550);
  }

  void reviewMatch(Surface s) {
    String identity = s.matchKey;
    LinearLayout l = c.panel();
    String name = nav.icons ? goal.app : goal.target;
    text(l, "Found “" + name + "”", 20, WHITE);
    text(l, pkg, 14, MUTED);
    button(
        l,
        nav.icons ? "Open shortcut" : "Tap this result",
        true,
        () ->
            guard(
                () -> {
                  Surface fresh = Surface.read(c, pkg, goal, false, nav.icons);
                  if (fresh == null
                      || fresh.page.unsafe
                      || fresh.page.matches != 1
                      || !identity.equals(fresh.matchKey)
                      || !fresh.click(fresh.matches.get(0))) {
                    end("Target changed. No tap performed.");
                    return;
                  }
                  c.bubble();
                }));
    c.finishPanel(l, false);
    later(() -> end("Review expired."), 30000);
  }

  void reviewSend(Surface s) {
    String buttonKey = Surface.key(s.send), fieldKey = Surface.key(s.composer);
    String actual = s.page.title;
    if (lastWindow != s.window) {
      end("The conversation changed. Nothing sent.");
      return;
    }
    LinearLayout l = c.panel();
    text(l, "WhatsApp  •  " + actual, 21, WHITE);
    text(l, goal.body, 17, WHITE);
    text(l, "Check the chat before sending. Cancel leaves the draft in WhatsApp.", 14, ORANGE);
    button(
        l,
        "Send to " + actual,
        true,
        () ->
            guard(
                () -> {
                  Surface f = Surface.read(c, pkg, goal, true, false);
                  if (f == null
                      || f.window != lastWindow
                      || !nav.maySend(f.page)
                      || !actual.equals(f.page.title)
                      || !fieldKey.equals(Surface.key(f.composer))
                      || !buttonKey.equals(Surface.key(f.send))
                      || !nav.approve(f.page)
                      || nav.next(f.page) != Navigator.Op.SEND) {
                    end("Recipient, draft or screen changed. Nothing sent.");
                    return;
                  }
                  boolean accepted = f.click(f.send);
                  end(
                      accepted
                          ? "Send tapped once. Check WhatsApp for delivery."
                          : "Could not confirm the tap. Check WhatsApp.");
                }));
    c.finishPanel(l, false);
    later(() -> end("Review expired. Draft left in WhatsApp."), 30000);
  }
}
