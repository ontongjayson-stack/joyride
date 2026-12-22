package za.ontong.openride;

import java.util.*;

/** Local match-three analysis. Unknown, covered or ambiguous cells stay zero. */
final class Puzzle {
  static boolean gold(int pixel) {
    int r = pixel >> 16 & 255, g = pixel >> 8 & 255, b = pixel & 255;
    return r > 197 && g > 123 && g < 238 && b < 110 && r > g + 12;
  }

  /** Detect the gold frame, then select the square lattice with the most unambiguous centres. */
  static Grid detect(int w, int h, int[] pixels) {
    if (w >= h || w < 160 || w * h != pixels.length) return null;
    int top = -1, bottom = -1, left = -1, right = -1;
    int stride = Math.max(1, w / 260);
    for (int y = h / 5; y < h * .9; y++) {
      int count = 0;
      for (int x = 0; x < w; x += stride) if (gold(pixels[y * w + x])) count++;
      if (count * stride > w * .52) {
        if (top < 0) top = y;
        bottom = y;
      }
    }
    if (top < 0 || bottom - top < w * .43) return null;
    for (int x = 0; x < w; x++) {
      int count = 0;
      for (int y = top; y <= bottom; y += stride) if (gold(pixels[y * w + x])) count++;
      if (count * stride > (bottom - top) * .68) {
        if (left < 0) left = x;
        right = x;
      }
    }
    if (left < 0 || right - left < w * .53) return null;
    float inset = w * .008f;
    float dx = right - left - 2 * inset, dy = bottom - top - 2 * inset;
    Grid best = null;
    double bestScore = 0, nextScore = 0;
    for (int c = 5; c <= 12; c++) {
      int r = Math.round(dy * c / dx);
      if (r < 5 || r > 12 || Math.abs(dx / c - dy / r) > dx / c * .055) continue;
      Grid g = new Grid();
      g.rows = r;
      g.cols = c;
      g.left = (left + inset + dx / c / 2) / w;
      g.right = (right - inset - dx / c / 2) / w;
      g.top = (top + inset + dy / r / 2) / h;
      g.bottom = (bottom - inset - dy / r / 2) / h;
      Puzzle p = read(g, w, h, pixels);
      if (p == null || !p.plausible()) continue;
      double known = 0;
      for (int cell : p.cells) if (cell != 0) known++;
      double score = known / p.cells.length;
      if (score > bestScore) {
        nextScore = bestScore;
        bestScore = score;
        best = g;
      } else nextScore = Math.max(nextScore, score);
    }
    return bestScore >= .42 && bestScore - nextScore > .06 ? best : null;
  }

  /**
   * Hint-only fallback for a split nine-column board. Fit two 3x6 wings with a shared pitch and
   * check the missing cells below the centre gates. Never guess through the animated centre, or use
   * these partial observations for gestures.
   */
  static Frame wings(int w, int h, int[] pixels) {
    if (w < 160 || h < 1.9 * w || h > 2.5 * w || pixels.length != w * h) return null;
    float pitch = w / 9.16f;
    Frame best = null;
    int bestScore = 0;
    for (int offset = -5; offset <= 5; offset++) {
      Grid g = new Grid();
      g.cols = 9;
      g.rows = 7;
      g.left = .5f - 4 * pitch / w;
      g.right = 1 - g.left;
      g.bottom = 1 - (3.08f + offset * .05f) * pitch / h;
      g.top = g.bottom - 6 * pitch / h;
      Puzzle p = read(g, w, h, pixels);
      if (p == null) continue;
      int left = 0, right = 0, gaps = 0;
      for (int i = 0; i < p.cells.length; i++) {
        int x = i % 9, y = i / 9;
        if (y == 0 || x >= 3 && x <= 5) {
          if ((x == 3 || x == 5) && y >= 5 && p.cells[i] == 0) gaps++;
          p.cells[i] = 0;
        } else if (p.cells[i] != 0) {
          if (x < 3) left++;
          else right++;
        }
      }
      if (gaps != 4 || left < 12 || right < 12 || !p.plausible()) continue;
      int score = 10 * (left + right) - Math.abs(offset);
      if (score > bestScore) {
        best = new Frame(g, p);
        bestScore = score;
      }
    }
    return best;
  }

  static boolean sameLayout(Grid a, Grid b) {
    return a != null
        && b != null
        && a.rows == b.rows
        && a.cols == b.cols
        && Math.abs(a.left - b.left) < .009f
        && Math.abs(a.top - b.top) < .009f
        && Math.abs(a.right - b.right) < .009f
        && Math.abs(a.bottom - b.bottom) < .009f;
  }

