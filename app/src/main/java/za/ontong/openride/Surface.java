package za.ontong.openride;

import static android.view.accessibility.AccessibilityNodeInfo.*;

import android.graphics.Rect;
import android.os.Bundle;
import android.view.accessibility.*;
import java.util.*;

/** Read a fresh focused window. Match contact rows, never incoming chat text, as recipients. */
final class Surface {
  final Navigator.Page page = new Navigator.Page();
  final String pkg;
  final int window;
  final Goal goal;
  final boolean wa, icons;
  final List<AccessibilityNodeInfo> matches = new ArrayList<>();
  AccessibilityNodeInfo search, field, scroll, picker, composer, send;
  int visited, scrollScore;
  int fingerprint = 17;
  String matchKey = "";

  static String value(CharSequence v) {
    return v == null ? "" : v.toString();
  }

  static String id(AccessibilityNodeInfo n) {
    String name = value(n.getViewIdResourceName());
    return name.substring(name.lastIndexOf('/') + 1);
  }

  static String input(AccessibilityNodeInfo n) {
    return n.isShowingHintText() ? "" : value(n.getText());
  }

  static String key(AccessibilityNodeInfo n) {
    Rect b = new Rect();
    n.getBoundsInScreen(b);
    return n.getWindowId() + "|" + n.hashCode() + "|" + id(n) + "|" + b.flattenToString();
  }

  static String foreground(Controls c) {
    for (AccessibilityWindowInfo w : c.getWindows()) {
      if (w.getDisplayId() != 0 || !w.isFocused()) continue;
      if (w.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) return "";
      AccessibilityNodeInfo root = w.getRoot();
      return root == null ? "" : value(root.getPackageName());
    }
    return "";
  }

  static Surface read(Controls c, String pkg, Goal goal, boolean wa, boolean icons) {
    if (!Screen.unlocked(c)
        || pkg.isEmpty()
        || pkg.equals(c.getPackageName())
        || Screen.blocked(pkg)) return null;
    for (AccessibilityWindowInfo w : c.getWindows()) {
      if (w.getDisplayId() != 0 || !w.isFocused()) continue;
      if (w.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) return null;
      AccessibilityNodeInfo root = w.getRoot();
      if (root == null || !pkg.equals(value(root.getPackageName()))) return null;
      Surface s = new Surface(pkg, w.getId(), goal, wa, icons);
      AccessibilityNodeInfo focus = root.findFocus(FOCUS_INPUT);
      if (focus != null && (focus.isPassword() || Planner.sensitive(focus.getInputType())))
        return null;
      s.visit(root, null, 0);
      s.finish();
      return s;
    }
    return null;
  }

  Surface(String pkg, int window, Goal goal, boolean wa, boolean icons) {
    this.pkg = pkg;
    this.window = window;
    this.goal = goal;
    this.wa = wa;
    this.icons = icons;
  }

