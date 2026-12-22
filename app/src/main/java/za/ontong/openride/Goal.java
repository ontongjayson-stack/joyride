package za.ontong.openride;

import java.util.regex.*;

/** Parse the parts the user supplied. Never infer a recipient or message from screen contents. */
final class Goal {
  final String app, target, body;
  final boolean message;

  Goal(String app, String target, boolean message, String body) {
    this.app = app;
    this.target = target;
    this.message = message;
    this.body = body;
  }

  boolean whatsapp() {
    return Apps.query(app).matches("whatsapp(business)?");
  }

  boolean launchOnly() {
    return target.isEmpty() && !message;
  }

  Goal withBody(String value) {
    return new Goal(app, target, true, value);
  }

  private static final String WA = "(what(?:’|')?s\\s*app(?:\\s+business)?)";
  private static final String BRIDGE = "(?:\\s*[,;]\\s*|\\s+)(?:(?:and\\s+)?(?:then\\s+)?)";
  private static final String OPEN =
      "(?:open(?:\\s+up)?|launch|start|go\\s+(?:to|into)|take me to|find and open)\\s+";
  private static final String FIND = "(?:go to|look for|search(?: for)?|find|tap|select|open)\\s+";
  private static final String SAY =
      "(?:\\s*[:,]\\s*|\\s+(?:saying|that says|which says|reading|to say|says)\\s*[:,]?\\s*)";

  private static Matcher match(String p, String s) {
    return Pattern.compile("^" + p + "$", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE)
        .matcher(s);
  }

  private static Goal chat(String app, String person, String body) {
    return new Goal(
        app,
        person.trim().replaceFirst("[,;.!?]+$", "").trim(),
        true,
        body == null ? "" : body.trim());
  }

  static Goal parse(String input) {
    String s = input.trim().replaceFirst("(?i)^(?:(?:could|can|would) you |please )+", "");
    Matcher m =
        match(
            "(?:"
                + OPEN
                + ")?"
                + WA
                + BRIDGE
                + "send (.+?) (?:a )?(?:message|text)(?:"
                + SAY
                + "(.+))?",
            s);
    if (m.matches() && !m.group(2).equalsIgnoreCase("a"))
      return chat(m.group(1), m.group(2), m.group(3));
    m =
        match(
            "(?:"
                + OPEN
                + ")?"
                + WA
                + BRIDGE
                + "send (?:a )?(?:message|text) to (.+?)(?:"
                + SAY
                + "(.+))?",
            s);
    if (m.matches()) return chat(m.group(1), m.group(2), m.group(3));
    m =
        match(
            "send (.+?) (?:a )?(?:message|text) (?:on|via|using) " + WA + "(?:" + SAY + "(.+))?",
            s);
    if (m.matches()) return chat(m.group(2), m.group(1), m.group(3));
    m =
        match(
            "(?:"
                + OPEN
                + ")?"
                + WA
                + BRIDGE
                + "tell (.+?)"
                + " ((?:I|we|you|he|she|they|it|my|the|please|that|I'm|I'll|I’m|I’ll)\\b.+)",
            s);
    if (m.matches()) return chat(m.group(1), m.group(2), m.group(3));
    m =
        match(
            "(?:"
                + OPEN
                + ")?"
                + WA
                + BRIDGE
                + "(?:"
                + FIND
                + ")?(.+?)"
                + BRIDGE
                + "(?:send(?: (?:him|her|them))?(?: (?:a |the )?(?:message|text))?|message"
                + " (?:him|her|them))(?:"
                + SAY
                + "(.+)|\\s+(.+))?",
            s.replaceFirst("(?i)(message|text)[.!?]$", "$1"));
    if (m.matches())
      return chat(m.group(1), m.group(2), m.group(3) != null ? m.group(3) : m.group(4));
    m = match("send (?:a )?" + WA + "(?: (?:message|text))? to (.+?)(?:" + SAY + "(.+))?", s);
    if (m.matches()) return chat(m.group(1), m.group(2), m.group(3));
    m =
        match(
            "(?:"
                + OPEN
                + ")?"
                + WA
                + BRIDGE
                + "(?:send (?:a )?(?:message|text) to |message |text |tell )(.+?)(?:"
                + SAY
                + "(.+))?",
            s);
    if (m.matches()) return chat(m.group(1), m.group(2), m.group(3));
    m =
        match(
            "(?:message|text|send (?:a )?message to) (.+?) (?:on|via|using) "
                + WA
                + "(?:"
                + SAY
                + "(.+))?",
            s);
    if (m.matches()) return chat(m.group(2), m.group(1), m.group(3));
    m = match(WA + " (.+?)" + SAY + "(.+)", s);
    if (m.matches()) return chat(m.group(1), m.group(2), m.group(3));
    m = match(OPEN + "(.+?)" + BRIDGE + FIND + "(.+)", s);
    if (m.matches())
      return new Goal(m.group(1).trim(), m.group(2).trim().replaceFirst("[.!?]$", ""), false, "");
    m = match("(?:find|search for|look for) (.+?) (?:in|on) (.+)", s);
    if (m.matches()) return new Goal(m.group(2).trim(), m.group(1).trim(), false, "");
    m = match(OPEN + "(.+)", s);
    if (m.matches()) return new Goal(m.group(1).trim(), "", false, "");
    m = match("(?:find|look for|search for|tap|click) (.+)", s);
    if (m.matches()) return new Goal("", m.group(1).trim().replaceFirst("[.!?]$", ""), false, "");
    return null;
  }

  private static final Pattern PRIVATE =
      Pattern.compile(
          "(?i)\\b(?:pin|passcode|password|otp|sk-or|verification code|one.time code)\\b|\\d{4,}");

  static boolean validBody(String body) {
    return !body.isBlank()
        && body.length() <= 400
        && !PRIVATE.matcher(body).find()
        && !body.matches("(?s).*[\\p{Cc}\\p{Cf}].*");
  }

  boolean valid() {
    return app.length() <= 72
        && (app.isEmpty() || !Apps.key(app).isEmpty())
        && !app.matches(
            "(?i).*(?:\\band then\\b|\\band send\\b|\\bmessage to\\b|\\bsaying\\b|[,;]).*")
        && (launchOnly()
            || (!target.isEmpty()
                && !target.matches("(?i)and|then|to|a|send")
                && target.length() <= 64
                && !Planner.RISK.matcher(target).find()
                && !target.matches("(?i).*(?:\\band send\\b|\\bsaying\\b|[,;]).*")))
        && (!message || whatsapp() && (body.isEmpty() || validBody(body)));
  }
}
