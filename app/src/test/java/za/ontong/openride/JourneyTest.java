package za.ontong.openride;

import static org.junit.Assert.*;
import static za.ontong.openride.Navigator.Op.*;

import java.util.List;
import org.junit.Test;

public class JourneyTest {
  static final Apps.App WA = new Apps.App("com.whatsapp", "WhatsApp", "WhatsApp", "Home");
  static final Apps.App SP = new Apps.App("com.spotify.music", "Spotify", "Spotify", "Main");
  static final Apps.App OTHER = new Apps.App("demo", "Spotify Lite", "Spotify Lite", "Main");
  static final Goal TASK =
      Goal.parse("Open WhatsApp, go to Dad and send a message saying I’m on my way.");

  static Navigator nav() {
    return new Navigator(TASK, true, false);
  }

  static Navigator.Page results(String id, int count) {
    Navigator.Page page = new Navigator.Page();
    page.signature = id;
    page.list = true;
    page.next = true;
    page.previous = true;
    page.matches = count;
    return page;
  }

  static Navigator.Page chat(String person, String draft) {
    Navigator.Page p = new Navigator.Page();
    p.chat = p.composer = true;
    p.title = person;
    p.text = draft;
    p.send = !draft.isEmpty();
    return p;
  }

  @Test
  public void otherHomePageIsIrrelevant() {
    for (String name : List.of("Whats App", "WHATSAPP!", "What's app", "WhatsApp Messenger")) {
      Apps.Matches found = Apps.find(name, List.of(SP, WA, OTHER));
      assertTrue(found.exact);
      assertSame(WA, found.items.get(0));
    }
    assertSame(SP, Apps.find("spotify", List.of(OTHER, SP)).items.get(0));
  }

  @Test
  public void dontTrustAnImpersonator() {
    assertTrue(
        Apps.find("WhatsApp", List.of(new Apps.App("demo", "WhatsApp", "WhatsApp", "Home")))
            .items
            .isEmpty());
  }

  @Test
  public void uncertainNamesNeedPicker() {
    assertFalse(
        Apps.find("Spotify", List.of(SP, new Apps.App("second", "Spotify", "Second", "Main")))
            .exact);
    Apps.Matches fuzzy = Apps.find("Spotfy", List.of(SP));
    assertFalse(fuzzy.exact);
    assertEquals(1, fuzzy.items.size());
    assertTrue(Apps.find("missing app", List.of(SP)).items.isEmpty());
  }

  @Test
  public void voiceVariants() {
    for (String s :
        List.of(
            "Go into Spotify",
            "Open Spotify",
            "Can you open up Spotify",
            "Launch Spotify",
            "Take me to Spotify")) {
      Goal g = Goal.parse(s);
      assertTrue(g.launchOnly());
      assertEquals("Spotify", g.app);
    }
    for (String s :
        List.of(
            "WhatsApp Dad saying Hi",
            "Send a WhatsApp message to Dad saying Hi",
            "Send Dad a message on WhatsApp saying Hi",
            "Message Dad on WhatsApp saying Hi",
            "Please open WhatsApp and send a message to Dad saying Hi",
            "Open WhatsApp, go to Dad, and send him a message saying Hi",
            "Open WhatsApp and send Dad a message saying Hi",
            "Open WhatsApp go to Dad and send a message saying Hi")) {
      Goal g = Goal.parse(s);
      assertTrue(s, g.valid());
      assertEquals(s, "Dad", g.target);
      assertEquals(s, "Hi", g.body);
    }
    assertEquals("I’m on my way.", TASK.body);
    assertEquals("Dad", TASK.target);
  }

  @Test
  public void missingTextAsksOnlyForBody() {
    Goal g = Goal.parse("Open WhatsApp, go to Dad and send a message");
    assertTrue(g.message);
    assertTrue(g.body.isEmpty());
    assertEquals("Dad", g.target);
    Goal filled = g.withBody("See you later");
    assertTrue(filled.valid());
    assertEquals("Dad", filled.target);
    assertFalse(g.withBody("OTP 123456").valid());
  }

