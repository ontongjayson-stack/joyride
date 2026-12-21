package dev.ffmpegkit.llama;

// Java bridge for the JNI ABI in llama-android 0.1.1. Use only from the inference worker.
public final class LlamaJNI {
  static {
    for (String name :
        new String[] {"c++_shared", "ggml-base", "ggml-cpu", "ggml", "llama", "llama_jni"})
      System.loadLibrary(name);
  }

  public native long nativeLoadModel(String path, int context, int threads, int gpuLayers);

  public native String nativeComplete(
      long model,
      String prompt,
      String system,
      int tokens,
      float temp,
      float topP,
      int topK,
      int seed);

  public native void nativeReleaseModel(long model);
}
