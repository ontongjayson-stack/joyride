package za.ontong.openride;

import static za.ontong.openride.Ui.*;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.io.*;

public final class MainActivity extends Activity {
  static File model(Context c) {
    return new File(c.getNoBackupFilesDir(), "qwen.gguf");
  }

  private TextView status, info;
  private VoiceSetup voice;
  private EditText key;
  private Button start, enable;
  private RadioGroup modes;
  private static final int PICK = 52;

  @Override
  public void onCreate(Bundle state) {
    super.onCreate(state);
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
    ScrollView scroll = new ScrollView(this);
    scroll.setOnApplyWindowInsetsListener(
        (v, i) -> {
          android.graphics.Insets in =
              i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
          v.setPadding(in.left, in.top, in.right, in.bottom);
          return i;
        });
    LinearLayout body = box(this, INK, 20);
    scroll.addView(body);
    setContentView(scroll);
    ImageView mark = new ImageView(this);
    mark.setImageDrawable(getApplicationInfo().loadIcon(getPackageManager()));
    body.addView(mark, dp(this, 62), dp(this, 62));
    text(body, "Milo", 36, WHITE);
    text(
        body,
        "Ask once. Milo can open apps, search and scroll for you. You confirm before it sends.",
        16,
        MUTED);
    text(
        body,
        "Android controls can read app labels and interact with your screen. Only explicit game"
            + " commands sample the Royal Kingdom window. Keep Play Protect on. If installation or"
            + " access is blocked, stop here.",
        14,
        ORANGE);
    status = text(body, "", 14, MINT);
    enable =
        button(
            body,
            "Enable Android controls",
            false,
            () -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
    text(body, "Choose how to interpret commands", 18, WHITE);
    modes = new RadioGroup(this);
    body.addView(modes);
    for (String label :
        new String[] {
          "Quick commands  ·  offline", "Qwen 0.5B  ·  on this phone", "OpenRouter  ·  free models"
        }) {
      RadioButton r = new RadioButton(this);
      r.setId(View.generateViewId());
      r.setText(label);
      r.setTextSize(16);
      r.setMinHeight(dp(this, 48));
      r.setTextColor(WHITE);
      modes.addView(r);
    }
    if (!BuildConfig.HAS_QWEN) modes.getChildAt(1).setVisibility(View.GONE);
    LinearLayout local = box(this, PANEL, 14);
    body.addView(local);
    info = text(local, "", 15, MUTED);
    button(local, "1   Download Qwen · 429 MB", false, () -> browse(Engines.MODEL_URL));
    button(
        local,
        "2   Import downloaded GGUF",
        false,
        () ->
            startActivityForResult(
                new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("*/*"),
                PICK));
    button(
        local,
        "Remove local copy",
        false,
        () -> {
          if (model(this).delete())
            info.setText("Model removed. The original download is unchanged.");
        });
    LinearLayout cloud = box(this, PANEL, 14);
    body.addView(cloud);
    text(
        cloud,
        "Only the request and listed choices go to OpenRouter and its provider after you review"
            + " them. The key lasts for this session.",
        15,
        MUTED);
    key = input(cloud, "OpenRouter API key");
    key.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
    button(
        cloud, "Get an OpenRouter key", false, () -> browse("https://openrouter.ai/settings/keys"));
    modes.setOnCheckedChangeListener(
        (g, id) -> {
          int n = mode();
          local.setVisibility(n == 1 ? View.VISIBLE : View.GONE);
          cloud.setVisibility(n == 2 ? View.VISIBLE : View.GONE);
          if (n != 2) key.setText("");
        });
    modes.check(modes.getChildAt(0).getId());
    voice = new VoiceSetup(this, body);
    start =
        button(
            body,
            "Start Milo",
            true,
            () -> {
              Controls c = Controls.instance;
              if (c == null) {
                refresh();
                return;
              }
              if (c.running()) {
                c.stop();
                refresh();
                return;
              }
              String token = key.getText().toString().trim();
              if (mode() == 2 && !token.matches("sk-or-[a-zA-Z0-9_-]{12,}")) {
                key.setError("Enter a valid OpenRouter key");
                return;
              }
              if (mode() == 1 && model(this).length() != Engines.SIZE) {
                info.setText("Import Qwen before starting.");
                return;
              }
              if (!voice.canStart()) return;
              c.start(mode(), token);
              voice.start(c);
              key.setText("");
              refresh();
            });
    text(
        body,
        "Try “Open Spotify” or “WhatsApp Dad saying I’m on my way”. App lookup and WhatsApp tasks"
            + " stay on this device. Cancel before sending leaves a draft.",
        15,
        MUTED);
    text(
        body,
        "Royal Kingdom on Android 14+ • Say “Watch my screen”, “Suggest a move” or “Play the next"
            + " round”. Game commands analyse the game window on this phone. Play requires your"
            + " approval and can risk your account.",
        14,
        ORANGE);
    text(
        body,
        "Tap the floating Milo button in another app. Stop ends the session. Screen off or 10"
            + " minutes also ends it.",
        14,
        MUTED);
    text(body, "Widget and tile use your saved voice choice. Tap again to stop.", 14, MUTED);
    button(body, "Add Quick Settings tile", false, () -> Shortcuts.tile(this));
    button(body, "Add home screen widget", false, () -> Shortcuts.widget(this));
    button(
        body,
        "Credits and licences",
        false,
        () -> {
          try (InputStream in = getAssets().open("NOTICES.txt")) {
            new AlertDialog.Builder(this)
                .setTitle("Milo • 0.4.0")
                .setMessage(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8))
                .setPositiveButton("Close", null)
                .show();
          } catch (IOException ignored) {
            toast("Could not open notices");
          }
        });
  }

