package za.ontong.openride;

import java.io.*;
import java.util.Arrays;

/** User-enrolled keyword spotting. Input is mono signed 16 kHz PCM. */
final class WakeWord {
  static final int HOP = 320, MIN = 17, MAX = 105, BANDS = 20;
  private static final int FFT = 512;
  private static final double[] window = new double[HOP],
      cos = new double[FFT / 2],
      sin = new double[FFT / 2];
  private static final int[] edges = new int[BANDS + 2];

  static {
    for (int i = 0; i < HOP; i++) window[i] = .54 - .46 * Math.cos(2 * Math.PI * i / (HOP - 1));
    for (int i = 0; i < FFT / 2; i++) {
      cos[i] = Math.cos(-2 * Math.PI * i / FFT);
      sin[i] = Math.sin(-2 * Math.PI * i / FFT);
    }
    for (int i = 0; i < edges.length; i++)
      edges[i] =
          (int) Math.round((800 * Math.pow(9.0, i / (double) (BANDS + 1)) - 700) * FFT / 16000);
  }

  // Measure only signal energy until speech starts. Discard an overlong utterance until quiet.
  static final class Detector {
    private final short[] pcm = new short[(MAX + 16) * HOP];
    private int frames, quiet;
    private boolean overflow;
    private double floor = 42;
    private int warmup;

    float[][] accept(short[] samples) {
      double power = 0;
      for (short s : samples) power += (double) s * s;
      double rms = Math.sqrt(power / HOP);
      if (warmup++ < 5) {
        floor = Math.max(24, Math.min(1200, rms * .4 + floor * .6));
        return null;
      }
      boolean voice = rms > Math.max(68, floor * (frames == 0 ? 3 : 2));
      if (frames == 0 && !voice) {
        floor = .96 * floor + .04 * rms;
        return null;
      }
      if (!overflow) System.arraycopy(samples, 0, pcm, frames * HOP, HOP);
      frames++;
      if (frames > MAX + 15) {
        overflow = true;
        floor = .95 * floor + .05 * Math.min(1200, rms);
      }
      quiet = voice ? 0 : quiet + 1;
      if (quiet < 14) return null;
      int n = frames - quiet;
      boolean usable = !overflow && n >= MIN && n <= MAX;
      overflow = false;
      frames = quiet = 0;
      float[][] f = usable ? features(pcm, n) : null;
      Arrays.fill(pcm, (short) 0);
      return f;
    }
  }

  /** Log mel spectrum with per-frame gain normalisation and partial channel compensation. */
  private static float[][] features(short[] pcm, int n) {
    double[] re = new double[FFT], im = new double[FFT], means = new double[BANDS];
    float[][] out = new float[n][BANDS];
    for (int t = 0; t < n; t++) {
      Arrays.fill(re, 0);
      Arrays.fill(im, 0);
      for (int j = 0; j < HOP; j++) {
        int k = t * HOP + j;
        re[Integer.reverse(j) >>> 23] = (pcm[k] - (j == 0 ? 0 : .96 * pcm[k - 1])) * window[j];
      }
      for (int width = 2; width <= FFT; width *= 2) {
        int half = width / 2;
        for (int base = 0; base < FFT; base += width)
          for (int j = 0; j < half; j++) {
            int i = base + j, k = i + half, u = j * (FFT / width);
            double a = re[k] * cos[u] - im[k] * sin[u], b = re[k] * sin[u] + im[k] * cos[u];
            re[k] = re[i] - a;
            im[k] = im[i] - b;
            re[i] += a;
            im[i] += b;
          }
      }
      for (int k = 0; k <= FFT / 2; k++) re[k] = re[k] * re[k] + im[k] * im[k];
      double avg = 0;
      for (int i = 0; i < BANDS; i++) {
        int l = edges[i], m = edges[i + 1], r = edges[i + 2];
        double sum = 0;
        for (int k = l; k < m; k++) sum += re[k] * (k - l) / (m - l);
        for (int k = m; k < r; k++) sum += re[k] * (r - k) / (r - m);
        out[t][i] = (float) Math.log(1000 + sum / (r - l));
        avg += out[t][i] / BANDS;
      }
      for (int i = 0; i < BANDS; i++) {
        out[t][i] -= avg;
        means[i] += out[t][i] / n;
      }
    }
    for (float[] frame : out) {
      double norm = 1;
      for (int i = 0; i < BANDS; i++) {
        frame[i] -= .68 * means[i];
        norm += frame[i] * frame[i];
      }
      norm = Math.sqrt(norm);
      for (int i = 0; i < BANDS; i++) frame[i] /= norm;
    }
    return out;
  }

  /** Dynamic time warping with a limited alignment band and a penalty for stretching. */
  static double distance(float[][] a, float[][] b) {
    int n = a.length, m = b.length;
    if (Math.max(m, n) > 1.7 * Math.min(m, n)) return 1;
    double[] prev = new double[m + 1], cur = new double[m + 1];
    Arrays.fill(prev, Double.POSITIVE_INFINITY);
    prev[0] = 0;
    for (int i = 1; i <= n; i++) {
      Arrays.fill(cur, Double.POSITIVE_INFINITY);
      for (int j = 1; j <= m; j++) {
        if (Math.abs((double) i / n - (double) j / m) > .22) continue;
        double dot = 0;
        for (int k = 0; k < BANDS; k++) dot += a[i - 1][k] * b[j - 1][k];
        cur[j] = 1 - dot + Math.min(prev[j - 1], Math.min(prev[j], cur[j - 1]) + .045);
      }
      double[] tmp = prev;
      prev = cur;
      cur = tmp;
    }
    return 2 * prev[m] / (n + m);
  }

  private final float[][][] examples = new float[3][][];
  private int count;
  private double threshold;

  int size() {
    return count;
  }

  boolean add(float[][] sample) {
    if (sample == null || sample.length < MIN || sample.length > MAX || count >= 3) return false;
    for (int i = 0; i < count; i++) if (distance(examples[i], sample) > .49) return false;
    examples[count++] = sample;
    if (count == 3) {
      double average =
          (distance(examples[0], examples[1])
                  + distance(examples[0], examples[2])
                  + distance(examples[1], examples[2]))
              / 3;
      threshold = Math.min(.38, Math.max(.245, average * 1.30 + .045));
    }
    return true;
  }

  boolean matches(float[][] f) {
    if (count != 3 || f == null) return false;
    int votes = 0;
    for (float[][] e : examples) if (distance(e, f) < threshold) votes++;
    return votes >= 2;
  }

  void save(DataOutput out) throws IOException {
    if (count != 3) throw new IOException();
    out.writeInt(0x4d494c31);
    for (float[][] e : examples) {
      out.writeInt(e.length);
      for (float[] frame : e) for (float v : frame) out.writeFloat(v);
    }
  }

  static WakeWord load(DataInput in) throws IOException {
    if (in.readInt() != 0x4d494c31) throw new IOException();
    WakeWord w = new WakeWord();
    for (int i = 0; i < 3; i++) {
      int n = in.readInt();
      if (n < MIN || n > MAX) throw new IOException();
      float[][] f = new float[n][BANDS];
      for (float[] frame : f)
        for (int k = 0; k < BANDS; k++) {
          float v = in.readFloat();
          if (!Float.isFinite(v) || Math.abs(v) > 1) throw new IOException();
          frame[k] = v;
        }
      if (!w.add(f)) throw new IOException();
    }
    return w;
  }
}
