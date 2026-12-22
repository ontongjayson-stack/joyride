package za.ontong.openride;

import static android.view.WindowManager.LayoutParams.*;
import static za.ontong.openride.Ui.*;

import android.accessibilityservice.AccessibilityService;
import android.content.*;
import android.graphics.PixelFormat;
import android.os.*;
import android.view.*;
import android.view.accessibility.AccessibilityEvent;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.nio.charset.StandardCharsets;
import java.util.List;

public final class Controls extends AccessibilityService {
  static Controls instance;
  Journey journey;
  Round round;
  Puzzle.Preferences preferences = new Puzzle.Preferences();
  private Goal pendingMessage;

  boolean current(int id) {
    return active && id == ticket;
  }

  void forgetTask() {
    pendingMessage = null;
    if (journey != null) journey.cancel();
    journey = null;
    if (round != null) round.cancel();
    round = null;
  }

  void startGoal(Goal task) {
    if (!task.valid()) {
      fail("Use a clear app, contact and non-sensitive message.");
      return;
    }
    if (task.message && task.body.isEmpty()) {
      pendingMessage = task;
      entry("");
      return;
    }
    forgetTask();
    int id = ++ticket;
    remove();
    journey = new Journey(this, task, id);
    Journey next = journey;
    main.postDelayed(
        () -> {
          if (current(id)) next.start();
        },
        320);
  }

