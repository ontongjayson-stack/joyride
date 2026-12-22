package za.ontong.openride;

import java.io.*;
import java.nio.*;
import java.util.*;

/** Optional, host-only synthetic audio smoke test. No recordings or network required. */
public class WakeAudioCheck {
  static byte[] speech(String voice, String phrase) throws Exception {
    Process p =
        new ProcessBuilder(
                "ffmpeg",
                "-nostdin",
                "-loglevel",
                "error",
                "-f",
                "lavfi",
                "-i",
                "flite=text='" + phrase + "':voice=" + voice,
                "-ar",
                "16000",
                "-f",
                "s16le",
                "pipe:1")
            .redirectError(ProcessBuilder.Redirect.INHERIT)
            .start();
    byte[] bytes = p.getInputStream().readAllBytes();
    if (p.waitFor() != 0 || bytes.length == 0) throw new IOException("FFmpeg with Flite required");
    return bytes;
  }

  static float[][] sample(byte[] bytes, double rate, int noise) {
    ShortBuffer b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
    WakeWord.Detector detector = new WakeWord.Detector();
    Random random = new Random(3);
    for (int offset = 0; offset < b.limit() / rate + 6000; offset += WakeWord.HOP) {
      short[] frame = new short[WakeWord.HOP];
      for (int i = 0; i < frame.length; i++) {
        int x = (int) ((offset + i) * rate);
        if (x < b.limit()) frame[i] = (short) (b.get(x) * .7 + random.nextGaussian() * noise);
      }
      float[][] v = detector.accept(frame);
      if (v != null) return v;
    }
    return null;
  }

  public static void main(String[] args) throws Exception {
    int enrolled = 0, hits = 0, wrong = 0, total = 0;
    for (String voice : new String[] {"slt", "rms", "awb", "kal16"}) {
      byte[] clip = speech(voice, "hey milo");
      WakeWord w = new WakeWord();
      for (double rate : new double[] {1, .96, 1.04})
        if (!w.add(sample(clip, rate, 8))) throw new AssertionError("Enrollment failed " + voice);
      enrolled++;
      for (double rate : new double[] {.91, 1.09, 1.015})
        if (w.matches(sample(clip, rate, 25))) hits++;
      for (String phrase :
          new String[] {
            "hey my low",
            "hey miles",
            "hello",
            "good morning",
            "hey google",
            "hey kody",
            "open whatsapp",
            "send a message",
            "hey nico",
            "please stop",
            "hey willow",
            "hey michael",
            "hi there",
            "hey mabel",
            "my loan",
            "hey pilot",
            "tea time",
            "are you there",
            "go home",
            "play music"
          }) {
        total++;
        if (w.matches(sample(speech(voice, phrase), 1, 10))) {
          System.out.println(voice + " matched " + phrase);
          wrong++;
        }
      }
    }
    System.out.printf(
        "Enrolled %d, matched %d/%d altered positives, triggered on %d/%d other utterances%n",
        enrolled, hits, enrolled * 3, wrong, total);
    if (hits == 0 || wrong == total) throw new AssertionError("Detector not discriminating");
  }
}
