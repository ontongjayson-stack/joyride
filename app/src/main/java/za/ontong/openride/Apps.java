package za.ontong.openride;

import java.text.Normalizer;
import java.util.*;

/** Pure app resolution. Only a unique exact match can open without a picker. */
final class Apps {
  static final class App {
    final String pkg, label, full, activity;

    App(String pkg, String label, String full, String activity) {
      this.pkg = pkg;
      this.label = label;
      this.full = full;
      this.activity = activity;
    }
  }

  static String key(String s) {
    return Normalizer.normalize(s, Normalizer.Form.NFD)
        .toLowerCase(Locale.ROOT)
        .replaceAll("[^\\p{L}\\p{N}]", "");
  }

  static String query(String s) {
    String q = key(s);
    return switch (q) {
      case "whatsup", "whatsap", "watsapp", "whatsappmessenger" -> "whatsapp";
      case "utube" -> "youtube";
      case "googlemail" -> "gmail";
      default -> q;
    };
  }

  static class Matches {
    final List<App> items = new ArrayList<>();
    boolean exact;
  }

  static Matches find(String spoken, List<App> apps) {
    String q = query(spoken);
    Matches out = new Matches();
    if (q.isEmpty()) return out;
    String wa =
        q.equals("whatsapp")
            ? "com.whatsapp"
            : q.equals("whatsappbusiness") ? "com.whatsapp.w4b" : "";
    int high = 0;
    for (App a : apps) {
      String l = key(a.label), f = key(a.full);
      int score = 0;
      if (!wa.isEmpty()) {
        if (wa.equals(a.pkg)) score = 5;
      } else if (q.equals(l) || spoken.equalsIgnoreCase(a.pkg)) score = 5;
      else if (q.equals(f)) score = 4;
      else if (q.length() >= 3
          && (q.equals(l + "app")
              || q.equals("the" + l + "app")
              || q.equals("the" + l)
              || q.equals("google" + l)
              || l.equals("google" + q))) score = 3;
      else if (q.length() >= 3 && (l.contains(q) || f.contains(q) || a.pkg.endsWith("." + q)))
        score = 2;
      else if (q.length() >= 5 && near(q, l)) score = 1;
      if (score == 0 || score < high) continue;
      if (score > high) {
        high = score;
        out.items.clear();
      }
      out.items.add(a);
    }
    out.exact = high >= 4 && out.items.size() == 1;
    return out;
  }

  static boolean near(String a, String b) {
    if (Math.abs(a.length() - b.length()) > 1) return false;
    int i = 0, j = 0, d = 0;
    while (i < a.length() && j < b.length()) {
      if (a.charAt(i) == b.charAt(j)) {
        i++;
        j++;
        continue;
      }
      if (++d > 1) return false;
      if (a.length() >= b.length()) i++;
      if (b.length() >= a.length()) j++;
    }
    return d + a.length() - i + b.length() - j <= 1;
  }
}