  @Test
  public void fullConversationNoBlindSend() {
    Navigator n = nav();
    Navigator.Page list = results("list", 0);
    list.search = true;
    assertEquals(SEARCH, n.next(list));
    Navigator.Page find = results("search", 0);
    find.input = true;
    assertEquals(QUERY, n.next(find));
    find.query = "Dad";
    assertEquals(WAIT, n.next(find));
    Navigator.Page hit = results("result", 1);
    assertEquals(WAIT, n.next(hit));
    assertEquals(OPEN, n.next(hit));
    Navigator.Page empty = chat("Dad", "");
    assertEquals(WAIT, n.next(empty));
    assertEquals(DRAFT, n.next(empty));
    Navigator.Page draft = chat("Dad", TASK.body);
    assertEquals(CONFIRM, n.next(draft));
    assertEquals(CONFIRM, n.next(draft));
    assertFalse(n.approve(chat("Daddy", TASK.body)));
    assertFalse(n.approve(chat("Dad", "other")));
    assertTrue(n.approve(draft));
    assertEquals(SEND, n.next(draft));
    assertFalse(n.approve(draft));
    assertEquals(STOP, n.next(draft));
  }

  @Test
  public void scrollToOffscreenResult() {
    Navigator n = nav();
    for (int i = 0; i < 3; i++) {
      Navigator.Page p = results("row" + i, 0);
      assertEquals(WAIT, n.next(p));
      assertEquals(NEXT, n.next(p));
    }
    Navigator.Page hit = results("finally", 1);
    assertEquals(WAIT, n.next(hit));
    assertEquals(OPEN, n.next(hit));
  }

  @Test
  public void noInfinitePaging() {
    Navigator n = new Navigator(Goal.parse("Open Reddit"), false, true);
    Navigator.Page p = results("same page", 0);
    assertEquals(WAIT, n.next(p));
    assertEquals(NEXT, n.next(p));
    assertEquals(WAIT, n.next(p));
    assertEquals(PREVIOUS, n.next(p));
    assertEquals(WAIT, n.next(p));
    assertEquals(STOP, n.next(p));
  }

  @Test
  public void staleDraftAndSwitch() {
    Navigator n = nav();
    assertEquals(STOP, n.next(chat("Dad", "something else")));
    n = nav();
    n.next(chat("Dad", ""));
    assertEquals(DRAFT, n.next(chat("Dad", "")));
    assertEquals(STOP, n.next(chat("Mum", TASK.body)));
  }

  @Test
  public void ambiguousNamesAndProtectedScreensStop() {
    assertEquals(STOP, nav().next(results("duplicates", 2)));
    Navigator.Page hidden = chat("Dad", "");
    hidden.unsafe = true;
    assertEquals(STOP, nav().next(hidden));
  }

  @Test
  public void wrongChatRecoversBeforeOpening() {
    Navigator n = nav();
    assertEquals(BACK, n.next(chat("Mum", "")));
    Navigator.Page list = results("list", 0);
    list.search = true;
    assertEquals(SEARCH, n.next(list));
  }

  @Test
  public void failedSearchFallsBackToScrollThenContacts() {
    Navigator n = nav();
    Navigator.Page p = results("still", 0);
    p.search = true;
    p.picker = true;
    assertEquals(SEARCH, n.next(p));
    n.unavailable(SEARCH);
    for (int i = 0; i < 3; i++) assertEquals(WAIT, n.next(p));
    assertEquals(NEXT, n.next(p));
    n.unavailable(NEXT);
    assertEquals(WAIT, n.next(p));
    assertEquals(PREVIOUS, n.next(p));
    n.unavailable(PREVIOUS);
    assertEquals(WAIT, n.next(p));
    assertEquals(PICKER, n.next(p));
  }

  @Test
  public void genericTargetGetsReviewed() {
    Goal goal = Goal.parse("Open Spotify and find Podcasts");
    assertEquals("Spotify", goal.app);
    assertEquals("Podcasts", goal.target);
    Navigator n = new Navigator(goal, false, false);
    Navigator.Page p = results("found", 1);
    assertEquals(WAIT, n.next(p));
    assertEquals(REVIEW, n.next(p));
  }

  @Test
  public void existingSearchRemainsUntouched() {
    Navigator n = nav();
    Navigator.Page p = results("old", 0);
    p.input = true;
    p.query = "Other person";
    assertEquals(BACK, n.next(p));
  }

  @Test
  public void delayedContactMustStabilize() {
    Navigator n = nav();
    assertEquals(WAIT, n.next(results("moving", 1)));
    assertEquals(WAIT, n.next(results("changed", 1)));
    assertEquals(STOP, n.next(results("changed", 2)));
  }
}
