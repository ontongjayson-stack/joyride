package za.ontong.openride;

import static org.junit.Assert.*;

import java.io.*;
import java.util.*;
import org.junit.Test;

public class WakeWordTest {
  private float[][] phrase(int length, int gain, boolean reverse, int noise) {
    WakeWord.Detector d = new WakeWord.Detector();
    Random r = new Random(731);
    double phase = 0;
    float[][] last = null;
    int[] pitch = {330, 690, 490, 1050};
    for (int i = -10; i < length + 20; i++) {
      short[] frame = new short[320];
      for (int k = 0; k < 320; k++) {
        double y = r.nextGaussian() * noise;
        if (i >= 0 && i < length) {
          int j = i * 4 / length;
          phase += 2 * Math.PI * pitch[reverse ? 3 - j : j] / 16000;
          y += gain * (Math.sin(phase) + .55 * Math.sin(2 * phase));
        }
        frame[k] = (short) y;
      }
      float[][] event = d.accept(frame);
      if (event != null) {
        assertNull(last);
        last = event;
      }
    }
    return last;
  }

  private WakeWord profile() {
    WakeWord w = new WakeWord();
    assertTrue(w.add(phrase(36, 5000, false, 0)));
    assertTrue(w.add(phrase(40, 3500, false, 7)));
    assertTrue(w.add(phrase(42, 4800, false, 3)));
    return w;
  }

  @Test
  public void silenceAndClicksDoNotActivate() {
    assertNull(phrase(40, 0, false, 0));
    assertNull(phrase(7, 2000, false, 0));
    assertNull(phrase(140, 5000, false, 1));
    assertNull(phrase(35, 0, false, 12));
  }

  @Test
  public void requiresThreeConsistentExamples() {
    WakeWord w = new WakeWord();
    float[][] f = phrase(40, 3000, false, 0);
    assertTrue(w.add(f));
    assertTrue(w.add(f));
    assertFalse(w.matches(f));
    assertFalse(w.add(null));
    assertFalse(w.add(phrase(40, 3000, true, 6)));
    assertEquals(2, w.size());
    assertTrue(w.add(f));
    assertFalse(w.add(f));
  }

  @Test
  public void respectsOrderTempoAndLevel() {
    WakeWord w = profile();
    assertTrue(w.matches(phrase(43, 2700, false, 10)));
    assertFalse(w.matches(phrase(43, 2700, true, 10)));
    assertFalse(w.matches(phrase(93, 2700, false, 10)));
    assertFalse(w.matches(null));
  }

  @Test
  public void persistedFeaturesRoundTrip() throws Exception {
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    profile().save(new DataOutputStream(bytes));
    assertTrue(bytes.size() < 12000);
    WakeWord loaded =
        WakeWord.load(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
    assertTrue(loaded.matches(phrase(39, 4500, false, 5)));
    assertFalse(loaded.matches(phrase(39, 4500, true, 5)));
  }

  @Test
  public void rejectsPartialOrDamagedProfile() throws Exception {
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    assertThrows(IOException.class, () -> new WakeWord().save(new DataOutputStream(bytes)));
    profile().save(new DataOutputStream(bytes));
    byte[] b = bytes.toByteArray();
    assertThrows(
        IOException.class,
        () -> WakeWord.load(new DataInputStream(new ByteArrayInputStream(b, 0, b.length - 2))));
    b[4] = 1;
    assertThrows(
        IOException.class, () -> WakeWord.load(new DataInputStream(new ByteArrayInputStream(b))));
  }
}
