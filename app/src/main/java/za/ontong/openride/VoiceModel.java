package za.ontong.openride;

import android.content.Context;
import java.io.*;
import java.util.zip.*;
import org.vosk.Model;

/** Expand the pinned, APK-bundled Vosk graph once into private storage. */
final class VoiceModel {
  static synchronized Model open(Context c) throws IOException {
    File parent = c.getNoBackupFilesDir();
    String name = "vosk-model-small-en-us-0.15";
    File ready = new File(parent, name);
    if (!ready.isDirectory()) {
      File tmp = new File(parent, name + ".part");
      if (!tmp.isDirectory() && !tmp.mkdirs()) throw new IOException("No model storage");
      try (ZipInputStream in =
          new ZipInputStream(new BufferedInputStream(c.getAssets().open("milo-en.zip")))) {
        for (ZipEntry entry; (entry = in.getNextEntry()) != null; ) {
          if (entry.isDirectory()) continue;
          if (!entry.getName().startsWith(name + "/")) throw new IOException();
          File target = new File(tmp, entry.getName().substring(name.length() + 1));
          if (!target.getCanonicalPath().startsWith(tmp.getCanonicalPath() + File.separator))
            throw new IOException();
          File dir = target.getParentFile();
          if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException();
          try (OutputStream out = new BufferedOutputStream(new FileOutputStream(target))) {
            byte[] buf = new byte[32768];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
          }
        }
      }
      if (!new File(tmp, "am/final.mdl").isFile() || !tmp.renameTo(ready)) throw new IOException();
    }
    return new Model(ready.getPath());
  }
}
