package za.ontong.openride;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;

final class Ui {
  static final int INK = 0xff0d191e,
      PANEL = 0xff172a30,
      MINT = 0xff82e4c8,
      WHITE = 0xfff0faf7,
      MUTED = 0xffb0c5c8,
      ORANGE = 0xffffb677;

  static int dp(Context c, int n) {
    return Math.round(c.getResources().getDisplayMetrics().density * n);
  }

  static GradientDrawable bg(Context c, int color, int radius) {
    GradientDrawable d = new GradientDrawable();
    d.setColor(color);
    d.setCornerRadius(dp(c, radius));
    return d;
  }

  static LinearLayout box(Context c, int color, int padding) {
    LinearLayout l = new LinearLayout(c);
    l.setOrientation(LinearLayout.VERTICAL);
    l.setBackground(bg(c, color, 22));
    int p = dp(c, padding);
    l.setPadding(p, p, p, p);
    return l;
  }

  static TextView text(LinearLayout l, String s, int size, int color) {
    TextView t = new TextView(l.getContext());
    t.setText(s);
    t.setTextColor(color);
    t.setTextSize(size);
    t.setLineSpacing(0, 1.14f);
    if (size >= 18 || color == MINT)
      t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    t.setPadding(0, dp(l.getContext(), 5), 0, dp(l.getContext(), 5));
    l.addView(t);
    return t;
  }

  static Button button(LinearLayout l, String s, boolean primary, Runnable run) {
    Context c = l.getContext();
    Button b = new Button(c);
    b.setText(s);
    b.setTextSize(16);
    b.setAllCaps(false);
    b.setTextColor(primary ? INK : WHITE);
    b.setBackground(bg(c, primary ? MINT : 0xff294047, 14));
    b.setMinHeight(dp(c, 48));
    b.setFilterTouchesWhenObscured(true);
    LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
    params.topMargin = dp(c, 7);
    b.setOnClickListener(v -> run.run());
    l.addView(b, params);
    return b;
  }

  static EditText input(LinearLayout l, String hint) {
    Context c = l.getContext();
    EditText e = new EditText(c);
    e.setTextColor(WHITE);
    e.setHintTextColor(MUTED);
    e.setHint(hint);
    e.setSingleLine();
    e.setSaveEnabled(false);
    e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
    e.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
    l.addView(e, new LinearLayout.LayoutParams(-1, -2));
    return e;
  }
}
