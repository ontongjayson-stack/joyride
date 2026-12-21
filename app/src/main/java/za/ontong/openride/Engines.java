package za.ontong.openride;

import dev.ffmpegkit.llama.LlamaJNI;
import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.concurrent.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

final class Engines {
  static final ExecutorService WORK = Executors.newSingleThreadExecutor();
  static final String MODEL_URL =
      "https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF/resolve/9217f5db79a29953eb74d5343926648285ec7e67/qwen2.5-0.5b-instruct-q4_0.gguf?download=true";
  static final String SHA = "7671c0c304e6ce5a7fc577bcb12aba01e2c155cc2efd29b2213c95b18edaf6ed";
  static final long SIZE = 428730208L;

  static void install(InputStream src, File dst) throws Exception {
    File tmp = new File(dst.getParentFile(), "import.part");
    MessageDigest digest = MessageDigest.getInstance("SHA-256");
    try {
      try (FileOutputStream out = new FileOutputStream(tmp)) {
        byte[] buf = new byte[65536];
        int n;
        long total = 0;
        while ((n = src.read(buf)) != -1) {
          total += n;
          if (total > SIZE) throw new IOException();
          out.write(buf, 0, n);
          digest.update(buf, 0, n);
        }
      }
      StringBuilder sum = new StringBuilder();
      for (byte b : digest.digest()) sum.append(String.format("%02x", b & 255));
      if (tmp.length() != SIZE || !sum.toString().equals(SHA) || !tmp.renameTo(dst))
        throw new IOException();
    } finally {
      tmp.delete();
    }
  }

  static String local(File file, String prompt) throws Exception {
    if (file.length() != SIZE) throw new IOException("Import the verified Qwen model first.");
    LlamaJNI jni = new LlamaJNI();
    long handle = jni.nativeLoadModel(file.getAbsolutePath(), 1024, 3, 0);
    if (handle == 0) throw new IOException("Could not load Qwen. Check free memory.");
    try {
      String result = jni.nativeComplete(handle, prompt, Planner.SYSTEM, 6, 0f, 1f, 1, 42);
      return new JSONObject(result).getString("text");
    } finally {
      jni.nativeReleaseModel(handle);
    }
  }

  static JSONObject request(String prompt) throws JSONException {
    JSONArray messages =
        new JSONArray()
            .put(new JSONObject().put("role", "system").put("content", Planner.SYSTEM))
            .put(new JSONObject().put("role", "user").put("content", prompt));
    return new JSONObject()
        .put("model", "openrouter/free")
        .put("messages", messages)
        .put("temperature", 0)
        .put("max_tokens", 128)
        .put("provider", new JSONObject().put("data_collection", "deny"));
  }

  static String extract(String raw) throws JSONException {
    return new JSONObject(raw)
        .getJSONArray("choices")
        .getJSONObject(0)
        .getJSONObject("message")
        .getString("content");
  }

  static String cloud(String key, String prompt) throws Exception {
    HttpsURLConnection c =
        (HttpsURLConnection)
            new URL("https://openrouter.ai/api/v1/chat/completions").openConnection();
    try {
      c.setConnectTimeout(10000);
      c.setReadTimeout(25000);
      c.setInstanceFollowRedirects(false);
      c.setRequestMethod("POST");
      c.setRequestProperty("Content-Type", "application/json");
      c.setRequestProperty("Authorization", "Bearer " + key);
      c.setDoOutput(true);
      try (OutputStream out = c.getOutputStream()) {
        out.write(request(prompt).toString().getBytes(StandardCharsets.UTF_8));
      }
      int code = c.getResponseCode();
      if (code != 200) throw new IOException("OpenRouter HTTP " + code);
      try (InputStream in = c.getInputStream()) {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) != -1) {
          if (body.size() + n > 65536) throw new IOException();
          body.write(buf, 0, n);
        }
        return extract(body.toString("UTF-8"));
      }
    } finally {
      c.disconnect();
    }
  }
}