  private final Handler main = new Handler(Looper.getMainLooper());
  private final BroadcastReceiver lock =
      new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
          stop();
        }
      };
  private View view;
  private WindowManager wm;
  private int mode;
  private volatile int ticket;
  private String token = "";
  private volatile boolean active;
  private boolean left;

  private String source() {
    return new String[] {"Quick commands", "Qwen • offline", "OpenRouter • free"}[mode];
  }

  @Override
  public void onServiceConnected() {
    instance = this;
    wm = getSystemService(WindowManager.class);
    registerReceiver(lock, new IntentFilter(Intent.ACTION_SCREEN_OFF), RECEIVER_NOT_EXPORTED);
  }

  @Override
  public void onAccessibilityEvent(AccessibilityEvent event) {
    /* Poll only during a user-requested task. */
  }

  @Override
  public void onInterrupt() {
    stop();
  }

  @Override
  public void onDestroy() {
    stop();
    if (instance == this) instance = null;
    try {
      unregisterReceiver(lock);
    } catch (IllegalArgumentException ignored) {
    }
    super.onDestroy();
  }

  boolean running() {
    return active;
  }

  void start(int mode, String token) {
    stop();
    this.mode = mode;
    this.token = token;
    active = true;
    bubble();
    main.postDelayed(this::stop, 600000);
  }

  void stop() {
    forgetTask();
    active = false;
    preferences = new Puzzle.Preferences();
    ticket++;
    token = "";
    main.removeCallbacksAndMessages(null);
    remove();
  }

  void remove() {
    if (view != null) {
      if (view.isAttachedToWindow()) {
        getSystemService(InputMethodManager.class)
            .hideSoftInputFromWindow(view.getWindowToken(), 0);
        wm.removeViewImmediate(view);
      }
      view = null;
    }
  }

  void show(View v, boolean focus, boolean small) {
    remove();
    if (!active) return;
    int flags = FLAG_SECURE | FLAG_NOT_TOUCH_MODAL | (focus ? 0 : FLAG_NOT_FOCUSABLE);
    int width =
        small
            ? dp(this, 86)
            : Math.min(
                dp(this, 365), wm.getCurrentWindowMetrics().getBounds().width() - dp(this, 24));
    WindowManager.LayoutParams p =
        new WindowManager.LayoutParams(
            width, WRAP_CONTENT, TYPE_ACCESSIBILITY_OVERLAY, flags, PixelFormat.TRANSLUCENT);
    p.gravity =
        small
            ? Gravity.CENTER_VERTICAL | (left ? Gravity.START : Gravity.END)
            : Gravity.TOP | Gravity.CENTER_HORIZONTAL;
    p.y = small ? 0 : dp(this, 24);
    p.x = small ? dp(this, 6) : 0;
    p.softInputMode = SOFT_INPUT_ADJUST_RESIZE;
    try {
      wm.addView(v, p);
      view = v;
    } catch (RuntimeException e) {
      stop();
      toast("Overlay unavailable. Check Android controls.");
    }
  }

  void toast(String s) {
    Toast.makeText(this, s, Toast.LENGTH_LONG).show();
  }

  void bubble() {
    forgetTask();
    ticket++;
    if (!active) return;
    LinearLayout b = box(this, INK, 4);
    Button ride = button(b, "Ride", true, () -> entry(""));
    ride.setOnLongClickListener(
        v -> {
          left = !left;
          bubble();
          return true;
        });
    show(b, false, true);
  }

  LinearLayout panel() {
    LinearLayout l = box(this, PANEL, 16);
    text(l, "OpenRide   /   " + source(), 15, MINT);
    return l;
  }

  void finishPanel(LinearLayout l, boolean edit) {
    button(l, "Cancel", false, this::bubble);
    button(l, "Stop session", false, this::stop);
    ScrollView scroll = new ScrollView(this);
    scroll.addView(l);
    show(scroll, edit, false);
  }

  void entry(String previous) {
    LinearLayout l = panel();
    boolean writing = pendingMessage != null;
    text(
        l,
        writing ? "What should I tell " + pendingMessage.target + "?" : "What should I do?",
        21,
        WHITE);
    EditText e = input(l, writing ? "Your message" : "Try “Open YouTube”");
    e.setText(previous);
    e.setFilters(
        new android.text.InputFilter[] {
          new android.text.InputFilter.LengthFilter(writing ? 400 : 480)
        });
    if (!writing)
      text(l, "App commands run as soon as you speak. You confirm before sending.", 14, MUTED);
    button(
        l,
        writing ? "Find chat and prepare draft" : "Run command",
        true,
        () -> {
          if (writing && pendingMessage != null) {
            String body = e.getText().toString().trim();
            if (!Goal.validBody(body)) {
              e.setError("Enter a non-sensitive message");
              return;
            }
            startGoal(pendingMessage.withBody(body));
          } else prepare(e.getText().toString());
        });
    button(
        l,
        "Speak on device",
        false,
        () -> {
          remove();
          int id = ++ticket;
          try {
            startActivity(
                new Intent(this, Dictation.class)
                    .putExtra("ticket", id)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_MULTIPLE_TASK));
          } catch (RuntimeException error) {
            fail("Voice unavailable. Type your command.");
          }
          main.postDelayed(
              () -> {
                if (active && ticket == id) fail("Voice timed out. Try typing.");
              },
              30000);
        });
    finishPanel(l, true);
  }

  void dictated(int id, String goal) {
    if (!active || ticket != id) return;
    ++ticket;
    if (goal == null) fail("Offline speech unavailable. Check your language pack or type instead.");
    else {
      // Allow the dictation activity to finish and restore the caller's window.
      int recorded = ticket;
      main.postDelayed(
          () -> {
            if (!current(recorded) || !Screen.unlocked(this)) return;
            if (pendingMessage != null) {
              if (Goal.validBody(goal)) startGoal(pendingMessage.withBody(goal.trim()));
              else entry("");
              return;
            }
            Goal action = goal.length() <= 480 ? Goal.parse(goal) : null;
            if (Round.command(goal) != null
                || action != null && action.valid() && !action.app.isEmpty()) prepare(goal);
            else entry(goal);
          },
          450);
    }
  }

  void fail(String reason) {
    toast(reason);
    bubble();
  }

  void prepare(String raw) {
    String goal = raw.trim().replaceFirst("(?i)^please\\s+", "");
    if (goal.length() > 480 || goal.matches("(?s).*[\\p{Cc}\\p{Cf}].*")) {
      fail("Use a shorter, single-line instruction.");
      return;
    }
    Round.Mode game = Round.command(goal);
    if (game != null) {
      forgetTask();
      int id = ++ticket;
      remove();
      Round next = new Round(this, id, game);
      round = next;
      main.postDelayed(
          () -> {
            if (current(id)) next.start();
          },
          450);
      return;
    }
    Goal route = Goal.parse(goal);
    if (route != null) {
      if (!route.app.isEmpty() || goal.matches("(?i)^(find|look for|search for) .*")) {
        startGoal(route);
        return;
      }
    }
    if (goal.isEmpty()
        || goal.length() > 160
        || !goal.equals(Planner.clean(goal))
        || Planner.RISK.matcher(goal).find()) {
      fail("Use a short, non-sensitive command.");
      return;
    }
    int id = ++ticket;
    remove();
    main.postDelayed(
        () -> {
          if (!active || id != ticket) return;
          Screen s;
          try {
            s = Screen.read(this, goal);
          } catch (RuntimeException ex) {
            s = null;
          }
          if (s == null) {
            fail("No available app. Open a regular app and try again.");
            return;
          }
          choose(s, id);
        },
        380);
  }

  void choose(Screen s, int id) {
    List<String> names = s.names();
    int i = Planner.exact(s.goal, names);
    if (i >= 0) {
      review(s, i);
      return;
    }
    if (i == -2) {
      fail("Multiple matching controls. Tap the one you want manually.");
      return;
    }
    Goal route = Goal.parse(s.goal);
    if (route != null && route.app.isEmpty()) {
      startGoal(route);
      return;
    }
    if (mode == 0
        || names.size() <= 2
        || Planner.normal(s.goal).matches("(type|open|launch|tap|click|scroll)\\b.*")) {
      fail("No exact match. Check the app name, visible label or empty field.");
      return;
    }
    String prompt = Planner.prompt(s.goal, names);
    if (mode == 1) {
      if (prompt.getBytes(StandardCharsets.UTF_8).length > 820) {
        fail("Too many labels. Use a quick command.");
        return;
      }
      infer(s, id, prompt);
    } else {
      LinearLayout l = panel();
      text(l, "Share these details?", 21, WHITE);
      text(
          l,
          "OpenRouter and its chosen provider will receive this text. Labels can contain private"
              + " information.",
          14,
          ORANGE);
      text(l, prompt, 15, WHITE);
      button(l, "Send to OpenRouter", true, () -> infer(s, id, prompt));
      finishPanel(l, false);
    }
  }

  void infer(Screen s, int id, String prompt) {
    if (!active || ticket != id) return;
    LinearLayout l = panel();
    text(l, "Choosing one action…", 19, WHITE);
    finishPanel(l, false);
    final int selected = mode;
    final String key = token;
    Engines.WORK.execute(
        () -> {
          if (!active || ticket != id) return;
          String result;
          try {
            result =
                selected == 1
                    ? Engines.local(MainActivity.model(this), prompt)
                    : Engines.cloud(key, prompt);
          } catch (Exception | LinkageError ex) {
            String detail = ex.getMessage();
            String why =
                selected == 1
                    ? "Local model failed. Check the import and free memory."
                    : detail != null && detail.startsWith("OpenRouter HTTP")
                        ? detail + ". Check key, limits or provider availability."
                        : "OpenRouter unavailable. Check the connection.";
            main.post(
                () -> {
                  if (active && ticket == id) fail(why);
                });
            return;
          }
          main.post(
              () -> {
                if (!active || ticket != id) return;
                int i = Planner.parse(result, s.names());
                if (i < 0) fail("No unique matching suggestion. Try an exact command.");
                else review(s, i);
              });
        });
  }

  void review(Screen s, int i) {
    LinearLayout l = panel();
    text(l, "Review this step", 19, WHITE);
    text(l, s.app, 14, MUTED);
    text(l, "You asked for “" + s.goal + "”", 15, MUTED);
    text(l, s.steps.get(i).name, 22, MINT);
    int id = ++ticket;
    button(
        l,
        "Run this step",
        true,
        () -> {
          if (!active || ticket != id) return;
          remove();
          boolean ran;
          try {
            ran = s.apply(i);
          } catch (RuntimeException ex) {
            ran = false;
          }
          if (!ran) toast("Screen changed or action unavailable. Try again.");
          bubble();
        });
    finishPanel(l, false);
    main.postDelayed(
        () -> {
          if (active && ticket == id) fail("Step expired. Try again.");
        },
        30000);
  }
}
