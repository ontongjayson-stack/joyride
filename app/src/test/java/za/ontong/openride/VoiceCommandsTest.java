package za.ontong.openride;

import static org.junit.Assert.*;

import java.util.List;
import org.json.*;
import org.junit.Test;

public class VoiceCommandsTest {
  final VoiceCommands v =
      new VoiceCommands(List.of("Clock", "Music", "Maps", "YouTube", "WhatsApp", "Royal Kingdom"));

  @Test
  public void commandWorksWithOrWithoutPrefix() {
    for (String phrase :
        new String[] {
          "hey milo open whats app",
          "milo open what's up",
          "open whats app",
          "Hey Milo, open WhatsApp"
        }) assertEquals("open WhatsApp", v.route(phrase));
    assertEquals("open YouTube", v.route("open you tube"));
    assertEquals("open YouTube", v.route("Milo open YouTube."));
    assertEquals("open Maps", v.route("please launch maps"));
    assertEquals("open Royal Kingdom", v.route("start royal kingdom"));
  }

  @Test
  public void acceptsSuccessiveCommands() {
    for (int i = 0; i < 5; i++) assertEquals("open YouTube", v.route("open you tube"));
    assertEquals("go back", v.route("hey milo go back"));
    assertTrue(VoiceCommands.navigation("swipe right"));
    assertFalse(VoiceCommands.navigation("tap send"));
  }

  @Test
  public void neverRunPartialSpeechOrInstructionsInsideNarration() {
    for (String phrase :
        new String[] {
          "hey milo [unk] open you tube",
          "[unk]",
          "do not open maps",
          "milo did open you tube",
          "open music then pay",
          "open",
          "my name is milo",
          "go back and send",
          "open nonexistent",
          "send to contact",
          "yes",
          "confirm",
          ""
        }) assertNull(phrase, v.route(phrase));
  }

  @Test
  public void listenStopAndMuteAreSeparate() {
    assertEquals("listen", v.route("Hey Milo!"));
    assertEquals("stop", v.route("Milo stop listening"));
    assertEquals("mute", v.route("mute microphone"));
    assertEquals("stop", v.route("stop milo"));
  }

  @Test
  public void vocabularyIsValidJson() throws Exception {
    JSONArray a = new JSONArray(v.grammar());
    assertTrue(a.length() > 10);
    assertTrue(v.grammar().contains("open maps"));
    assertTrue(v.grammar().contains("[unk]"));
  }
}
