package com.itzaiguy.palmstay;

import static org.junit.Assert.*;

import android.app.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.time.Duration;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowDialog;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w390dp-h844dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class UiTest {
  MainActivity app;

  void waitForScreen() throws Exception {
    long end = System.nanoTime() + 20_000_000_000L;
    do {
      Thread.sleep(30);
      Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(400));
    } while (app.busy && System.nanoTime() < end);
    assertFalse(app.busy);
    assertNotNull(app.hotel);
  }

  static View find(View root, String label) {
    if (label.contentEquals(String.valueOf(root.getContentDescription()))
        || root instanceof TextView && ((TextView) root).getText().toString().equals(label))
      return root;
    if (root instanceof ViewGroup) {
      ViewGroup v = (ViewGroup) root;
      for (int i = 0; i < v.getChildCount(); i++) {
        View child = find(v.getChildAt(i), label);
        if (child != null) return child;
      }
    }
    return null;
  }

  EditText firstField(View root) {
    if (root instanceof EditText) return (EditText) root;
    if (root instanceof ViewGroup) {
      ViewGroup group = (ViewGroup) root;
      for (int i = 0; i < group.getChildCount(); i++) {
        EditText field = firstField(group.getChildAt(i));
        if (field != null) return field;
      }
    }
    return null;
  }

  void tap(View root, String label) throws Exception {
    View v = find(root, label);
    assertNotNull("Missing " + label, v);
    while (!v.isClickable() && v.getParent() instanceof View) v = (View) v.getParent();
    assertTrue(label, v.performClick());
    waitForScreen();
  }

  void capture(String name) throws Exception {
    int w = 390, h = 844;
    View root = app.frame;
    app.scroll.scrollTo(0, 0);
    root.measure(
        View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
        View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
    root.layout(0, 0, w, h);
    System.out.println(
        name + " screen: " + app.body.getMeasuredWidth() + "x" + app.body.getMeasuredHeight());
    Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
    root.draw(new Canvas(out));
    try (FileOutputStream file = new FileOutputStream("build/" + name + ".png")) {
      out.compress(Bitmap.CompressFormat.PNG, 100, file);
    }
  }

  @Test
  public void nativeBookingFlow() throws Exception {
    app = Robolectric.buildActivity(MainActivity.class).setup().get();
    waitForScreen();
    assertNotNull(find(app.frame, "LKR 19,000"));
    capture("calculator");
    tap(app.frame, "USD");
    View setup = ShadowDialog.getLatestDialog().getWindow().getDecorView();
    TextView label = (TextView) find(setup, "LKR for 1 USD");
    ((EditText) setup.findViewById(label.getLabelFor())).setText("300");
    tap(setup, "Convert LKR prices");
    assertNotNull(find(app.frame, "USD 63.33"));
    capture("usd");
    tap(app.frame, "Next room");
    tap(app.frame, "Extra bed");
    assertNotNull(find(app.frame, "USD 58.33"));
    tap(app.frame, "Create booking");
    View form = ShadowDialog.getLatestDialog().getWindow().getDecorView();
    ((EditText) form.findViewById(find(form, "Guest name").getLabelFor())).setText("Test guest");
    tap(form, "Confirm booking");
    assertEquals(5833, app.hotel.bookings.get(0).quote.total());
    ShadowDialog.getLatestDialog().dismiss();
    capture("bookings");
    tap(app.frame, "Rate chart");
    tap(app.frame, "USD");
    capture("rates");
    tap(app.frame, "Edit rates");
    View editor = ShadowDialog.getLatestDialog().getWindow().getDecorView();
    firstField(editor).setText("78.99");
    tap(editor, "Save USD rates");
    assertEquals(7899, app.hotel.settings.rates[1][0][0][0]);
    assertEquals(17000, app.hotel.settings.rates[0][0][0][0]);
    assertEquals(5833, app.hotel.bookings.get(0).quote.total());
    tap(app.frame, "Settings");
    capture("settings");
    assertEquals(1, app.store.load().bookings.get(0).stay.currency);
  }
}
