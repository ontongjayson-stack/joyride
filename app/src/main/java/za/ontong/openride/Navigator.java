package za.ontong.openride;

import java.util.*;

/** One observation, at most one action. No AccessibilityNodeInfo survives a step. */
final class Navigator {
  enum Op {
    WAIT,
    SEARCH,
    QUERY,
    NEXT,
    PREVIOUS,
    BACK,
    PICKER,
    OPEN,
    REVIEW,
    DRAFT,
    CONFIRM,
    SEND,
    DONE,
    STOP
  }

  static class Page {
    int matches;
    String title = "", text = "", query = "", signature = "";
    boolean chat, search, input, next, previous, picker, send, composer, unsafe, list;
  }

  final Goal goal;
  final boolean whatsapp, icons;
  String reason = "";
  private boolean searchTried, entered, pickerTried, reversing, opened, wrote, approved, sent;
  private int observed, steps, idle, scrolls, backs, settled;
  private String lastMatch = "";
  private final Set<String> pages = new HashSet<>();

  Navigator(Goal goal, boolean whatsapp, boolean icons) {
    this.goal = goal;
    this.whatsapp = whatsapp;
    this.icons = icons;
  }

  private Op stop(String why) {
    reason = why;
    return Op.STOP;
  }

  private Op act(Op action) {
    if (++steps > 26) return stop("Reached the navigation limit.");
    idle = 0;
    settled = 0;
    lastMatch = "";
    return action;
  }

  private Op waitFor(int ticks, String why) {
    return ++idle <= ticks ? Op.WAIT : stop(why);
  }

  boolean sameChat(Page p) {
    return !p.unsafe && p.chat && p.composer && p.title.equalsIgnoreCase(goal.target);
  }

  boolean maySend(Page p) {
    return goal.message && wrote && sameChat(p) && p.text.equals(goal.body) && p.send;
  }

  boolean approve(Page p) {
    if (sent || approved || !maySend(p)) return false;
    approved = true;
    return true;
  }

  Op next(Page p) {
    if (sent) return stop("Already handed off to WhatsApp.");
    if (++observed > 80) return stop("Navigation timed out.");
    if (p.unsafe) return stop("A protected screen or field is open.");
    if (wrote) {
      if (!sameChat(p)) return stop("The chat changed. Nothing sent.");
      if (!p.text.isEmpty() && !p.text.equals(goal.body))
        return stop("Draft changed. Nothing sent.");
      if (!maySend(p)) return waitFor(6, "Check the draft in WhatsApp. Nothing sent.");
      if (!approved) return Op.CONFIRM;
      sent = true;
      return Op.SEND;
    }
    if (whatsapp && p.chat) {
      if (sameChat(p)) {
        if (!goal.message) return Op.DONE;
        if (goal.body.isBlank()) return stop("Message text is missing.");
        if (!p.text.isEmpty()) return stop("Existing draft preserved. Nothing sent.");
        if (++settled < 2) return Op.WAIT;
        wrote = true;
        return act(Op.DRAFT);
      }
      if (opened) return waitFor(3, "I could not verify the chat. Nothing sent.");
      if (p.title.isEmpty()) return waitFor(4, "I could not read the chat title.");
      if (++backs > 2) return stop("Could not return to Chats.");
      return act(Op.BACK);
    }
    if (opened) return waitFor(9, "The chat did not open. Nothing sent.");
    if (p.matches > 1) return stop("More than one exact match. Choose the correct one in the app.");
    if (p.matches == 1) {
      if (!lastMatch.equals(p.signature)) {
        lastMatch = p.signature;
        settled = 0;
      }
      if (++settled < 2) return Op.WAIT;
      if (!whatsapp) return Op.REVIEW;
      opened = true;
      return act(Op.OPEN);
    }
    settled = 0;
    if (!icons && p.input && !entered) {
      if (p.query.isEmpty()) {
        entered = true;
        pages.clear();
        return act(Op.QUERY);
      }
      if (p.query.equalsIgnoreCase(goal.target)) {
        entered = true;
        idle = 0;
      } else if (whatsapp && backs++ < 2) return act(Op.BACK);
      else return stop("There is already a different search here.");
    }
    if (!icons && !p.input && p.search && !searchTried && !entered) {
      searchTried = true;
      return act(Op.SEARCH);
    }
    // Allow screen transitions and delayed local search results to settle.
    if (++idle <= (entered && scrolls == 0 ? 5 : searchTried && scrolls == 0 ? 3 : 1))
      return Op.WAIT;
    if (scrolls < 16) {
      if (!reversing && p.next && pages.add("+" + p.signature)) {
        scrolls++;
        return act(Op.NEXT);
      }
      reversing = true;
      if (p.previous && pages.add("-" + p.signature)) {
        scrolls++;
        return act(Op.PREVIOUS);
      }
    }
    if (whatsapp && !pickerTried) {
      if (p.picker && !p.input) {
        pickerTried = true;
        entered = false;
        searchTried = false;
        scrolls = 0;
        reversing = false;
        pages.clear();
        return act(Op.PICKER);
      }
      if (p.input && backs++ < 3) {
        searchTried = true;
        entered = false;
        scrolls = 0;
        reversing = false;
        pages.clear();
        return act(Op.BACK);
      }
    }
    if (!p.list && idle <= 6) return Op.WAIT;
    return stop(
        icons
            ? "No matching launchable app or home icon found."
            : "No exact match after checking the available results.");
  }

  void unavailable(Op op) {
    if (op == Op.NEXT) reversing = true;
    if (op == Op.PREVIOUS) scrolls = 16;
  }
}