  static final class Grid {
    int cols, rows;
    float left, right, top, bottom;

    float x(int col) {
      return left + (right - left) * col / (cols - 1);
    }

    float y(int row) {
      return top + (bottom - top) * row / (rows - 1);
    }

    boolean valid(int w, int h) {
      float dx = (right - left) * w / (cols - 1), dy = (bottom - top) * h / (rows - 1);
      return cols >= 5
          && cols <= 12
          && rows >= 5
          && rows <= 12
          && left >= .015f
          && right <= .985f
          && top >= .12f
          && bottom <= .91f
          && dx > w * .045f
          && dy > w * .045f
          && dx < w * .195f
          && Math.abs(dx - dy) < dx * .19f;
    }
  }

  record Frame(Grid grid, Puzzle board) {}

  /** Require two consecutive matching observations, then a changed board after a swipe. */
  static final class Tracker {
    enum State {
      WAIT,
      STABLE,
      STOP
    }

    private Frame last, stable;
    private int attempts;
    private boolean awaiting;
    Puzzle previous;

    void sent() {
      awaiting = true;
      last = null;
    }

    State accept(Frame frame) {
      if (++attempts > 12) return State.STOP;
      if (frame == null || frame.board == null || !frame.board.plausible()) {
        last = null;
        return State.WAIT;
      }
      if (stable != null && !sameLayout(frame.grid, stable.grid)) return State.STOP;
      Frame prior = last;
      last = frame;
      if (prior == null || !sameLayout(prior.grid, frame.grid) || !frame.board.same(prior.board))
        return State.WAIT;
      if (stable != null && stable.board.same(frame.board)) {
        if (awaiting) return State.STOP;
        attempts = 0;
        return State.WAIT;
      }
      previous = stable == null ? null : stable.board;
      if (awaiting && previous.differences(frame.board) < 2) return State.STOP;
      attempts = 0;
      awaiting = false;
      stable = frame;
      return State.STABLE;
    }
  }

  record Move(int a, int b, int cleared, int color, int[] hit) {}

  final int cols, rows;
  final int[] cells;

  Puzzle(int cols, int[] colors) {
    this.cols = cols;
    rows = colors.length / cols;
    cells = colors.clone();
  }

  static int color(int p) {
    int r = (p >> 16) & 255, g = (p >> 8) & 255, b = p & 255;
    int max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
    int delta = max - min;
    if (max < 112 || delta < 65 || delta * 100 < max * 46) return 0;
    float hue =
        max == r
            ? 60f * (g - b) / delta
            : max == g ? 120 + 60f * (b - r) / delta : 240 + 60f * (r - g) / delta;
    if (hue < 0) hue += 360;
    if (hue < 21 || hue > 338) return 1;
    if (hue >= 34 && hue < 71) return 2;
    if (hue >= 77 && hue < 162) return 3;
    if (hue >= 183 && hue < 231) return 4;

    return 0;
  }

  static Puzzle read(Grid g, int w, int h, int[] pixels) {
    if (!g.valid(w, h) || pixels.length != w * h) return null;
    int[] board = new int[g.cols * g.rows];
    float radius = (g.right - g.left) * w / (g.cols - 1) * .115f;
    for (int i = 0; i < board.length; i++) {
      int[] count = new int[6];
      for (int v = -2; v <= 2; v++)
        for (int u = -2; u <= 2; u++) {
          int x = Math.round(g.x(i % g.cols) * w + u * radius),
              y = Math.round(g.y(i / g.cols) * h + v * radius);
          if (x >= 0 && x < w && y >= 0 && y < h) count[color(pixels[y * w + x])]++;
        }
      for (int j = 1; j < 6; j++) if (count[j] >= 19) board[i] = j;
    }
    return new Puzzle(g.cols, board);
  }

  boolean same(Puzzle p) {
    return p != null && cols == p.cols && Arrays.equals(cells, p.cells);
  }

  int differences(Puzzle p) {
    if (p == null || p.cols != cols || p.rows != rows) return Integer.MAX_VALUE;
    int d = 0;
    for (int i = 0; i < cells.length; i++) if (cells[i] != p.cells[i]) d++;
    return d;
  }

  int tile(int x, int y) {
    return x < 0 || x >= cols || y < 0 || y >= rows ? 0 : cells[y * cols + x];
  }

