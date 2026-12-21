package za.ontong.openride;

import static org.junit.Assert.*;

import java.io.*;
import java.util.List;
import org.json.*;
import org.junit.Test;

public class PlannerTest {
  private final List<String> choices =
      List.of(
          "Go back",
          "Go home",
          "Scroll down",
          "Scroll up",
          "Tap Search",
          "Tap Settings",
          "Tap Profile");

  @Test
  public void exactShortcuts() {
    assertEquals(0, Planner.exact("BACK!", choices));
    assertEquals(1, Planner.exact("home", choices));
    assertEquals(2, Planner.exact("Scroll down", choices));
    assertEquals(1, Planner.exact("go to the main screen", choices));
    assertEquals(3, Planner.exact("scroll towards the top", choices));
    assertEquals(4, Planner.exact("please click search", choices));
    assertEquals(0, Planner.exact("Launch Calendar", List.of("Open Calendar")));
    assertEquals(0, Planner.exact("Type Hello", List.of("Type Hello")));
  }

  @Test
  public void noPartialMatch() {
    assertEquals(-1, Planner.exact("tap sea", choices));
    assertEquals(-1, Planner.exact("open Calendar and send", List.of("Open Calendar")));
  }

  @Test
  public void noAmbiguousTarget() {
    List<String> twice = List.of("Tap Yes", "Tap Yes");
    assertEquals(-2, Planner.exact("tap yes", twice));
    assertEquals(-1, Planner.parse("Tap Yes", twice));
  }

  @Test
  public void rejectUntrustedModelOutput() {
    for (String a :
        List.of(
            "",
            "0",
            "Tap Search then Go home",
            "None",
            "Tap Confirm",
            "{\"action\":\"buy\"}",
            "Tap Settings\nGo back")) assertEquals(-1, Planner.parse(a, choices));
    assertEquals(5, Planner.parse(" Tap Settings\n", choices));
  }

  @Test
  public void blockSensitiveLabels() {
    for (String a :
        List.of(
            "PAY",
            "Send message",
            "OTP 588312",
            "Buy a pizza",
            "Enter password",
            "Confirm order",
            "hello@site",
            "Yes, No")) assertFalse(Planner.safeLabel(a));
    assertTrue(Planner.safeLabel("Search"));
  }

  @Test
  public void passwordVariants() {
    for (int i : new int[] {0x81, 0x91, 0xe1, 0x12, 0x80081}) assertTrue(Planner.sensitive(i));
    assertFalse(Planner.sensitive(1));
  }

  @Test
  public void cloudContract() throws Exception {
    String prompt = Planner.prompt("show my account", choices);
    JSONObject request = Engines.request(prompt);
    assertEquals("openrouter/free", request.getString("model"));
    assertEquals("deny", request.getJSONObject("provider").getString("data_collection"));
    assertEquals(2, request.getJSONArray("messages").length());
    assertEquals(prompt, request.getJSONArray("messages").getJSONObject(1).getString("content"));
    assertFalse(request.toString().contains("Bearer"));
    assertEquals(
        6,
        Planner.parse(
            Engines.extract("{\"choices\":[{\"message\":{\"content\":\"Tap Profile\"}}]}"),
            choices));
  }

  @Test(expected = JSONException.class)
  public void malformedResponse() throws Exception {
    Engines.extract("{\"error\":\"unavailable\"}");
  }

  @Test
  public void invalidImportLeavesOldCopy() throws Exception {
    File dst = File.createTempFile("test-model", ".gguf");
    try {
      try (FileOutputStream out = new FileOutputStream(dst)) {
        out.write(3);
      }
      try {
        Engines.install(new ByteArrayInputStream(new byte[] {1, 2}), dst);
        fail();
      } catch (IOException expected) {
        assertEquals(1, dst.length());
      }
    } finally {
      dst.delete();
    }
  }
}
