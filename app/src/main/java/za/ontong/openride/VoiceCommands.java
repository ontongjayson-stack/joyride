package za.ontong.openride;

import java.util.*;
import org.json.*;

/** Small explicit command language. Never treat fragments in a conversation as instructions. */
final class VoiceCommands {
  private static final List<String> NAV =
      List.of(
          "go back",
          "go home",
          "scroll down",
          "scroll up",
          "swipe left",
          "swipe right",
          "swipe up",
          "swipe down");
  private final Map<String, String> commands = new LinkedHashMap<>();
  private final Set<String> grammar = new LinkedHashSet<>();

  VoiceCommands(Collection<String> appNames) {
    Collections.addAll(
        grammar,
        "[unk]",
        "hey milo",
        "milo",
        "hey my low",
        "open",
        "launch",
        "start",
        "please open");
    for (String cmd : NAV) command(cmd, cmd);
    for (String cmd :
        List.of("stop listening", "stop milo", "stop session", "mute microphone", "mute milo"))
      command(cmd, cmd.startsWith("stop") ? "stop" : "mute");
    for (String cmd :
        List.of("watch my screen", "play the next round", "suggest a move", "open app drawer"))
      command(cmd, cmd);
    for (String label : appNames) {
      String spoken =
          Planner.normal(label).replaceAll("[^a-z' ]+", " ").replaceAll(" +", " ").trim();
      if (spoken.length() < 2
          || spoken.length() > 42
          || Planner.RISK.matcher(label).find()
          || !Apps.key(label).equals(Apps.key(spoken))) continue;
      if (Apps.key(spoken).equals("whatsapp") || Apps.key(spoken).equals("youtube")) continue;
      app(spoken, label);
    }
    commands.put("open whatsapp", "open WhatsApp");
    app("whats app", "WhatsApp");
    app("what's app", "WhatsApp");
    app("what's up", "WhatsApp");
    app("whats up", "WhatsApp");
    app("you tube", "YouTube");
    app("youtube", "YouTube");
  }

  private void command(String phrase, String result) {
    grammar.add(phrase);
    commands.put(phrase, result);
  }

  private void app(String phrase, String label) {
    command("open " + phrase, "open " + label);
  }

  String grammar() {
    return new JSONArray(grammar).toString();
  }

  static boolean navigation(String command) {
    return NAV.contains(command);
  }

  String route(String raw) {
    if (raw == null || raw.contains("[unk]") || raw.length() > 100) return null;
    String s = Planner.normal(raw.replace(',', ' '));
    if (s.matches("hey (milo|my low)|milo")) return "listen";
    s =
        s.replaceFirst("^(?:hey (?:milo|my low)|milo) +", "")
            .replaceFirst("^please +", "")
            .replaceFirst("^(?:launch|start) +", "open ");
    return commands.get(s);
  }
}
