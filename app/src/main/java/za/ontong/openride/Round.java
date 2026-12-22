package za.ontong.openride;

import static za.ontong.openride.Ui.*;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.*;
import android.hardware.HardwareBuffer;
import android.os.*;
import android.view.*;
import android.view.accessibility.*;
import android.widget.*;
import java.util.Locale;

/** One explicit command, bound to a single foreground game window. */
final class Round {
  enum Mode {
    WATCH,
    HINT,
    PLAY
  }

  static Mode command(String raw) {
    String s =
        raw.toLowerCase(Locale.ROOT)
            .trim()
            .replaceFirst("^please +", "")
            .replaceFirst("[.?!]+$", "");
    return switch (s) {
      case "watch my screen", "watch me play", "watch this round" -> Mode.WATCH;
      case "suggest a move", "show me a move", "what's my next move", "next move" -> Mode.HINT;
      case "play the next round", "play next round", "play this round" -> Mode.PLAY;
      default -> null;
    };
  }

  private final Controls c;
  private final int ticket;
  private final Handler main = new Handler(Looper.getMainLooper());
  private final Rect bounds = new Rect();
  private int window = -1, swipes;
  private Mode mode;
  private TextView status;
  private final Puzzle.Tracker tracker = new Puzzle.Tracker();

  Round(Controls c, int ticket, Mode mode) {
    this.c = c;
    this.ticket = ticket;
    this.mode = mode;
  }

  void cancel() {
    main.removeCallbacksAndMessages(null);
  }

  private boolean live() {
    return c.current(ticket) && c.round == this;
  }

  private void end(String reason) {
    if (live()) c.fail(reason);
  }

  private boolean focused() {
    if (!live()) return false;
    try {
      if (!Screen.unlocked(c)) return false;
      Rect display = c.getSystemService(WindowManager.class).getCurrentWindowMetrics().getBounds();
      java.util.List<AccessibilityWindowInfo> windows = c.getWindows();
      for (AccessibilityWindowInfo w : windows) {
        if (w.getDisplayId() != 0) continue;
        if (w.getType() == AccessibilityWindowInfo.TYPE_INPUT_METHOD) return false;
        if (!w.isFocused()) continue;
        if (w.getType() != AccessibilityWindowInfo.TYPE_APPLICATION || w.isInPictureInPictureMode())
          return false;
        AccessibilityNodeInfo root = w.getRoot();
        if (root == null
            || !"com.dreamgames.royalkingdom".contentEquals(String.valueOf(root.getPackageName())))
          return false;
        Rect r = new Rect();
        w.getBoundsInScreen(r);
        if (r.width() >= r.height()
            || r.width() != display.width()
            || r.height() < .87f * display.height()) return false;
        // Window capture excludes overlays. A higher floating window might intercept a swipe.
        if (mode == Mode.PLAY) {
          Rect playArea = new Rect(r);
          playArea.inset(0, r.height() / 10);
          for (AccessibilityWindowInfo other : windows) {
            if (other.getDisplayId() != 0 || other.getLayer() <= w.getLayer()) continue;
            Rect overlay = new Rect();
            other.getBoundsInScreen(overlay);
            if (other.getType() == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY) {
              AccessibilityNodeInfo node = other.getRoot();
              if (node != null
                  && c.getPackageName().contentEquals(String.valueOf(node.getPackageName())))
                continue;
            }
            if (Rect.intersects(playArea, overlay)) return false;
          }
        }
        if (window == -1) {
          window = w.getId();
          bounds.set(r);
        }
        return window == w.getId() && bounds.equals(r);
      }
    } catch (RuntimeException ignored) {
    }
    return false;
  }

  void start() {
    if (Build.VERSION.SDK_INT < 34) {
      end("Game window capture needs Android 14 or newer.");
      return;
    }
    if (!focused()) {
      end("Open a Royal Kingdom board in portrait first.");
      return;
    }
    if (mode == Mode.PLAY) {
      LinearLayout panel = c.panel();
      text(panel, "Play this board?", 20, WHITE);
      text(
          panel,
          "Dream Games prohibits bots. You could lose items or face a ban. Automatic moves may"
              + " waste turns.",
          15,
          ORANGE);
      text(
          panel,
          "Local window capture only. Up to 36 ordinary swaps. No level selection or booster"
              + " controls. Learned moves this session: "
              + c.preferences.count,
          14,
          WHITE);
      button(
          panel,
          "Suggest one move instead",
          true,
          () -> {
            mode = Mode.HINT;
            begin();
          });
      button(panel, "Accept risk and play this board", false, this::begin);
      c.finishPanel(panel, false);
      main.postDelayed(
          () -> {
            if (status == null) end("Play request expired.");
          },
          30000);
    } else begin();
  }

  private void begin() {
    c.remove();
    if (!focused()) {
      end("Game window changed.");
      return;
    }
    LinearLayout bar = box(c, PANEL, 6);
    bar.setOrientation(LinearLayout.HORIZONTAL);
    bar.setGravity(Gravity.CENTER_VERTICAL);
    status = text(bar, "Reading board locally…", 14, MINT);
    status.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
    Button stop = button(bar, mode == Mode.WATCH ? "Done" : "Stop", true, c::bubble);
    stop.setLayoutParams(new LinearLayout.LayoutParams(dp(c, 82), -2));
    c.show(bar, false, false);
    main.postDelayed(this::capture, 350);
    main.postDelayed(() -> end("Game command ended."), 240000);
  }