  void resumeVoiceStart() {
    start.post(
        () -> {
          if (!isDestroyed()
              && !isFinishing()
              && Controls.instance != null
              && !Controls.instance.running()) start.performClick();
        });
  }

  int mode() {
    return modes.indexOfChild(modes.findViewById(modes.getCheckedRadioButtonId()));
  }

  void browse(String url) {
    try {
      startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
    } catch (ActivityNotFoundException e) {
      toast("No web browser available");
    }
  }

  void toast(String s) {
    Toast.makeText(this, s, Toast.LENGTH_LONG).show();
  }

  @Override
  public void onRequestPermissionsResult(int code, String[] ps, int[] results) {
    super.onRequestPermissionsResult(code, ps, results);
    voice.granted(code);
  }

  @Override
  protected void onPause() {
    voice.pause();
    super.onPause();
  }

  @Override
  protected void onDestroy() {
    voice.destroy();
    super.onDestroy();
  }

  void refresh() {
    voice.refresh();
    Controls c = Controls.instance;
    boolean on = c != null && c.running();
    enable.setVisibility(c == null ? View.VISIBLE : View.GONE);
    start.setEnabled(c != null);
    start.setAlpha(c == null ? .45f : 1f);
    start.setText(on ? "Stop current session" : voice.startLabel());
    status.setText(
        c == null
            ? "Enable Milo in Accessibility to start."
            : on ? "Session active" : "Android controls ready");
  }

  @Override
  protected void onResume() {
    super.onResume();
    voice.sync();
    refresh();
    info.setText(
        model(this).length() == Engines.SIZE
            ? "Verified model ready."
            : "Use Wi-Fi. You need space for the download and a private copy.");
    status.postDelayed(
        () -> {
          if (!isDestroyed()) refresh();
        },
        650);
  }

  @Override
  protected void onActivityResult(int req, int result, Intent data) {
    super.onActivityResult(req, result, data);
    if (req != PICK || result != RESULT_OK || data == null || data.getData() == null) return;
    Uri uri = data.getData();
    info.post(() -> info.setText("Checking model size and checksum…"));
    Engines.WORK.execute(
        () -> {
          boolean ok = false;
          try (InputStream in = getContentResolver().openInputStream(uri)) {
            Engines.install(in, model(this));
            ok = true;
          } catch (Exception ignored) {
          }
          String message =
              ok
                  ? "Verified model ready."
                  : "Import failed. Use the linked Q4_0 file and check available storage.";
          runOnUiThread(
              () -> {
                if (!isDestroyed()) info.setText(message);
              });
        });
  }
}
