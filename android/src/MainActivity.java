package com.itzaiguy.palmstay;

import static com.itzaiguy.palmstay.Hotel.*;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;

public final class MainActivity extends Screen {
  private static final ExecutorService DISK = Executors.newSingleThreadExecutor();
  Storage store;
  Window disabled;
  Hotel hotel;
  Stay stay;
  Booking editing;
  int page, chartCurrency, rateColumn = 1;
  boolean cover = true, busy;
  final Bitmap[] pictures = new Bitmap[4];
  static final int OPEN = 41, SAVE = 42;
  static final String[] TABS = {"Calculator", "Bookings", "Rate chart"};
  static final String[] IMAGES = {"superior.webp", "deluxe.webp", "super-deluxe.webp", "pool.webp"};
  static final int NUMBER = InputType.TYPE_CLASS_NUMBER, TEXT = InputType.TYPE_CLASS_TEXT;
  String search = "";
  int filter = -1;
  LocalDate filterDate;
  int shown = 25;

  @Override
  public void onCreate(Bundle saved) {
    super.onCreate(saved);
    store = new Storage(this);
    io(
        () -> {
          for (int i = 0; i < 4; i++) {
            BitmapFactory.Options opt = new BitmapFactory.Options();
            opt.inSampleSize = 2;
            try (InputStream in = getAssets().open(IMAGES[i])) {
              pictures[i] = BitmapFactory.decodeStream(in, null, opt);
            }
          }
          boolean first = !store.main.exists() && !getDatabasePath("palmstay-recovery.db").exists();
          Hotel loaded = store.load();
          if (first) store.save(loaded);
          return loaded;
        },
        value -> {
          init(value);
          if (store.recovered) message("Recovered bookings from the local copy.");
          if (store.warning != null) message(store.warning);
          if (new File(getApplicationInfo().dataDir, "app_webview").exists()
              && hotel.bookings.isEmpty()
              && !getPreferences(0).getBoolean("upgradeSeen", false)) {
            new AlertDialog.Builder(this)
                .setTitle("Bring over your bookings")
                .setMessage(
                    "Import the JSON backup you saved from version 1. The browser database is"
                        + " separate.")
                .setPositiveButton("Choose backup", (d, i) -> openFile())
                .setNegativeButton(
                    "Start fresh",
                    (d, i) -> getPreferences(0).edit().putBoolean("upgradeSeen", true).apply())
                .show();
          }
        });
  }

  void init(Hotel value) {
    hotel = value;
    editing = null;
    stay = new Stay(hotel.settings.currency);
    cover = true;
    chartCurrency = stay.currency;
    clearFilters();
    page = 0;
    render(true);
  }

  <T> void io(Callable<T> task, Consumer<T> done) {
    if (busy) return;
    busy = true;
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
    ProgressBar spin = new ProgressBar(this);
    frame.addView(spin, new FrameLayout.LayoutParams(dp(44), dp(44), Gravity.CENTER));
    DISK.execute(
        () -> {
          T result = null;
          Exception failure = null;
          try {
            result = task.call();
          } catch (Exception e) {
            failure = e;
          }
          final T value = result;
          final Exception error = failure;
          runOnUiThread(
              () -> {
                if (isDestroyed()) return;
                busy = false;
                if (disabled != null) {
                  disabled.clearFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
                  disabled = null;
                }
                frame.removeView(spin);
                getWindow().clearFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
                if (error == null) done.accept(value);
                else if (hotel == null) {
                  body.removeAllViews();
                  LinearLayout box = card(body);
                  add(box, text("Couldn’t open saved data", 21, INK, true), 0);
                  add(
                      box,
                      text(
                          "Your files have been kept. Try again or choose a backup.",
                          15,
                          MUTE,
                          false),
                      10);
                  add(box, button("Retry", false, this::recreate), 15);
                  add(box, button("Restore backup", true, this::openFile), 10);
                } else
                  message(
                      error instanceof IOException
                              && error.getMessage() != null
                              && error.getMessage().startsWith("Choose")
                          ? error.getMessage()
                          : "Could not complete the file operation. Check the file and available"
                                + " space.");
              });
        });
  }

  void commit(Hotel next, Sheet sheet, Runnable success) {
    if (busy) return;
    if (sheet != null) {
      disabled = sheet.dialog.getWindow();
      disabled.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
    }
    io(
        () -> {
          store.save(next);
          return next;
        },
        saved -> {
          if (sheet != null) sheet.close();
          hotel = saved;
          success.run();
          if (store.warning != null) message(store.warning);
        });
  }

  @Override
  void back() {
    if (busy) return;
    if (editing != null) go(1);
    else if (page != 0) go(0);
    else moveTaskToBack(true);
  }