  private void capture() {
    if (!focused() || !status.isShown()) {
      end("Game window changed. Stopped.");
      return;
    }
    if (Build.VERSION.SDK_INT < 34) return;
    long started = SystemClock.elapsedRealtime();
    try {
      c.takeScreenshotOfWindow(
          window,
          Engines.WORK,
          new AccessibilityService.TakeScreenshotCallback() {
            public void onFailure(int code) {
              main.post(() -> end("Android could not capture the game window."));
            }

            public void onSuccess(AccessibilityService.ScreenshotResult shot) {
              try (HardwareBuffer buffer = shot.getHardwareBuffer()) {
                if (!c.current(ticket)) return;
                Bitmap raw = Bitmap.wrapHardwareBuffer(buffer, shot.getColorSpace());
                if (raw == null) throw new IllegalStateException();
                Puzzle.Frame frame;
                try {
                  frame = analyze(raw);
                } finally {
                  raw.recycle();
                }
                main.post(() -> sample(frame, started));
              } catch (RuntimeException | OutOfMemoryError error) {
                main.post(() -> end("Could not read this game window."));
              }
            }
          });
    } catch (RuntimeException e) {
      end("Window capture unavailable. Check Android controls.");
    }
  }

  private Puzzle.Frame analyze(Bitmap raw) {
    int w = raw.getWidth(), h = raw.getHeight();
    if (w != bounds.width() || h != bounds.height() || w * (long) h > 5000000)
      throw new IllegalStateException();
    int[] pixels = new int[w * h];
    Bitmap copy = raw.copy(Bitmap.Config.ARGB_8888, false);
    try {
      copy.getPixels(pixels, 0, w, 0, 0, w, h);
    } finally {
      copy.recycle();
    }
    Puzzle.Grid g = Puzzle.detect(w, h, pixels);
    if (g == null) return mode == Mode.PLAY ? null : Puzzle.wings(w, h, pixels);
    return new Puzzle.Frame(g, Puzzle.read(g, w, h, pixels));
  }

  private void sample(Puzzle.Frame frame, long started) {
    if (!focused() || !status.isShown()) {
      end("Game window changed. Stopped.");
      return;
    }
    if (SystemClock.elapsedRealtime() - started > 1400) {
      end("Game view too old. Stopped.");
      return;
    }
    Puzzle.Tracker.State state = tracker.accept(frame);
    switch (state) {
      case WAIT -> {
        main.postDelayed(this::capture, 550);
        return;
      }
      case STOP -> {
        end("Board changed, unclear or unresponsive. Stopped.");
        return;
      }
      case STABLE -> {}
    }
    Puzzle board = frame.board();
    if (mode == Mode.WATCH) {
      if (c.preferences.observe(tracker.previous, board))
        status.setText("Watching • " + c.preferences.count + " moves inferred");
      else if (tracker.previous == null) status.setText("Watching locally • play a move");
      main.postDelayed(this::capture, 550);
      return;
    }
    Puzzle.Move move = c.preferences.choose(board);
    if (move == null) {
      end("No clear ordinary swap. Take over.");
      return;
    }
    String from = "Row " + (move.a() / board.cols + 1) + ", column " + (move.a() % board.cols + 1);
    int d = move.b() - move.a();
    String direction = d == 1 ? "right" : d == -1 ? "left" : d > 0 ? "down" : "up";
    if (mode == Mode.HINT) {
      status.setText(from + " • swipe " + direction + " one space");
      main.postDelayed(c::bubble, 10000);
      return;
    }
    Puzzle.Grid grid = frame.grid();
    if (swipes >= 36) {
      end("Move limit reached.");
      return;
    }
    Path path = new Path();
    float x = bounds.left + grid.x(move.a() % board.cols) * bounds.width();
    float y = bounds.top + grid.y(move.a() / board.cols) * bounds.height();
    float x2 = bounds.left + grid.x(move.b() % board.cols) * bounds.width();
    float y2 = bounds.top + grid.y(move.b() / board.cols) * bounds.height();
    int[] position = new int[2];
    View bar = status.getRootView();
    bar.getLocationOnScreen(position);
    if (!focused()
        || Math.min(y, y2) <= position[1] + bar.getHeight()
        || Math.max(y, y2) > bounds.top + .89f * bounds.height()) {
      end("Move obstructed. Stopped.");
      return;
    }
    path.moveTo(x, y);
    path.lineTo(x2, y2);
    status.setText("Swap " + (++swipes) + " • " + direction);
    tracker.sent();
    try {
      GestureDescription gesture =
          new GestureDescription.Builder()
              .addStroke(new GestureDescription.StrokeDescription(path, 0, 185))
              .build();
      boolean queued =
          c.dispatchGesture(
              gesture,
              new AccessibilityService.GestureResultCallback() {
                @Override
                public void onCompleted(GestureDescription g) {
                  if (live()) main.postDelayed(Round.this::capture, 1000);
                }

                @Override
                public void onCancelled(GestureDescription g) {
                  end("Swipe cancelled.");
                }
              },
              main);
      if (!queued) end("Android declined the swipe.");
    } catch (RuntimeException e) {
      end("Swipe unavailable.");
    }
  }
}
