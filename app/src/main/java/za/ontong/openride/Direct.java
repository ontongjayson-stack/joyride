package za.ontong.openride;

import static android.view.accessibility.AccessibilityNodeInfo.*;

import android.accessibilityservice.GestureDescription;
import android.graphics.*;
import android.os.Bundle;
import android.view.accessibility.*;
import java.util.*;

/** Local, user-specified commands. No arbitrary coordinates or model-generated gestures. */
final class Direct {
  static boolean handles(String command) {
    return command.matches(
        "swipe (left|right|up|down)|point to .+|highlight .+|drag .+ to .+|cursor"
            + " (left|right|start|end)|backspace");
  }

  static int next(String text, int cursor, String command) {
    if (cursor < 0 || cursor > text.length()) return -1;
    return switch (command) {
      case "cursor start" -> 0;
      case "cursor end" -> text.length();
      case "cursor left", "backspace" -> cursor == 0 ? -1 : text.offsetByCodePoints(cursor, -1);
      case "cursor right" -> cursor == text.length() ? -1 : text.offsetByCodePoints(cursor, 1);
      default -> -1;
    };
  }

  static void plan(Screen s, AccessibilityNodeInfo root, AccessibilityNodeInfo field, String cmd) {
    // Validate the whole visible hierarchy for sensitive controls before offering a gesture.
    s.visit(root, 0);
    String fingerprint = s.names().toString();
    s.steps.clear();
    if (s.unsafe) return;
    if (cmd.startsWith("cursor ") || cmd.equals("backspace")) {
      if (field == null
          || !field.isEnabled()
          || !field.isEditable()
          || !field.isVisibleToUser()
          || !field.isFocused()
          || !s.app.contentEquals(String.valueOf(field.getPackageName()))
          || field.getTextSelectionStart() != field.getTextSelectionEnd()) return;
      String text = Surface.input(field);
      if (text.length() > 2000 || text.isEmpty()) return;
      int at = field.getTextSelectionStart(), to = next(text, at, cmd);
      if (to < 0 || at == to) return;
      s.add(
          field,
          cmd,
          () -> {
            if (!field.isFocused()
                || !field.isEditable()
                || field.isPassword()
                || Planner.sensitive(field.getInputType())
                || !text.equals(Surface.input(field))
                || field.getTextSelectionStart() != at
                || field.getTextSelectionEnd() != at) return false;
            Bundle b = new Bundle();
            if (cmd.equals("backspace")) {
              b.putCharSequence(
                  ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                  text.substring(0, to) + text.substring(at));
              if (!field.performAction(ACTION_SET_TEXT, b)) return false;
            }
            b.putInt(ACTION_ARGUMENT_SELECTION_START_INT, to);
            b.putInt(ACTION_ARGUMENT_SELECTION_END_INT, to);
            boolean selected = field.performAction(ACTION_SET_SELECTION, b);
            return selected || cmd.equals("backspace");
          });
      if (!s.steps.isEmpty()) {
        Screen.Step step = s.steps.get(0);
        s.steps.set(0, new Screen.Step(cmd, step.identity + "|" + at + "|" + text, step.execute));
      }
      return;
    }
    Rect r = new Rect();
    root.getBoundsInScreen(r);
    if (r.width() < 100 || r.height() < 100) return;
    String identity = fingerprint + r.flattenToString();
    if (cmd.startsWith("swipe ")) {
      int dx = cmd.endsWith("left") ? -1 : cmd.endsWith("right") ? 1 : 0;
      int dy = cmd.endsWith("up") ? -1 : cmd.endsWith("down") ? 1 : 0;
      int x = r.centerX(), y = r.centerY(), a = dx * r.width() / 4, b = dy * r.height() / 4;
      s.steps.add(new Screen.Step(cmd, identity, () -> swipe(s, x - a, y - b, x + a, y + b, 320)));
      return;
    }
    String[] labels = cmd.replaceFirst("^(drag |point to |highlight )", "").split(" to ", 2);
    if (!cmd.startsWith("drag "))
      labels = new String[] {cmd.replaceFirst("^(point to |highlight )", "")};
    Rect[] found = new Rect[labels.length];
    for (int i = 0; i < labels.length; i++) {
      String name = labels[i];
      if (!Planner.safeLabel(name)) return;
      for (AccessibilityNodeInfo n : root.findAccessibilityNodeInfosByText(name)) {
        if (n.getWindowId() != s.window
            || !n.isVisibleToUser()
            || !n.isEnabled()
            || n.isPassword()
            || n.isEditable()
            || Planner.sensitive(n.getInputType())
            || !s.app.equals(Surface.value(n.getPackageName()))) continue;
        if (!Planner.normal(Surface.value(n.getText())).equals(name)
            && !Planner.normal(Surface.value(n.getContentDescription())).equals(name)) continue;
        Rect loc = new Rect();
        n.getBoundsInScreen(loc);
        if (found[i] != null || loc.isEmpty() || !r.contains(loc)) return;
        found[i] = loc;
        identity += Surface.key(n);
      }
      if (found[i] == null) return;
    }
    Rect a = found[0];
    if (labels.length == 1) {
      s.steps.add(new Screen.Step(cmd, identity, () -> s.c.point(a)));
    } else if (!Rect.intersects(a, found[1])) {
      Rect b = found[1];
      s.steps.add(
          new Screen.Step(
              cmd,
              identity,
              () -> swipe(s, a.centerX(), a.centerY(), b.centerX(), b.centerY(), 750)));
    }
  }

  private static boolean swipe(Screen s, int x, int y, int endX, int endY, int ms) {
    if (!Screen.unlocked(s.c) || !s.app.equals(Surface.foreground(s.c))) return false;
    Rect pathBounds =
        new Rect(
            Math.min(x, endX), Math.min(y, endY), Math.max(x, endX) + 1, Math.max(y, endY) + 1);
    boolean uncovered = false;
    for (AccessibilityWindowInfo w : s.c.getWindows()) {
      if (w.getDisplayId() != 0) continue;
      if (w.getId() == s.window && w.isFocused()) {
        uncovered = true;
        break;
      }
      Rect b = new Rect();
      w.getBoundsInScreen(b);
      if (Rect.intersects(b, pathBounds)) return false;
    }
    if (!uncovered) return false;
    Path p = new Path();
    p.moveTo(x, y);
    p.lineTo(endX, endY);
    return s.c.dispatchGesture(
        new GestureDescription.Builder()
            .addStroke(new GestureDescription.StrokeDescription(p, 0, ms))
            .build(),
        null,
        null);
  }
}