  void go(int to) {
    if (editing != null && to != 0) {
      confirm(
          "Discard booking changes?",
          "Discard",
          () -> {
            reset();
            go(to);
          });
      return;
    }
    if (to == 2) chartCurrency = stay.currency;
    page = to;
    render(true);
  }

  void reset() {
    editing = null;
    stay = new Stay(hotel.settings.currency);
    cover = true;
  }

  void render(boolean top) {
    int offset = top ? 0 : scroll.getScrollY();
    body.removeAllViews();
    LinearLayout nav = row();
    flex(nav, segment(TABS, page, WHITE, this::go), 0);
    TextView gear = button("⚙", page == 3, () -> go(3));
    gear.setTextSize(23);
    gear.setTypeface(Typeface.DEFAULT);
    gear.setContentDescription("Settings");
    pad(gear, 0, 0);
    if (page != 3) gear.setBackground(shape(WHITE, 30));
    fixed(nav, gear, 46, 9);
    add(body, nav, 0);
    if (page == 0) calculator();
    else if (page == 1) bookings();
    else if (page == 2) rates();
    else settings();
    scroll.requestLayout();
    scroll.post(() -> scroll.scrollTo(0, offset));
    if (top) animateIn(body);
  }

  void chooseRoom(int room) {
    int before = cover ? 3 : stay.room;
    stay.room = (room + 3) % 3;
    cover = false;
    render(false);
    if (before != stay.room) {
      ImageView current = (ImageView) ((FrameLayout) body.getChildAt(1)).getChildAt(0);
      TransitionDrawable fade =
          new TransitionDrawable(
              new Drawable[] {
                new BitmapDrawable(getResources(), pictures[before]),
                new BitmapDrawable(getResources(), pictures[stay.room])
              });
      current.setImageDrawable(fade);
      fade.startTransition(270);
    }
  }