  void visit(AccessibilityNodeInfo n, AccessibilityNodeInfo parent, int depth) {
    if (++visited > 350 || depth > 26 || page.unsafe) return;
    if (n.isVisibleToUser() && (n.isPassword() || Planner.sensitive(n.getInputType()))) {
      page.unsafe = true;
      return;
    }
    boolean local = pkg.equals(value(n.getPackageName())) && n.getWindowId() == window;
    AccessibilityNodeInfo click =
        local && n.isVisibleToUser() && n.isEnabled() && n.isClickable() ? n : parent;
    if (local && n.isVisibleToUser() && n.isEnabled()) {
      String rid = id(n);
      String text = value(n.getText()),
          desc = value(n.getContentDescription()),
          hint = value(n.getHintText());
      String label = Planner.clean(text.isBlank() ? desc : text);
      String canonical = label.toLowerCase(Locale.ROOT);
      boolean searchLike =
          rid.matches(
                  "(?:menu_|action_|toolbar_|home_)?search(?:_bar|_button|_icon|_input|_src_text|_edit_text|_view|_box|_field)?")
              || canonical.matches(
                  "search|search chats|search contacts|search here|search[.…]+|ask meta ai or"
                      + " search")
              || hint.toLowerCase(Locale.ROOT).startsWith("search");
      if (n.isEditable()) {
        if (wa && rid.equals("entry")) {
          if (composer != null) page.unsafe = true;
          composer = n;
          page.text = input(n);
          page.chat = true;
        } else if (searchLike && !icons) {
          if (field != null) page.unsafe = true;
          field = n;
          page.query = input(n);
        }
      } else {
        fingerprint = 31 * fingerprint + Objects.hash(rid, label, n.hashCode());
        if (wa
            && rid.matches(
                "conversation_contact_name|conversation_title|conversation_header_title|conversation_contact|contact_name_header")
            && !text.isBlank()) {
          if (!page.title.isEmpty() && !page.title.equals(text.trim())) page.unsafe = true;
          page.title = text.trim();
        }
        if (wa
            && click != null
            && rid.equals("send")
            && (desc.isBlank() || desc.equalsIgnoreCase("Send"))) send = click;
        if (!icons
            && searchLike
            && click != null
            && search == null
            && (rid.contains("search") || desc.equalsIgnoreCase("Search") || n.isClickable()))
          search = click;
        if (wa
            && click != null
            && (rid.equals("fab") && canonical.equals("new chat")
                || desc.equalsIgnoreCase("New chat"))) picker = click;
        boolean contact =
            rid.matches(
                "conversations_row_contact_name|contactpicker_row_name|contact_picker_row_name|contact_row_name|conversation_row_contact_name|contact_name|chat_name|search_result_contact_name");
        boolean equals =
            icons
                ? Apps.key(label).equals(Apps.key(goal.app))
                : label.equalsIgnoreCase(goal.target);
        if (click != null && equals && (!wa || contact) && !matches.contains(click)) {
          matches.add(click);
          matchKey = key(click);
        }
      }
      if (n.isScrollable()) {
        int score = rid.matches(".*(?:list|recycler|contacts|results|workspace|pager).*") ? 3 : 1;
        if (icons && rid.contains("workspace")) score = 6;
        if (n.getClassName() != null && n.getClassName().toString().contains("RecyclerView"))
          score++;
        if (score > scrollScore) {
          scroll = n;
          scrollScore = score;
        }
      }
    }
    for (int i = 0; i < n.getChildCount() && i < 200 && visited < 350 && !page.unsafe; i++) {
      AccessibilityNodeInfo child = n.getChild(i);
      if (child != null) visit(child, click, depth + 1);
    }
  }

  void finish() {
    page.matches = matches.size();
    page.search = search != null;
    page.input = field != null;
    page.picker = picker != null;
    page.composer = composer != null;
    page.send = send != null;
    page.next = page.previous = page.list = scroll != null;
    page.signature = window + ":" + fingerprint + ":" + matchKey;
  }

  boolean valid(AccessibilityNodeInfo n) {
    return n != null
        && n.refresh()
        && n.getWindowId() == window
        && pkg.equals(value(n.getPackageName()))
        && n.isVisibleToUser()
        && n.isEnabled()
        && !n.isPassword()
        && !Planner.sensitive(n.getInputType());
  }

  boolean click(AccessibilityNodeInfo n) {
    return valid(n) && n.isClickable() && n.performAction(ACTION_CLICK);
  }

  boolean write(AccessibilityNodeInfo n, String target) {
    if (!valid(n) || !n.isEditable() || !input(n).isEmpty()) return false;
    Bundle b = new Bundle();
    b.putCharSequence(ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, target);
    return n.performAction(ACTION_SET_TEXT, b);
  }

  boolean move(boolean forward) {
    if (!valid(scroll)) return false;
    int standard = forward ? ACTION_SCROLL_FORWARD : ACTION_SCROLL_BACKWARD;
    AccessibilityAction physical =
        icons
            ? (forward
                ? AccessibilityAction.ACTION_PAGE_RIGHT
                : AccessibilityAction.ACTION_PAGE_LEFT)
            : (forward
                ? AccessibilityAction.ACTION_SCROLL_DOWN
                : AccessibilityAction.ACTION_SCROLL_UP);
    if (scroll.getActionList().contains(physical) && scroll.performAction(physical.getId()))
      return true;
    return scroll.performAction(standard);
  }
}
