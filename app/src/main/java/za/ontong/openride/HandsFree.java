package za.ontong.openride;

import android.content.*;
import android.content.pm.*;
import android.media.*;
import java.util.*;
import java.util.function.*;
import org.json.*;
import org.vosk.*;

/** Single worker. Keep the model warm, release the microphone between commands. */
final class HandsFree implements AutoCloseable {
  private final Model model;
  private final VoiceCommands commands;

  HandsFree(Context c) throws Exception {
    List<String> labels = new ArrayList<>();
    PackageManager pm = c.getPackageManager();
    Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
    for (ResolveInfo r :
        pm.queryIntentActivities(launcher, PackageManager.ResolveInfoFlags.of(0))) {
      if (r.activityInfo != null
          && r.activityInfo.enabled
          && r.activityInfo.exported
          && !c.getPackageName().equals(r.activityInfo.packageName))
        labels.add(r.loadLabel(pm).toString());
    }
    LibVosk.vosk_set_log_level(-1);
    commands = new VoiceCommands(labels);
    model = VoiceModel.open(c);
  }

  String listen(BooleanSupplier active, Consumer<String> status) throws Exception {
    try (Recognizer recognizer = new Recognizer(model, 16000, commands.grammar())) {
      if (!active.getAsBoolean()) return null;
      int channel = AudioFormat.CHANNEL_IN_MONO, format = AudioFormat.ENCODING_PCM_16BIT;
      int min = AudioRecord.getMinBufferSize(16000, channel, format);
      if (min <= 0) throw new IllegalStateException();
      AudioRecord mic =
          new AudioRecord(
              MediaRecorder.AudioSource.VOICE_RECOGNITION,
              16000,
              channel,
              format,
              Math.max(32000, min * 2));
      try {
        mic.startRecording();
        if (mic.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING)
          throw new IllegalStateException();
        byte[] pcm = new byte[3200];
        String previous = "";
        int silent = 0;
        while (active.getAsBoolean()) {
          int n = mic.read(pcm, 0, pcm.length, AudioRecord.READ_BLOCKING);
          if (n <= 0) throw new IllegalStateException();
          boolean zero = true;
          for (int i = 0; i < n; i++)
            if (pcm[i] != 0) {
              zero = false;
              break;
            }
          silent = zero ? silent + 1 : 0;
          AudioRecordingConfiguration state = mic.getActiveRecordingConfiguration();
          String next =
              state != null && state.isClientSilenced()
                  ? "Mic busy"
                  : silent >= 25 ? "No audio" : "Listening";
          if (!next.equals(previous)) {
            if (!previous.isEmpty()) recognizer.reset();
            previous = next;
            status.accept(next);
          }
          if (!next.equals("Listening")) continue;
          if (recognizer.acceptWaveForm(pcm, n)) {
            String result =
                commands.route(new JSONObject(recognizer.getResult()).optString("text"));
            if (result != null) return result;
          }
        }
        return null;
      } finally {
        mic.release();
      }
    }
  }

  public void close() {
    model.close();
  }
}