  FrameLayout roundedFrame(int radius) {
    return new FrameLayout(this) {
      final Path path = new Path();

      @Override
      protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        path.reset();
        path.addRoundRect(0, 0, w, h, dp(radius), dp(radius), Path.Direction.CW);
      }

      @Override
      protected void dispatchDraw(Canvas c) {
        int state = c.save();
        c.clipPath(path);
        super.dispatchDraw(c);
        c.restoreToCount(state);
      }
    };
  }

  void photo() {
    FrameLayout hero = roundedFrame(26);
    hero.setBackground(shape(SOFT, 26));
    hero.setClipToOutline(true);
    int height =
        Math.min(
            288, Math.max(197, (int) (getResources().getConfiguration().screenHeightDp * .305)));
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(FILL, dp(height));
    lp.topMargin = dp(14);
    body.addView(hero, lp);
    ImageView image = new ImageView(this);
    image.setScaleType(ImageView.ScaleType.CENTER_CROP);
    image.setImageBitmap(pictures[cover ? 3 : stay.room]);
    hero.addView(image, new FrameLayout.LayoutParams(FILL, FILL));
    image.setOnTouchListener(
        new View.OnTouchListener() {
          float x, y;

          public boolean onTouch(View v, MotionEvent e) {
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
              x = e.getX();
              y = e.getY();
            }
            if (e.getAction() == MotionEvent.ACTION_UP) {
              float dx = e.getX() - x;
              if (Math.abs(dx) > dp(48) && Math.abs(dx) > Math.abs(e.getY() - y))
                chooseRoom(stay.room + (dx < 0 ? 1 : -1));
            }
            return true;
          }
        });
    LinearLayout line = row();
    pad(line, 12, 12);
    int left = hotel.available(stay.room, stay, editing);
    TextView available =
        text(
            left == 0 ? "Sold out" : left + (left == 1 ? " room" : " rooms") + " available",
            12,
            INK,
            false);
    available.setBackground(shape(0xf5ffffff, 25));
    pad(available, 12, 9);
    line.addView(available);
    flex(line, new Space(this), 0);
    for (int dir : new int[] {-1, 1}) {
      TextView arrow = button(dir < 0 ? "‹" : "›", false, () -> chooseRoom(stay.room + dir));
      pad(arrow, 0, 0);
      arrow.setTextSize(25);
      arrow.setBackground(shape(0xf5ffffff, 26));
      arrow.setContentDescription(dir < 0 ? "Previous room" : "Next room");
      fixed(line, arrow, 38, 7);
    }
    hero.addView(line, new FrameLayout.LayoutParams(FILL, WRAP, Gravity.TOP));
    LinearLayout info = row();
    pad(info, 12, 12);
    info.setBackground(shape(0xc91b394e, 21));
    LinearLayout name = column();
    flex(info, name, 0);
    add(name, text(ROOMS[stay.room], narrow() ? 19 : 23, WHITE, true), 0);
    Quote q = preview(stay.plan);
    add(
        name,
        text(q == null ? "—" : money(q.room, stay.currency) + " / night", 12, WHITE, false),
        3);
    for (int i = 0; i < 3; i++) {
      final int r = i;
      FrameLayout outline = roundedFrame(14);
      pad(outline, 2, 2);
      outline.setBackground(shape(i == stay.room ? WHITE : 0, 14));
      ImageView pic = new ImageView(this);
      pic.setScaleType(ImageView.ScaleType.CENTER_CROP);
      pic.setImageBitmap(pictures[r]);
      pic.setBackground(shape(SOFT, 12));
      pic.setClipToOutline(true);
      FrameLayout thumb = roundedFrame(12);
      thumb.addView(pic, new FrameLayout.LayoutParams(FILL, FILL));
      outline.addView(thumb, new FrameLayout.LayoutParams(FILL, FILL));
      outline.setContentDescription(ROOMS[r]);
      outline.setSelected(r == stay.room);
      touch(outline, () -> chooseRoom(r));
      fixed(info, outline, narrow() ? 36 : 46, 4);
    }
    FrameLayout.LayoutParams bottom = new FrameLayout.LayoutParams(FILL, WRAP, Gravity.BOTTOM);
    bottom.setMargins(dp(11), 0, dp(11), dp(11));
    hero.addView(info, bottom);
  }

  Quote quote(Stay s) {
    return editing != null && editing.stay.same(s) ? editing.quote : price(hotel.settings, s);
  }

  Quote preview(int plan) {
    Stay s = stay.copy();
    s.plan = plan;
    s.ages.removeIf(i -> i < 0);
    try {
      return quote(s);
    } catch (IllegalArgumentException e) {
      return null;
    }
  }

  void date(LocalDate chosen, LocalDate min, LocalDate max, Consumer<LocalDate> set) {
    DatePickerDialog d =
        new DatePickerDialog(
            this,
            (picker, y, m, day) -> attempt(() -> set.accept(LocalDate.of(y, m + 1, day))),
            chosen.getYear(),
            chosen.getMonthValue() - 1,
            chosen.getDayOfMonth());
    if (min != null)
      d.getDatePicker()
          .setMinDate(min.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli());
    if (max != null)
      d.getDatePicker()
          .setMaxDate(max.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli());
    d.show();
  }

  LinearLayout dateField(boolean start) {
    LinearLayout box = column();
    box.setBackground(shape(SOFT, 18));
    pad(box, 12, 12);
    add(box, text(start ? "Check-in" : "Check-out", 12, MUTE, false), 0);
    add(box, text(DATE.format(start ? stay.in : stay.out), narrow() ? 14 : 16, INK, true), 4);
    touch(
        box,
        () -> {
          LocalDate min = LocalDate.now();
          if (editing != null && editing.stay.in.isBefore(min)) min = editing.stay.in;
          date(
              start ? stay.in : stay.out,
              start ? min : stay.in.plusDays(1),
              start ? LocalDate.of(9998, 12, 31) : stay.in.plusDays(365),
              d -> {
                if (start) {
                  stay.in = d;
                  if (!d.isBefore(stay.out) || stay.out.isAfter(d.plusDays(365)))
                    stay.out = d.plusDays(1);
                } else stay.out = d;
                render(false);
              });
        });
    return box;
  }

  LinearLayout step(boolean adult) {
    String label = adult ? "Adults" : "Children";
    int value = adult ? stay.adults : stay.ages.size();
    LinearLayout line = row();
    line.setBackground(shape(SOFT, 18));
    pad(line, narrow() ? 5 : 8, 10);
    flex(line, text(label, narrow() ? 12 : 13, INK, false), 0);
    for (int dir : new int[] {-1, 1}) {
      TextView b =
          button(
              dir < 0 ? "−" : "+",
              false,
              () -> {
                if (adult) stay.adults += dir;
                else if (dir == 1) stay.ages.add(-1);
                else stay.ages.remove(stay.ages.size() - 1);
                render(false);
              });
      b.setContentDescription((dir > 0 ? "Increase " : "Decrease ") + label);
      b.setTextSize(18);
      pad(b, 0, 0);
      b.setBackground(shape(WHITE, 22));
      b.setEnabled(dir == 1 ? value < 3 : value > (adult ? 1 : 0));
      if (!b.isEnabled()) b.setAlpha(.38f);
      fixed(line, b, narrow() ? 26 : 31, 0);
      if (dir < 0) {
        TextView count = text("" + value, 14, INK, true);
        count.setGravity(Gravity.CENTER);
        fixed(line, count, narrow() ? 18 : 23, 0);
      }
    }
    return line;
  }

  private String lastTotal;

  void calculator() {
    photo();
    LinearLayout panel = card(body);
    LinearLayout heading = row();
    LinearLayout picker = segment(CURRENCY, stay.currency, SOFT, c -> currency(c, false));
    heading.addView(picker, new LinearLayout.LayoutParams(dp(148), WRAP));
    flex(heading, new Space(this), 0);
    heading.addView(
        link(
            editing == null ? "Reset" : "Cancel edit",
            () -> {
              if (editing != null) go(1);
              else {
                reset();
                render(true);
              }
            }));
    add(panel, heading, 0);
    LinearLayout dates = row();
    flex(dates, dateField(true), 0);
    flex(dates, dateField(false), 8);
    add(panel, dates, 13);
    LinearLayout guests = row();
    flex(guests, step(true), 0);
    flex(guests, step(false), 8);
    add(panel, guests, 12);
    if (!stay.ages.isEmpty()) {
      LinearLayout ages = row();
      add(panel, ages, 10);
      String[] names = new String[18];
      for (int j = 0; j < 18; j++)
        names[j] =
            j
                + (j < hotel.settings.freeUnder
                    ? " · Free"
                    : j >= hotel.settings.adultFrom ? " · Adult" : "");
      for (int i = 0; i < stay.ages.size(); i++) {
        int n = i, age = stay.ages.get(i);
        String label = "Child " + (i + 1) + " age";
        TextView field =
            button(
                age == -1 ? label : "Age " + age,
                false,
                () ->
                    options(
                        label,
                        names,
                        a -> {
                          stay.ages.set(n, a);
                          render(false);
                        }));
        field.setTextSize(12);
        field.setContentDescription(label);
        flex(ages, field, i > 0 ? 6 : 0);
      }
    }
    LinearLayout l = row();
    flex(l, text("Meal plan", 16, INK, true), 0);
    l.addView(text(CURRENCY[stay.currency] + " / night", 12, MUTE, false));
    add(panel, l, 16);
    String[] values = new String[3];
    for (int i = 0; i < 3; i++) {
      Quote q = preview(i);
      values[i] = MEALS[i] + "\n" + (q == null ? "—" : num(q.room, stay.currency));
    }
    add(
        panel,
        segment(
            values,
            stay.plan,
            SOFT,
            i -> {
              stay.plan = i;
              render(false);
            }),
        9);
    LinearLayout extra = row();
    extra.setBackground(shape(SOFT, 18));
    pad(extra, 12, 9);
    extra.addView(text("Extra bed", 14, INK, false));
    long bed =
        editing != null && editing.stay.same(stay) && stay.bed
            ? editing.quote.bed
            : hotel.settings.rates[stay.currency][stay.room][stay.plan][4];
    flex(extra, text("+ " + money(bed, stay.currency) + " / night", 12, MUTE, false), 8);
    Switch toggle = new Switch(this);
    toggle.setChecked(stay.bed);
    toggle.setContentDescription("Extra bed");
    toggle.setMinHeight(dp(34));
    toggle.setOnCheckedChangeListener(
        (v, checked) -> {
          stay.bed = checked;
          v.post(
              () -> {
                if (v.isAttachedToWindow() && !busy) render(false);
              });
        });
    extra.addView(toggle);
    touch(extra, toggle::toggle);
    add(panel, extra, 12);
    Quote q = null;
    String issue = "";
    try {
      q = quote(stay);
      if (hotel.available(stay.room, stay, editing) == 0)
        issue = "No rooms available for these dates.";
    } catch (IllegalArgumentException e) {
      issue = e.getMessage();
    }
    if (!issue.isEmpty()) add(panel, text(issue, 13, RED, false), 10);
    if (editing != null)
      add(
          panel,
          text(
              editing.stay.same(stay) ? "Original booking price" : "Current rates applied",
              13,
              MUTE,
              false),
          10);
    LinearLayout checkout = row(), tot = column();
    int n = stay.nights();
    add(tot, text("Total for " + n + (n == 1 ? " night" : " nights") + "  ⌃", 12, MUTE, false), 0);
    TextView amount =
        text(q == null ? "—" : money(q.total(), stay.currency), narrow() ? 17 : 21, INK, true);
    amount.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
    add(tot, amount, 3);
    if (lastTotal != null && !lastTotal.contentEquals(amount.getText())) animateIn(amount);
    lastTotal = amount.getText().toString();
    if (q != null) touch(tot, () -> details(null));
    flex(checkout, tot, 0);
    TextView book =
        button(editing == null ? "Create booking" : "Review changes", true, this::guest);
    book.setMinHeight(dp(52));
    book.setEnabled(issue.isEmpty());
    if (!book.isEnabled()) book.setAlpha(.45f);
    flex(checkout, book, 6);
    add(panel, checkout, 18);
  }

  String dates(Stay s) {
    return DATE.format(s.in) + " – " + DATE.format(s.out);
  }

  void guest() {
    Sheet sheet = new Sheet(editing == null ? "Create booking" : "Edit booking");
    LinearLayout p = sheet.panel;
    add(
        p,
        text(
            ROOMS[stay.room]
                + " · "
                + MEALS[stay.plan]
                + " · "
                + stay.guests()
                + "\n"
                + dates(stay),
            14,
            MUTE,
            false),
        10);
    EditText name =
        input(
            p,
            "Guest name",
            editing == null ? "" : editing.name,
            TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS,
            120);
    EditText phone =
        input(
            p,
            "Phone number",
            editing == null ? "" : editing.phone,
            InputType.TYPE_CLASS_PHONE,
            50);
    EditText notes =
        input(
            p,
            "Notes",
            editing == null ? "" : editing.notes,
            TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE,
            2000);
    line(p, "Booking total", money(quote(stay).total(), stay.currency));
    if (hotel.settings.sample[stay.currency])
      add(p, text("Sample rates in use", 13, MUTE, false), 10);
    sheet.action(
        editing == null ? "Confirm booking" : "Save changes",
        () -> {
          if (val(name).isEmpty()) {
            name.setError("Enter a name");
            return;
          }
          Hotel next = hotel.book(editing, stay, val(name), val(phone), val(notes));
          Booking b = next.bookings.get(editing == null ? 0 : hotel.bookings.indexOf(editing));
          commit(
              next,
              sheet,
              () -> {
                reset();
                clearFilters();
                page = 1;
                render(true);
                details(b);
              });
        });
    sheet.show();
  }

  void details(Booking booking) {
    Stay s = booking == null ? stay : booking.stay;
    Quote q = booking == null ? quote(s) : booking.quote;
    int c = s.currency;
    Sheet sheet = new Sheet(booking == null ? "Quote summary" : "Booking #" + booking.ref());
    LinearLayout p = sheet.panel;
    if (booking != null) {
      line(p, booking.name, STATES[booking.status]);
      if (!booking.phone.isEmpty()) add(p, text(booking.phone, 14, MUTE, false), 5);
      if (!booking.notes.isEmpty()) add(p, text(booking.notes, 14, MUTE, false), 5);
    }
    StringBuilder summary = new StringBuilder(hotel.settings.hotel + "\n");
    add(p, text(dates(s), 15, MUTE, false), 12);
    summary.append(dates(s)).append("\n");
    BiConsumer<String, String> item =
        (k, v) -> {
          line(p, k, v);
          summary.append(k).append("   ").append(v).append("\n");
        };
    item.accept("Room", ROOMS[s.room]);
    item.accept("Meals", MEALS[s.plan]);
    item.accept("Guests", s.guests());
    if (!s.ages.isEmpty()) item.accept("Ages", s.ages.toString());
    if (q.adults > s.adults) item.accept("Billed as adults", "" + q.adults);
    item.accept(
        "Room × " + q.nights + (q.nights == 1 ? " night" : " nights"),
        money((long) q.room * q.nights, c));
    if (q.free > 0) item.accept("Children × " + q.free, "Free");
    if (q.paid > 0) item.accept("Children × " + q.paid, money((long) q.children * q.nights, c));
    if (s.bed) item.accept("Extra bed", money((long) q.bed * q.nights, c));
    item.accept("Total", money(q.total(), c));
    if (booking == null) {
      if (hotel.settings.sample[c]) add(p, text("Sample rates", 13, MUTE, false), 10);
      if (hotel.available(s.room, s, editing) > 0)
        sheet.action(
            editing == null ? "Create booking" : "Review changes",
            () -> {
              sheet.close();
              guest();
            });
    } else if (booking.active()) {
      LinearLayout actions = row();
      add(p, actions, 18);
      flex(
          actions,
          button(
              booking.status == 0 ? "Check in" : "Check out",
              true,
              () -> {
                Runnable change = () -> status(sheet, booking, booking.status + 1);
                if (booking.status == 1)
                  confirm("Check out and release the room?", "Check out", change);
                else change.run();
              }),
          0);
      flex(
          actions,
          button(
              "Edit booking",
              false,
              () -> {
                sheet.close();
                editing = booking;
                stay = booking.stay.copy();
                cover = false;
                go(0);
              }),
          7);
    } else if (booking.status == 3)
      sheet.action("Reinstate booking", () -> status(sheet, booking, 0));
    LinearLayout share = row();
    add(p, share, 12);
    flex(
        share,
        button(
            "Copy quote",
            false,
            () -> {
              getSystemService(android.content.ClipboardManager.class)
                  .setPrimaryClip(ClipData.newPlainText("Quote", summary.toString()));
              message("Quote copied");
            }),
        0);
    flex(
        share,
        button(
            "Print",
            false,
            () ->
                Receipt.print(
                    this,
                    (booking == null
                            ? ""
                            : "Booking #"
                                + booking.ref()
                                + " · "
                                + STATES[booking.status]
                                + "\n"
                                + booking.name
                                + "\n")
                        + summary)),
        7);
    if (booking != null) {
      LinearLayout danger = row();
      add(p, danger, 12);
      if (booking.status == 0) {
        TextView cancel =
            link(
                "Cancel booking",
                () ->
                    confirm(
                        "Cancel this booking and release the room?",
                        "Cancel booking",
                        () -> status(sheet, booking, 3)));
        cancel.setTextColor(RED);
        danger.addView(cancel);
      }
      flex(danger, new Space(this), 0);
      TextView delete =
          link(
              "Delete",
              () ->
                  confirm(
                      "Remove this booking? The previous recovery copy may still contain it.",
                      "Delete",
                      () -> commit(hotel.replace(booking, null), sheet, () -> render(false))));
      delete.setTextColor(RED);
      danger.addView(delete);
    }
    sheet.show();
  }

  void status(Sheet sheet, Booking old, int next) {
    Booking b = old.change(next);
    commit(
        hotel.replace(old, b),
        sheet,
        () -> {
          render(false);
          details(b);
        });
  }

  void clearFilters() {
    search = "";
    filter = -1;
    filterDate = null;
    shown = 25;
  }

  void bookings() {
    LinearLayout panel = card(body);
    title(
        panel,
        "Bookings",
        button(
            "New booking",
            true,
            () -> {
              reset();
              go(0);
            }));
    Stay today = new Stay(0);
    add(panel, text("Available tonight", 15, INK, true), 16);
    for (int r = 0; r < 3; r++)
      line(panel, ROOMS[r], hotel.available(r, today, null) + " / " + hotel.settings.inventory[r]);
    EditText query = input(panel, "Search guest, phone or reference", search, TEXT, 130);
    LinearLayout filters = row();
    flex(
        filters,
        button(
            filter < 0 ? "All statuses" : STATES[filter],
            false,
            () ->
                options(
                    "Booking status",
                    new String[] {"All statuses", STATES[0], STATES[1], STATES[2], STATES[3]},
                    i -> {
                      filter = i - 1;
                      shown = 25;
                      render(false);
                    })),
        0);
    flex(
        filters,
        button(
            filterDate == null ? "Stay date" : DATE.format(filterDate),
            false,
            () ->
                date(
                    filterDate == null ? LocalDate.now() : filterDate,
                    null,
                    null,
                    d -> {
                      filterDate = d;
                      shown = 25;
                      render(false);
                    })),
        6);
    add(panel, filters, 10);
    LinearLayout shortcuts = row();
    shortcuts.addView(
        link(
            "Today",
            () -> {
              clearFilters();
              filterDate = LocalDate.now();
              render(false);
            }));
    flex(shortcuts, new Space(this), 0);
    shortcuts.addView(
        link(
            "Clear",
            () -> {
              clearFilters();
              render(false);
            }));
    add(panel, shortcuts, 3);
    LinearLayout entries = column();
    add(body, entries, 2);
    list(entries);
    query.addTextChangedListener(
        new TextWatcher() {
          public void onTextChanged(CharSequence str, int a, int b, int c) {
            search = str.toString();
            shown = 25;
            list(entries);
          }

          public void beforeTextChanged(CharSequence str, int a, int b, int c) {}

          public void afterTextChanged(Editable e) {}
        });
  }

  void list(LinearLayout entries) {
    entries.removeAllViews();
    String query = search.trim().toLowerCase(Locale.ROOT);
    int count = 0;
    for (Booking b : hotel.bookings) {
      Stay s = b.stay;
      if (filter >= 0 && filter != b.status) continue;
      if (filterDate != null && (filterDate.isBefore(s.in) || filterDate.isAfter(s.out))) continue;
      if (!(b.name + " " + b.phone + " " + b.ref() + " " + ROOMS[s.room])
          .toLowerCase(Locale.ROOT)
          .contains(query)) continue;
      if (++count > shown) {
        add(
            entries,
            button(
                "Show more",
                false,
                () -> {
                  shown += 25;
                  list(entries);
                }),
            12);
        break;
      }
      LinearLayout box = card(entries), heading = row();
      flex(heading, text(b.name, 17, INK, true), 0);
      TextView status = text(STATES[b.status], 12, b.status == 3 ? RED : BLUE, true);
      status.setBackground(shape(SOFT, 24));
      pad(status, 10, 6);
      heading.addView(status);
      add(box, heading, 0);
      add(box, text(dates(s), 14, MUTE, false), 9);
      line(box, ROOMS[s.room] + " · " + PLANS[s.plan], money(b.quote.total(), s.currency));
      add(box, text("#" + b.ref(), 12, MUTE, false), 7);
      touch(box, () -> details(b));
    }
    if (count == 0)
      add(
          entries,
          text(
              hotel.bookings.isEmpty() ? "No bookings yet" : "No matching bookings",
              16,
              MUTE,
              false),
          22);
  }

  void currency(int c, boolean chart) {
    if (c == 1 && !hotel.settings.hasUSD) {
      setupUSD(chart);
      return;
    }
    if (chart) chartCurrency = c;
    else stay.currency = c;
    render(false);
  }

  void setupUSD(boolean chart) {
    Sheet sheet = new Sheet("Set USD rates");
    add(
        sheet.panel,
        text(
            "Convert your current LKR table once or enter USD prices directly. Saved bookings stay"
                + " unchanged.",
            14,
            MUTE,
            false),
        12);
    EditText rate =
        input(sheet.panel, "LKR for 1 USD", "", NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL, 11);
    sheet.action(
        "Convert LKR prices",
        () -> {
          Settings next = hotel.settings.copy();
          next.deriveUSD(val(rate));
          Runnable save = () -> commit(hotel.configure(next), sheet, () -> currency(1, chart));
          if (hotel.settings.hasUSD) confirm("Replace all USD rates?", "Replace", save);
          else save.run();
        });
    add(
        sheet.panel,
        button(
            "Enter USD prices",
            false,
            () -> {
              sheet.close();
              editRates(1, () -> currency(1, chart));
            }),
        10);
    sheet.show();
  }

  void rates() {
    LinearLayout p = card(body);
    title(
        p,
        "Rate chart",
        button("Edit rates", true, () -> editRates(chartCurrency, () -> render(false))));
    add(p, segment(CURRENCY, chartCurrency, SOFT, c -> currency(c, true)), 16);
    add(
        p,
        segment(
            new String[] {"1 adult", "2 adults", "3 adults"},
            rateColumn < 3 ? rateColumn : -1,
            SOFT,
            i -> {
              rateColumn = i;
              render(false);
            }),
        10);
    add(
        p,
        segment(
            new String[] {"Child", "Extra bed"},
            rateColumn - 3,
            SOFT,
            i -> {
              rateColumn = i + 3;
              render(false);
            }),
        8);
    if (hotel.settings.sample[chartCurrency]) add(p, text("Sample rates", 13, MUTE, false), 10);
    for (int r = 0; r < 3; r++) {
      LinearLayout box = card(body);
      title(box, ROOMS[r], null);
      for (int j = 0; j < 3; j++) {
        int room = r, plan = j;
        LinearLayout rl = row();
        flex(rl, text(MEALS[j], 15, INK, false), 0);
        String price = money(hotel.settings.rates[chartCurrency][r][j][rateColumn], chartCurrency);
        if (rateColumn < 3)
          rl.addView(
              link(
                  price,
                  () -> {
                    stay = new Stay(chartCurrency);
                    stay.room = room;
                    stay.plan = plan;
                    stay.adults = rateColumn + 1;
                    cover = false;
                    go(0);
                  }));
        else rl.addView(text("+ " + price, 15, INK, true));
        add(box, rl, 10);
      }
    }
    if (chartCurrency == 1)
      add(body, button("Update USD from LKR", false, () -> setupUSD(true)), 12);
  }

  void editRates(int c, Runnable after) {
    Sheet sheet = new Sheet(CURRENCY[c] + " rates");
    LinearLayout p = sheet.panel;
    Settings next = hotel.settings.copy();
    EditText[][][] inputs = new EditText[3][3][5];
    for (int r = 0; r < 3; r++) {
      add(p, text(ROOMS[r], 20, BLUE, true), 22);
      for (int j = 0; j < 3; j++) {
        add(p, text(MEALS[j], 16, INK, true), 16);
        LinearLayout line = null;
        for (int k = 0; k < 5; k++) {
          if (k == 0 || k == 3) {
            line = row();
            add(p, line, 0);
          }
          LinearLayout cell = column();
          flex(line, cell, k == 0 || k == 3 ? 0 : 6);
          EditText f =
              input(
                  cell,
                  LABELS[k],
                  c == 1 && !next.hasUSD ? "" : raw(next.rates[c][r][j][k], c),
                  NUMBER | (c == 1 ? InputType.TYPE_NUMBER_FLAG_DECIMAL : 0),
                  10);
          pad(f, 5, 9);
          f.setTextSize(14);
          inputs[r][j][k] = f;
        }
      }
    }
    sheet.action(
        "Save " + CURRENCY[c] + " rates",
        () -> {
          for (int r = 0; r < 3; r++)
            for (int j = 0; j < 3; j++)
              for (int k = 0; k < 5; k++) {
                EditText f = inputs[r][j][k];
                try {
                  next.rates[c][r][j][k] = amount(val(f), c);
                } catch (IllegalArgumentException e) {
                  f.requestFocus();
                  f.setError(e.getMessage());
                  return;
                }
              }
          next.sample[c] = false;
          if (c == 1) next.hasUSD = true;
          commit(
              hotel.configure(next),
              sheet,
              () -> {
                after.run();
                message("Rates saved");
              });
        });
    sheet.show();
  }

  void settings() {
    LinearLayout p = card(body);
    Settings s = hotel.settings;
    title(p, "Settings", button("Edit", true, this::editProperty));
    line(p, "Property", s.hotel);
    line(p, "Default currency", CURRENCY[s.currency]);
    for (int r = 0; r < 3; r++) line(p, ROOMS[r], "" + s.inventory[r]);
    line(p, "Child rates start", s.freeUnder + " years");
    line(p, "Adult rates start", s.adultFrom + " years");
    add(
        p,
        button(s.hasUSD ? "Update USD rates" : "Set USD rates", false, () -> setupUSD(false)),
        18);
    LinearLayout local = card(body);
    title(local, "Data & backups", null);
    add(
        local,
        text(
            "Saved in this app as JSON. Recovery copies are on this device. Export a backup before"
                + " uninstalling or clearing app data.",
            14,
            MUTE,
            false),
        12);
    line(local, "Bookings", "" + hotel.bookings.size());
    add(local, button("Export backup", true, () -> picker(SAVE)), 20);
    add(local, button("Restore backup", false, this::openFile), 10);
    add(
        local,
        button(
            "Recover previous save", false, () -> io(() -> store.snapshot(1), this::previewImport)),
        10);
    add(
        local,
        text("Exported JSON includes guest details. Store it privately.", 13, MUTE, false),
        12);
  }

  void editProperty() {
    Sheet sheet = new Sheet("Property details");
    LinearLayout p = sheet.panel;
    Settings s = hotel.settings.copy();
    EditText name = input(p, "Hotel name", s.hotel, TEXT, 100);
    add(p, text("Default currency", 13, MUTE, false), 12);
    LinearLayout radios = column();
    add(p, radios, 6);
    Consumer<Integer> select =
        new Consumer<Integer>() {
          public void accept(Integer i) {
            if (i == 1 && !s.hasUSD) {
              message("Set USD prices in Settings first.");
              return;
            }
            if (s.currency != i) sheet.markDirty();
            s.currency = i;
            radios.removeAllViews();
            add(radios, segment(CURRENCY, i, SOFT, this::accept), 0);
          }
        };
    select.accept(s.currency);
    EditText[] counts = new EditText[3];
    for (int r = 0; r < 3; r++)
      counts[r] = input(p, ROOMS[r] + " rooms", "" + s.inventory[r], NUMBER, 3);
    EditText free = input(p, "Child rate starts at age", "" + s.freeUnder, NUMBER, 2);
    EditText adult = input(p, "Adult rate starts at age", "" + s.adultFrom, NUMBER, 2);
    sheet.action(
        "Save settings",
        () -> {
          s.hotel = val(name);
          s.freeUnder = whole(free);
          s.adultFrom = whole(adult);
          for (int r = 0; r < 3; r++) s.inventory[r] = whole(counts[r]);
          commit(
              hotel.configure(s),
              sheet,
              () -> {
                stay.currency = s.currency;
                render(false);
                message("Settings saved");
              });
        });
    sheet.show();
  }

  void openFile() {
    picker(OPEN);
  }

  void picker(int code) {
    Intent i =
        new Intent(code == OPEN ? Intent.ACTION_OPEN_DOCUMENT : Intent.ACTION_CREATE_DOCUMENT);
    i.addCategory(Intent.CATEGORY_OPENABLE);
    i.setType(code == OPEN ? "*/*" : "application/json");
    if (code == SAVE) i.putExtra(Intent.EXTRA_TITLE, "palmstay-" + LocalDate.now() + ".json");
    try {
      startActivityForResult(i, code);
    } catch (ActivityNotFoundException e) {
      message("No file picker available");
    }
  }

  @Override
  protected void onActivityResult(int code, int result, Intent data) {
    super.onActivityResult(code, result, data);
    if (result != RESULT_OK || data == null) return;
    Uri uri = data.getData();
    if (uri == null || !"content".equals(uri.getScheme())) return;
    if (code == OPEN)
      io(
          () -> {
            try (InputStream in = getContentResolver().openInputStream(uri)) {
              if (in == null) throw new IOException();
              return Json.decode(Json.read(in));
            }
          },
          this::previewImport);
    if (code == SAVE && hotel != null)
      io(
          () -> {
            byte[] bytes = Json.encode(hotel);
            try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
              if (out == null) throw new IOException();
              out.write(bytes);
            }
            return "Backup saved";
          },
          this::message);
  }

  void previewImport(Hotel next) {
    confirm(
        "Replace local rates and bookings with "
            + next.settings.hotel
            + " ("
            + next.bookings.size()
            + " bookings)?",
        "Replace local data",
        () -> {
          commit(
              next,
              null,
              () -> {
                getPreferences(0).edit().putBoolean("upgradeSeen", true).apply();
                init(next);
                message("Backup restored");
              });
        });
  }
}
