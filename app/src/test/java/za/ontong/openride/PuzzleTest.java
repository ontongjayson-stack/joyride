package za.ontong.openride;

import static org.junit.Assert.*;
import static za.ontong.openride.Puzzle.Tracker.State.*;

import java.util.Arrays;
import org.junit.Test;

public class PuzzleTest {
  final Puzzle a =
      new Puzzle(
          5, new int[] {2, 3, 4, 1, 4, 2, 4, 2, 2, 4, 3, 1, 1, 4, 3, 1, 3, 2, 2, 1, 4, 3, 3, 4, 4});
  final Puzzle b =
      new Puzzle(
          5, new int[] {2, 4, 1, 4, 4, 4, 3, 4, 1, 4, 3, 1, 1, 4, 3, 1, 3, 2, 2, 1, 4, 3, 3, 4, 4});
  final Puzzle.Tracker t = new Puzzle.Tracker();
  final Puzzle.Grid g = new Puzzle.Grid();
  final Puzzle.Frame initial = new Puzzle.Frame(g, a), changed = new Puzzle.Frame(g, b);

  @Test
  public void explicitCommands() {
    assertEquals(Round.Mode.WATCH, Round.command("Watch my screen."));
    assertEquals(Round.Mode.HINT, Round.command("Suggest a move"));
    assertEquals(Round.Mode.PLAY, Round.command("Please play the next round"));
    assertNull(Round.command("Don't play the next round"));
    assertNull(Round.command("Tell Dad to watch my screen"));
  }

  @Test
  public void detectsLatticeAndIgnoresHoles() {
    int w = 500, h = 1000;
    int[] pixels = new int[w * h],
        colors = {0xff563ba7, 0xffda211e, 0xfff9c929, 0xff16b922, 0xff086ae1};
    for (int y = 245; y <= 805; y++)
      for (int x = 45; x <= 455; x++)
        if (x < 50 || x > 450 || y < 250 || y > 800) pixels[y * w + x] = 0xfff9bd39;
    int[] expected = new int[88];
    for (int k = 0; k < 88; k++) {
      int x = 75 + k % 8 * 50, y = 275 + k / 8 * 50;
      expected[k] = k % 11 == 0 ? 0 : 1 + (k % 8 + k / 8 * 2) % 4;
      for (int j = y - 16; j <= y + 16; j++)
        Arrays.fill(pixels, j * w + x - 16, j * w + x + 17, colors[expected[k]]);
    }
    Puzzle.Grid grid = Puzzle.detect(w, h, pixels);
    assertNotNull(grid);
    assertEquals(8, grid.cols);
    assertEquals(11, grid.rows);
    assertArrayEquals(expected, Puzzle.read(grid, w, h, pixels).cells);
    Arrays.fill(pixels, 0);
    assertNull(Puzzle.detect(w, h, pixels));
  }

  @Test
  public void neverSwapsUnknownsOrDiagonals() {
    a.cells[1] = 0;
    int[] saved = a.cells.clone();
    assertFalse(a.moves().isEmpty());
    for (Puzzle.Move m : a.moves()) {
      assertTrue(a.cells[m.a()] > 0 && a.cells[m.b()] > 0);
      assertEquals(1, Math.abs(m.a() % 5 - m.b() % 5) + Math.abs(m.a() / 5 - m.b() / 5));
      assertTrue(m.cleared() >= 3);
    }
    assertArrayEquals(saved, a.cells);
  }

  @Test
  public void findsSquare() {
    Puzzle p =
        new Puzzle(
            5,
            new int[] {1, 1, 3, 2, 4, 1, 3, 1, 4, 2, 2, 4, 4, 1, 2, 3, 2, 4, 2, 3, 2, 1, 3, 4, 1});
    assertTrue(p.moves().stream().anyMatch(m -> m.a() == 7 && m.b() == 6 && m.cleared() == 4));
    p.cells[6] = 1;
    assertTrue(p.moves().isEmpty());
  }

  @Test
  public void aSwapCanMatchBothEnds() {
    Puzzle p =
        new Puzzle(
            5,
            new int[] {1, 1, 3, 2, 4, 1, 3, 1, 4, 2, 2, 4, 3, 1, 2, 3, 2, 4, 2, 3, 2, 1, 3, 4, 1});
    assertTrue(p.moves().stream().anyMatch(m -> m.a() == 6 && m.b() == 7 && m.cleared() == 7));
  }

  @Test
  public void splitBoardIgnoresTowerAndNeedsBothSides() {
    int w = 458, h = 1000;
    int[] pixels = new int[w * h], colors = {0xffda211e, 0xfff9c929, 0xff16b922, 0xff086ae1};
    for (int row = 0; row < 7; row++)
      for (int col = 0; col < 9; col++) {
        if (col >= 3 && col <= 5 && row >= 5) continue;
        int x = 29 + 50 * col, y = 546 + 50 * row;
        for (int j = y - 17; j <= y + 17; j++)
          Arrays.fill(pixels, j * w + x - 17, j * w + x + 17, colors[(col + row * 2) % 4]);
      }
    assertNull(Puzzle.detect(w, h, pixels));
    Puzzle.Frame sample = Puzzle.wings(w, h, pixels);
    assertNotNull(sample);
    for (int row = 0; row < 7; row++)
      for (int col = 0; col < 9; col++)
        assertEquals(
            row == 0 || col >= 3 && col <= 5 ? 0 : 1 + (col + row * 2) % 4,
            sample.board().tile(col, row));
    for (int y = 0; y < h; y++) Arrays.fill(pixels, y * w, y * w + 160, 0);
    assertNull(Puzzle.wings(w, h, pixels));
  }

  @Test
  public void observedSwapBreaksATie() {
    Puzzle.Preferences pref = new Puzzle.Preferences();
    assertFalse(pref.observe(null, a));
    assertFalse(pref.observe(a, a));
    assertEquals(10, pref.choose(a).a());
    assertTrue(pref.observe(a, b));
    assertEquals(1, pref.count);
    assertEquals(5, pref.choose(a).a());
  }

  @Test
  public void ignoresMotionAndRepeatedFrames() {
    assertEquals(WAIT, t.accept(initial));
    assertEquals(WAIT, t.accept(null));
    assertEquals(WAIT, t.accept(initial));
    assertEquals(STABLE, t.accept(initial));
    assertEquals(WAIT, t.accept(initial));
    assertEquals(WAIT, t.accept(changed));
    assertEquals(STABLE, t.accept(changed));
    assertSame(a, t.previous);
  }

  @Test
  public void staleBoardAfterSwipeStops() {
    t.accept(initial);
    t.accept(initial);
    t.sent();
    assertEquals(WAIT, t.accept(initial));
    assertEquals(STOP, t.accept(initial));
  }

  @Test
  public void layoutChangesStop() {
    t.accept(initial);
    t.accept(initial);
    t.sent();
    Puzzle.Grid other = new Puzzle.Grid();
    other.top += .08f;
    assertEquals(STOP, t.accept(new Puzzle.Frame(other, b)));
  }

  @Test
  public void unsupportedBoardTimesOut() {
    for (int i = 0; i < 12; i++) assertEquals(WAIT, t.accept(null));
    assertEquals(STOP, t.accept(null));
  }
}
