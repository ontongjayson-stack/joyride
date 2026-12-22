package za.ontong.openride;

import android.content.Context;
import android.media.*;
import android.util.AtomicFile;
import java.io.*;
import java.util.function.BooleanSupplier;

final class VoiceInput {
  static AtomicFile file(Context c) {
    return new AtomicFile(new File(c.getNoBackupFilesDir(), "milo-voice.bin"));
  }

  static WakeWord load(Context c) throws IOException {
    try (DataInputStream stream =
        new DataInputStream(new BufferedInputStream(file(c).openRead()))) {
      return WakeWord.load(stream);
    }
  }

  static void save(Context c, WakeWord w) throws IOException {
    AtomicFile f = file(c);
    FileOutputStream stream = f.startWrite();
    try {
      DataOutputStream out = new DataOutputStream(new BufferedOutputStream(stream));
      w.save(out);
      out.flush();
      f.finishWrite(stream);
    } catch (IOException ex) {
      f.failWrite(stream);
      throw ex;
    }
  }

  /** One owner at a time. Release the microphone before a result reaches dictation. */
  static synchronized float[][] listen(BooleanSupplier live, int seconds, WakeWord model) {
    if (!live.getAsBoolean()) return null;
    int channel = AudioFormat.CHANNEL_IN_MONO, format = AudioFormat.ENCODING_PCM_16BIT;
    int min = AudioRecord.getMinBufferSize(16000, channel, format);
    if (min <= 0) throw new IllegalStateException();
    AudioRecord mic =
        new AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            16000,
            channel,
            format,
            Math.max(6400, min * 2));
    try {
      mic.startRecording();
      if (mic.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING)
        throw new IllegalStateException();
      WakeWord.Detector d = new WakeWord.Detector();
      short[] frame = new short[WakeWord.HOP];
      for (int i = 0; i < seconds * 50 && live.getAsBoolean(); i++) {
        int used = 0;
        while (used < frame.length) {
          int n = mic.read(frame, used, frame.length - used, AudioRecord.READ_BLOCKING);
          if (n <= 0) throw new IllegalStateException();
          used += n;
        }
        float[][] sample = d.accept(frame);
        if (sample != null && (model == null || model.matches(sample))) return sample;
      }
      return null;
    } finally {
      mic.release();
    }
  }
}
