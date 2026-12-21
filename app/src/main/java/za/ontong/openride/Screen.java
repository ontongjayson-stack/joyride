package za.ontong.openride;

import static android.view.accessibility.AccessibilityNodeInfo.*;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.*;
import android.content.pm.*;
import android.graphics.Rect;
import android.os.*;
import android.view.accessibility.*;
import java.util.*;

final class Screen {
  static class Step {
    final String name, identity;
    final java.util.function.BooleanSupplier execute;

    Step(String name, String identity, java.util.function.BooleanSupplier run) {
      this.name = name;
      this.identity = identity;
      execute = run;
    }
  }

  final List<Step> steps = new ArrayList<>();
  final String app;
  final int window;
  final Controls c;
  final String goal;
  int visited;
  boolean scroll = false, unsafe = false;

  static boolean unlocked(Context c) {
    return !c.getSystemService(KeyguardManager.class).isKeyguardLocked()
        && c.getSystemService(PowerManager.class).isInteractive();
  }

  static Screen read(Controls c, String goal) {
    if (!unlocked(c)) return null;
    for (AccessibilityWindowInfo w : c.getWindows()) {
      if (w.getDisplayId() != 0 || !w.isFocused()) continue;
      if (w.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) return null;
      AccessibilityNodeInfo root = w.getRoot();
      if (root == null || root.getPackageName() == null) return null;
      String pkg = root.getPackageName().toString();
      if (pkg.equals(c.getPackageName())
          || pkg.matches(
              "(?i).*(systemui|permissioncontroller|packageinstaller|\\.settings$|bank|wallet|authenticator|password|keychain|keyguard|\\.securitycenter).*"))
        return null;
      Screen screen = new Screen(c, goal, pkg, w.getId());
      AccessibilityNodeInfo field = root.findFocus(FOCUS_INPUT);
      if (field != null && (field.isPassword() || Planner.sensitive(field.getInputType())))
        return null;
      if (Planner.normal(goal).startsWith("type ")) {
        if (field != null && screen.writable(field)) {
          String value = goal.substring(goal.indexOf(' ') + 1).trim();
          if (!value.isEmpty() && value.length() <= 160) {
            screen.add(
                field,
                "Type " + value,
                () -> {
                  if (!screen.writable(field)) return false;
                  Bundle b = new Bundle();
                  b.putCharSequence(ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value);
                  return field.performAction(ACTION_SET_TEXT, b);
                });
          }
        }
      } else if (Planner.normal(goal).matches("(open|launch) .+")) {
        screen.launch();
      } else {
        screen.steps.add(
            new Step(
                "Go back",
                "back",
                () -> c.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)));
        screen.steps.add(
            new Step(
                "Go home",
                "home",
                () -> c.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)));
        screen.visit(root, 0);
      }
      return screen.unsafe ? null : screen;
    }
    return null;
  }

  Screen(Controls c, String goal, String app, int id) {
    this.c = c;
    this.goal = goal;
    this.app = app;
    window = id;
  }

  boolean writable(AccessibilityNodeInfo n) {
    return n.isEnabled()
        && n.isFocused()
        && n.isEditable()
        && n.isVisibleToUser()
        && !n.isPassword()
        && app.contentEquals(String.valueOf(n.getPackageName()))
        && !Planner.sensitive(n.getInputType())
        && (n.isShowingHintText() || n.getText() == null || n.getText().length() == 0);
  }

  void launch() {
    PackageManager pm = c.getPackageManager();
    Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
    String target = Planner.normal(goal).split(" ", 2)[1].trim();
    Set<String> seen = new HashSet<>();
    for (ResolveInfo info :
        pm.queryIntentActivities(launcher, PackageManager.ResolveInfoFlags.of(0))) {
      String name = Planner.clean(info.loadLabel(pm).toString());
      String pkg = info.activityInfo.packageName;
      if (!Planner.normal(name).equals(target) || !seen.add(pkg) || pkg.equals(c.getPackageName()))
        continue;
      Intent i = pm.getLaunchIntentForPackage(pkg);
      if (i != null)
        steps.add(
            new Step(
                "Open " + name,
                pkg,
                () -> {
                  c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                  return true;
                }));
    }
  }

  void add(AccessibilityNodeInfo n, String name, java.util.function.BooleanSupplier run) {
    Rect bounds = new Rect();
    n.getBoundsInScreen(bounds);
    String key =
        name
            + "|"
            + n.getViewIdResourceName()
            + "|"
            + bounds.flattenToString()
            + "|"
            + n.hashCode();
    steps.add(
        new Step(
            name,
            key,
            () ->
                n.refresh()
                    && n.isVisibleToUser()
                    && n.isEnabled()
                    && n.getWindowId() == window
                    && run.getAsBoolean()));
  }

  void visit(AccessibilityNodeInfo n, int depth) {
    if (visited++ >= 160 || depth > 18 || unsafe) return;
    if (n.isPassword() || Planner.sensitive(n.getInputType())) {
      unsafe = true;
      return;
    }
    if (n.isVisibleToUser() && n.isEnabled() && app.equals(String.valueOf(n.getPackageName()))) {
      if (n.isScrollable() && !scroll) {
        scroll = true;
        add(n, "Scroll down", () -> n.performAction(ACTION_SCROLL_FORWARD));
        add(n, "Scroll up", () -> n.performAction(ACTION_SCROLL_BACKWARD));
      }
      if (n.isClickable() && !n.isEditable() && steps.size() < 16) {
        CharSequence raw = n.getContentDescription();
        if (raw == null || raw.length() == 0) raw = n.getText();
        if (raw != null) {
          String label = Planner.clean(raw.toString());
          if (Planner.safeLabel(label)) add(n, "Tap " + label, () -> n.performAction(ACTION_CLICK));
        }
      }
    }
    for (int i = 0; i < n.getChildCount() && visited < 160 && i < 160; i++) {
      AccessibilityNodeInfo child = n.getChild(i);
      if (child != null) visit(child, depth + 1);
    }
  }

  List<String> names() {
    List<String> out = new ArrayList<>();
    for (Step s : steps) out.add(s.name);
    return out;
  }

  boolean apply(int index) {
    Screen fresh = read(c, goal);
    if (fresh == null
        || fresh.window != window
        || !app.equals(fresh.app)
        || !names().equals(fresh.names())) return false;
    Step now = fresh.steps.get(index);
    return now.identity.equals(steps.get(index).identity) && now.execute.getAsBoolean();
  }
}