  void mark(int i, BitSet hits) {
    int t = cells[i];
    if (t == 0) return;
    int x = i % cols, y = i / cols;
    for (int dir = 0; dir < 2; dir++) {
      int dx = dir, dy = 1 - dir;
      int lo = 0, hi = 0;
      while (tile(x + (lo - 1) * dx, y + (lo - 1) * dy) == t) lo--;
      while (tile(x + (hi + 1) * dx, y + (hi + 1) * dy) == t) hi++;
      if (hi - lo >= 2) for (int j = lo; j <= hi; j++) hits.set(i + j * (dx + cols * dy));
    }
    for (int dx = -1; dx <= 1; dx += 2)
      for (int dy = -1; dy <= 1; dy += 2) {
        if (tile(x + dx, y) == t && tile(x, y + dy) == t && tile(x + dx, y + dy) == t) {
          hits.set(i);
          hits.set(i + dx);
          hits.set(i + dy * cols);
          hits.set(i + dx + dy * cols);
        }
      }
  }

  boolean plausible() {
    int present = 0;
    BitSet colors = new BitSet(), hits = new BitSet();
    for (int i = 0; i < cells.length; i++)
      if (cells[i] != 0) {
        present++;
        colors.set(cells[i]);
        mark(i, hits);
      }
    // A live line or square generally means the board is moving or the grid is misaligned.
    return present >= Math.max(14, cells.length * .30)
        && colors.cardinality() >= 3
        && hits.isEmpty();
  }

  List<Move> moves() {
    List<Move> out = new ArrayList<>();
    if (!plausible()) return out;
    for (int i = 0; i < cells.length; i++) {
      if (i % cols + 1 < cols) swap(i, i + 1, out);
      if (i + cols < cells.length) swap(i, i + cols, out);
    }
    return out;
  }

  private void swap(int a, int b, List<Move> out) {
    int ca = cells[a], cb = cells[b];
    if (ca == 0 || cb == 0 || ca == cb) return;
    cells[a] = cb;
    cells[b] = ca;
    BitSet hits = new BitSet();
    mark(a, hits);
    mark(b, hits);
    if (!hits.isEmpty()) {
      int to = hits.get(b) ? b : a;
      out.add(
          new Move(to == a ? b : a, to, hits.cardinality(), cells[to], hits.stream().toArray()));
    }
    cells[a] = ca;
    cells[b] = cb;
  }

  /**
   * Infer a move only when the next stable board gives one strong explanation. Keep counts, never
   * frames, coordinates or a recording of the demonstration.
   */
  static final class Preferences {
    final int[] colors = new int[6];
    int count, lower, vertical;

    boolean observe(Puzzle before, Puzzle after) {
      if (before == null || after == null || !after.plausible()) return false;
      int changes = before.differences(after);
      if (changes < 3 || changes > before.cells.length * .62) return false;
      Move best = null;
      int top = -10000, second = -10000;
      for (Move m : before.moves()) {
        BitSet expected = new BitSet();
        int hits = 0;
        for (int h : m.hit()) {
          for (int i = h; i >= 0; i -= before.cols) expected.set(i);
          if (before.cells[h] != after.cells[h]) hits++;
        }
        expected.set(m.a);
        expected.set(m.b);
        if (hits < 3
            || before.cells[m.a] == after.cells[m.a] && before.cells[m.b] == after.cells[m.b])
          continue;
        int score = hits * 4;
        for (int i = 0; i < before.cells.length; i++) {
          if (before.cells[i] != after.cells[i]) score += expected.get(i) ? 2 : -4;
          else if (expected.get(i)) score--;
        }
        if (score > top) {
          second = top;
          top = score;
          best = m;
        } else second = Math.max(second, score);
      }
      if (best == null || top < 8 || top - second < 4) return false;
      count++;
      colors[best.color]++;
      if (best.b / before.cols >= before.rows / 2) lower++;
      if (Math.abs(best.a - best.b) == before.cols) vertical++;
      return true;
    }

    double score(Puzzle p, Move m) {
      double depth = (m.b / p.cols) / (double) (p.rows - 1);
      boolean vert = Math.abs(m.a - m.b) == p.cols;
      return m.cleared * 10
          + depth
          + (4.0 * colors[m.color]
                  + (vert ? vertical : count - vertical)
                  + (depth >= .5 ? lower : count - lower))
              / (count + 2);
    }

    Move choose(Puzzle p) {
      Move best = null;
      for (Move m : p.moves()) if (best == null || score(p, m) > score(p, best)) best = m;
      return best;
    }
  }
}
