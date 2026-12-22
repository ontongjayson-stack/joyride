package za.ontong.openride;

import static org.junit.Assert.*;

import org.junit.Test;

public class DirectTest {
  @Test
  public void onlyExplicitGestures() {
    for (String v :
        new String[] {
          "swipe right", "swipe down", "drag music to games", "point to search", "highlight edit"
        }) assertTrue(Direct.handles(v));
    for (String v :
        new String[] {
          "do not swipe right", "swipe up and pay", "swipe", "drag music", "type backspace"
        }) assertFalse(Direct.handles(v));
  }

  @Test
  public void caretHandlesCodePoints() {
    String s = "A🌊B";
    assertEquals(1, Direct.next(s, 3, "cursor left"));
    assertEquals(3, Direct.next(s, 1, "cursor right"));
    assertEquals(1, Direct.next(s, 3, "backspace"));
    assertEquals(4, Direct.next(s, 1, "cursor end"));
    assertEquals(0, Direct.next(s, 3, "cursor start"));
  }

  @Test
  public void invalidCursorsFailClosed() {
    assertEquals(-1, Direct.next("A", -1, "cursor left"));
    assertEquals(-1, Direct.next("A", 2, "cursor right"));
    assertEquals(-1, Direct.next("A", 1, "cursor right"));
    assertEquals(-1, Direct.next("A", 0, "backspace"));
  }
}
