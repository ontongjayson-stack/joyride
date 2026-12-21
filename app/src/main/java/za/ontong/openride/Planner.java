package za.ontong.openride;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

final class Planner {
  static final String SYSTEM =
      "Pick the most relevant Android action from the list. Copy the exact action name only. If"
          + " none works, say None.";
  static final Pattern RISK =
      Pattern.compile(
          "(?i)\\b(send|post|publish|delete|remove|pay|buy|purchase|transfer|confirm|allow|approve|grant|install|uninstall|call|submit|order|checkout|subscribe|sign"
              + " in|login|log"
              + " in|reset|password|pin|otp|passcode|sk-or|token|secret|card|erase|accept|agree|unlock)\\b|\\d{4,}|@|https?://");

  static boolean sensitive(int input) {
    // Same input class + variation checks used by Joyride's SkydiveEditor.
    int v = input & 0xfff;
    return v == 0x81 || v == 0x91 || v == 0xe1 || v == 0x12;
  }

  static String clean(String raw) {
    return raw.replaceAll("[\\p{C}<>|]+", " ").replaceAll("\\s+", " ").trim();
  }

  static boolean safeLabel(String raw) {
    return !raw.isEmpty() && !raw.contains(",") && raw.length() <= 48 && !RISK.matcher(raw).find();
  }

  static String prompt(String goal, List<String> labels) {
    return "Request: "
        + clean(goal)
        + "\nChoose from: "
        + String.join(", ", labels)
        + ", None\nAction:";
  }

  static int parse(String answer, List<String> labels) {
    int i = labels.indexOf(answer.trim());
    return i >= 0 && i == labels.lastIndexOf(answer.trim()) ? i : -1;
  }

  static String normal(String goal) {
    return clean(goal).toLowerCase(Locale.ROOT).replaceFirst("[.!?]+$", "").trim();
  }

  static int exact(String goal, List<String> labels) {
    String cmd = normal(goal).replaceFirst("^please ", "").replaceFirst("^click ", "tap ");
    if (cmd.equals("home") || cmd.matches("(go to |show )(the )?(main|home) screen"))
      cmd = "go home";
    if (cmd.equals("back") || cmd.equals("go to the previous screen")) cmd = "go back";
    if (cmd.matches("scroll (towards|toward|to) (the )?top")) cmd = "scroll up";
    if (cmd.matches("scroll (towards|toward|to) (the )?bottom")) cmd = "scroll down";
    if (cmd.startsWith("launch ")) cmd = "open " + cmd.substring(7);
    int found = -1;
    for (int i = 0; i < labels.size(); i++) {
      String label = normal(labels.get(i));
      if (label.equals(cmd)) {
        if (found >= 0) return -2;
        found = i;
      }
    }
    return found;
  }
}
