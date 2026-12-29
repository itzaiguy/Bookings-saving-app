package com.itzaiguy.palmstay;

import android.app.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.text.*;
import android.text.InputFilter;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
import android.widget.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.*;

abstract class Screen extends Activity {
  static final int INK = 0xff10151d,
      BLUE = 0xff116bde,
      MUTE = 0xff566477,
      WHITE = Color.WHITE,
      SOFT = 0xffeff3f8,
      RED = 0xffa22f27,
      FILL = -1,
      WRAP = -2;
  static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.UK);
  Typeface regular, bold;
  FrameLayout frame;
  ScrollView scroll;
  LinearLayout body;

  int dp(int n) {
    return Math.round(n * getResources().getDisplayMetrics().density);
  }

  boolean narrow() {
    return getResources().getConfiguration().screenWidthDp < 378;
  }

  abstract void back();

  @Override
  protected void onCreate(Bundle saved) {
    super.onCreate(saved);
    regular = Typeface.createFromAsset(getAssets(), "manrope500.ttf");
    bold = Typeface.createFromAsset(getAssets(), "manrope650.ttf");
    frame = new FrameLayout(this);
    frame.setBackground(
        new GradientDrawable(
            GradientDrawable.Orientation.TL_BR, new int[] {0xffdce9fb, 0xfff5f6f8, 0xffdfebfc}));
    if (Build.VERSION.SDK_INT >= 30) {
      getWindow().setDecorFitsSystemWindows(false);
      frame.setOnApplyWindowInsetsListener(
          (v, insets) -> {
            Insets i =
                insets.getInsets(
                    WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout()
                        | WindowInsets.Type.ime());
            v.setPadding(i.left, i.top, i.right, i.bottom);
            return WindowInsets.CONSUMED;
          });
    }
    if (Build.VERSION.SDK_INT >= 33)
      getOnBackInvokedDispatcher()
          .registerOnBackInvokedCallback(
              android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::back);
    scroll = new ScrollView(this);
    scroll.setVerticalScrollBarEnabled(false);
    scroll.setClipToPadding(false);
    body = column();
    pad(body, narrow() ? 10 : 14, 14);
    scroll.addView(body, new ScrollView.LayoutParams(FILL, WRAP));
    frame.addView(
        scroll,
        new FrameLayout.LayoutParams(
            Math.min(getResources().getDisplayMetrics().widthPixels, dp(630)),
            FILL,
            Gravity.CENTER_HORIZONTAL));
    setContentView(frame);
  }

  @Override
  public void onBackPressed() {
    back();
  }

  @Override
  public void onConfigurationChanged(android.content.res.Configuration c) {
    super.onConfigurationChanged(c);
    scroll.getLayoutParams().width =
        Math.min(getResources().getDisplayMetrics().widthPixels, dp(630));
    scroll.requestLayout();
  }

  GradientDrawable shape(int color, int radius) {
    GradientDrawable d = new GradientDrawable();
    d.setCornerRadius(dp(radius));
    d.setColor(color);
    return d;
  }

  void pad(View v, int x, int y) {
    v.setPadding(dp(x), dp(y), dp(x), dp(y));
  }

  void touch(View v, Runnable fn) {
    v.setOnClickListener(x -> attempt(fn));
    v.setForeground(new RippleDrawable(ColorStateList.valueOf(0x28116bde), null, shape(WHITE, 22)));
    v.setFocusable(true);
  }

  void attempt(Runnable fn) {
    try {
      fn.run();
    } catch (IllegalArgumentException | DateTimeException ex) {
      message(ex.getMessage());
    }
  }

  void message(String s) {
    Toast.makeText(this, s, Toast.LENGTH_LONG).show();
  }

  LinearLayout column() {
    LinearLayout v = new LinearLayout(this);
    v.setOrientation(LinearLayout.VERTICAL);
    return v;
  }

  LinearLayout row() {
    LinearLayout v = new LinearLayout(this);
    v.setGravity(Gravity.CENTER_VERTICAL);
    return v;
  }

  LinearLayout card(LinearLayout parent) {
    LinearLayout v = column();
    v.setBackground(shape(WHITE, 26));
    pad(v, narrow() ? 12 : 16, 16);
    add(parent, v, 14);
    return v;
  }

  void add(LinearLayout parent, View child, int top) {
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(FILL, WRAP);
    p.topMargin = dp(top);
    parent.addView(child, p);
  }

  void flex(LinearLayout parent, View child, int margin) {
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, WRAP, 1);
    p.leftMargin = dp(margin);
    parent.addView(child, p);
  }

  void fixed(LinearLayout parent, View child, int size, int margin) {
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(size), dp(size));
    p.leftMargin = dp(margin);
    parent.addView(child, p);
  }

  TextView text(String s, int size, int color, boolean strong) {
    TextView v = new TextView(this);
    v.setText(s);
    v.setTextColor(color);
    v.setTextSize(size);
    v.setIncludeFontPadding(false);
    v.setTypeface(strong ? bold : regular);
    v.setLetterSpacing(size > 19 ? -.045f : -.02f);
    v.setGravity(Gravity.CENTER_VERTICAL);
    return v;
  }

  TextView button(String name, boolean primary, Runnable fn) {
    TextView v = text(name, 14, primary ? WHITE : INK, true);
    v.setGravity(Gravity.CENTER);
    v.setMinHeight(dp(46));
    pad(v, 10, 9);
    v.setBackground(shape(primary ? BLUE : SOFT, 40));
    touch(v, fn);
    return v;
  }

  TextView link(String s, Runnable fn) {
    TextView t = text(s, 14, BLUE, true);
    t.setMinHeight(dp(40));
    pad(t, 5, 2);
    touch(t, fn);
    return t;
  }

  void title(LinearLayout parent, String name, View action) {
    LinearLayout line = row();
    flex(line, text(name, 23, INK, true), 0);
    if (action != null) line.addView(action);
    add(parent, line, 0);
  }

  void line(LinearLayout p, String key, String value) {
    LinearLayout l = row();
    flex(l, text(key, 14, MUTE, false), 0);
    TextView t = text(value, 14, INK, true);
    t.setGravity(Gravity.END);
    t.setMaxWidth(dp(narrow() ? 144 : 185));
    l.addView(t);
    add(p, l, 10);
  }

  LinearLayout segment(String[] names, int selected, int bg, IntConsumer change) {
    LinearLayout l = row();
    l.setBackground(shape(bg, 60));
    pad(l, 4, 4);
    for (int i = 0; i < names.length; i++) {
      int j = i;
      TextView t = button(names[i], i == selected, () -> change.accept(j));
      t.setSelected(i == selected);
      t.setMinHeight(dp(38));
      t.setTextSize(narrow() ? 12 : 13);
      pad(t, 2, 7);
      if (i != selected) t.setBackground(null);
      flex(l, t, 0);
    }
    return l;
  }

  EditText input(LinearLayout group, String name, String value, int kind, int length) {
    TextView label = text(name, 13, MUTE, false);
    add(group, label, 13);
    EditText f = new EditText(this);
    f.setId(View.generateViewId());
    label.setLabelFor(f.getId());
    f.setInputType(kind);
    f.setTextSize(16);
    f.setTypeface(regular);
    f.setTextColor(INK);
    f.setText(value);
    f.setFilters(new InputFilter[] {new InputFilter.LengthFilter(length)});
    f.setMinHeight(dp(45));
    f.setBackground(shape(SOFT, 15));
    pad(f, 12, 10);
    add(group, f, 5);
    return f;
  }

  String val(EditText f) {
    return f.getText().toString().trim();
  }

  int whole(EditText f) {
    try {
      return Integer.parseInt(val(f));
    } catch (Exception e) {
      throw new IllegalArgumentException("Enter a whole number.");
    }
  }

  void animateIn(View v) {
    v.setTranslationY(dp(6));
    v.setAlpha(.25f);
    v.animate()
        .alpha(1)
        .translationY(0)
        .setDuration(210)
        .setInterpolator(new DecelerateInterpolator())
        .start();
  }

  void confirm(String details, String accept, Runnable fn) {
    new AlertDialog.Builder(this)
        .setMessage(details)
        .setNegativeButton("Cancel", null)
        .setPositiveButton(accept, (d, i) -> attempt(fn))
        .show();
  }

  void options(String title, String[] names, IntConsumer change) {
    new AlertDialog.Builder(this)
        .setTitle(title)
        .setItems(names, (d, i) -> attempt(() -> change.accept(i)))
        .show();
  }

  class Sheet {
    Dialog dialog = new Dialog(Screen.this);
    LinearLayout panel = column();
    boolean dirty;

    Sheet(String label) {
      dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
      ScrollView sc = new ScrollView(Screen.this);
      sc.addView(panel);
      panel.setBackground(shape(WHITE, 28));
      pad(panel, 20, 18);
      dialog.setContentView(sc);
      dialog.setTitle(label);
      Window w = dialog.getWindow();
      w.setBackgroundDrawable(shape(WHITE, 28));
      w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
      w.setDimAmount(.42f);
      TextView close = button("×", false, this::cancel);
      close.setContentDescription("Close");
      close.setTextSize(20);
      close.setMinHeight(dp(38));
      close.setWidth(dp(38));
      pad(close, 0, 0);
      title(panel, label, close);
    }

    void cancel() {
      if (dirty) confirm("Discard unsaved changes?", "Discard", dialog::dismiss);
      else dialog.dismiss();
    }

    void markDirty() {
      dirty = true;
      dialog.setCanceledOnTouchOutside(false);
    }

    void watch(View v) {
      if (v instanceof EditText)
        ((EditText) v)
            .addTextChangedListener(
                new TextWatcher() {
                  public void afterTextChanged(Editable e) {
                    markDirty();
                  }

                  public void beforeTextChanged(CharSequence s, int a, int b, int c) {}

                  public void onTextChanged(CharSequence s, int a, int b, int c) {}
                });
      if (v instanceof ViewGroup)
        for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++)
          watch(((ViewGroup) v).getChildAt(i));
    }

    void show() {
      watch(panel);
      dialog.setOnKeyListener(
          (d, key, event) -> {
            if (key != KeyEvent.KEYCODE_BACK || !dirty) return false;
            if (event.getAction() == KeyEvent.ACTION_UP) cancel();
            return true;
          });
      dialog.show();
      if (Build.VERSION.SDK_INT >= 33)
        dialog
            .getOnBackInvokedDispatcher()
            .registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::cancel);
      dialog
          .getWindow()
          .setLayout(
              Math.min(dp(510), getResources().getDisplayMetrics().widthPixels - dp(24)), WRAP);
      animateIn(panel);
    }

    void action(String s, Runnable fn) {
      add(panel, button(s, true, fn), 18);
    }

    void close() {
      dialog.dismiss();
    }
  }
}
