package com.itzaiguy.palmstay;

import java.math.*;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.json.*;

final class Hotel {
  static final String[] ROOMS = {"Superior", "Deluxe", "Super Deluxe"};
  static final String[] PLANS = {"BB", "HB", "FB"},
      MEALS = {"Breakfast", "Half board", "Full board"};
  static final String[] KEYS = {"single", "double", "triple", "child", "bed"};
  static final String[] LABELS = {"1 adult", "2 adults", "3 adults", "Child", "Extra bed"};
  static final String[] STATUS = {"confirmed", "checked-in", "checked-out", "cancelled"};
  static final String[] STATES = {"Confirmed", "Checked in", "Checked out", "Cancelled"};
  static final String[] CURRENCY = {"LKR", "USD"};
  static final int LIMIT = 32 * 1024 * 1024;
  static final String FORMAT = "palmstay-v2";

  static void require(boolean condition, String message) {
    if (!condition) throw new IllegalArgumentException(message);
  }

  static int index(String[] list, String value) {
    int i = Arrays.asList(list).indexOf(value);
    require(i >= 0, "Unrecognized option.");
    return i;
  }

  static int max(int currency) {
    return currency == 0 ? 10_000_000 : 100_000_000;
  }

  // All calculations use whole rupees or integer US cents. No implicit exchange rate.
  static int amount(String text, int currency) {
    require(
        text.matches(currency == 0 ? "[0-9]{1,8}" : "[0-9]{1,7}(\\.[0-9]{1,2})?"),
        currency == 0 ? "Enter whole rupees." : "Enter USD with at most two decimal places.");
    int value = new BigDecimal(text).movePointRight(currency == 0 ? 0 : 2).intValueExact();
    require(value <= max(currency), "Price exceeds limit.");
    return value;
  }

  static String raw(long n, int cur) {
    return BigDecimal.valueOf(n, cur == 0 ? 0 : 2).toPlainString();
  }

  static String num(long n, int cur) {
    return cur == 0
        ? String.format(Locale.US, "%,d", n)
        : String.format(Locale.US, "%,d.%02d", n / 100, n % 100);
  }

  static String money(long n, int cur) {
    return CURRENCY[cur] + " " + num(n, cur);
  }

  static String field(String input, int limit, boolean required) {
    String value = input.trim();
    require(
        value.length() <= limit && (!required || !value.isEmpty()),
        "Enter a valid value up to " + limit + " characters.");
    return value;
  }

  static final class Settings {
    String hotel = "Palmstay";
    int freeUnder = 5, adultFrom = 12, currency;
    int[] inventory = {5, 5, 5};
    boolean[] sample = {true, true};
    boolean hasUSD;
    int[][][][] rates = new int[2][3][3][5];

    Settings() {
      for (int r = 0; r < 3; r++)
        for (int p = 0; p < 3; p++) {
          int base = new int[] {19000, 15000, 20000}[r], meal = new int[] {0, 2000, 3500}[p];
          rates[0][r][p] =
              new int[] {
                base - 2000 + meal, base + 2 * meal, base + 5000 + 3 * meal, 2000 + meal / 2, 2500
              };
        }
    }

    Settings copy() {
      Settings s = new Settings();
      s.hotel = hotel;
      s.freeUnder = freeUnder;
      s.adultFrom = adultFrom;
      s.currency = currency;
      s.hasUSD = hasUSD;
      s.sample = sample.clone();
      s.inventory = inventory.clone();
      for (int c = 0; c < 2; c++)
        for (int r = 0; r < 3; r++)
          for (int p = 0; p < 3; p++) s.rates[c][r][p] = rates[c][r][p].clone();
      return s;
    }

    void deriveUSD(String lkr) {
      require(
          lkr.matches("[0-9]{1,6}(\\.[0-9]{1,4})?") && new BigDecimal(lkr).signum() > 0,
          "Enter rupees per USD.");
      BigDecimal exchange = new BigDecimal(lkr);
      int[][][] converted = new int[3][3][5];
      for (int r = 0; r < 3; r++)
        for (int p = 0; p < 3; p++)
          for (int k = 0; k < 5; k++) {
            BigDecimal v =
                BigDecimal.valueOf(rates[0][r][p][k] * 100L)
                    .divide(exchange, 0, RoundingMode.HALF_UP);
            require(v.compareTo(BigDecimal.valueOf(max(1))) <= 0, "Check the exchange rate.");
            converted[r][p][k] = v.intValueExact();
          }
      rates[1] = converted;
      hasUSD = true;
      sample[1] = sample[0];
    }

    void check() {
      hotel = field(hotel, 100, true);
      require(
          freeUnder >= 0 && freeUnder < adultFrom && adultFrom <= 18,
          "Adult age must be above the child age and at most 18.");
      require(currency == 0 || currency == 1 && hasUSD, "Set USD prices first.");
      for (int n : inventory) require(n >= 0 && n <= 999, "Room counts must be 0–999.");
      for (int c = 0; c < 2; c++)
        for (int[][] room : rates[c])
          for (int[] plan : room)
            for (int n : plan) require(n >= 0 && n <= max(c), "Rate is out of range.");
    }
  }

  static final class Stay {
    int room, plan, currency, adults = 2;
    List<Integer> ages = new ArrayList<>();
    LocalDate in = LocalDate.now(), out = in.plusDays(1);
    boolean bed;

    Stay(int currency) {
      this.currency = currency;
    }

    Stay copy() {
      Stay s = new Stay(currency);
      s.room = room;
      s.plan = plan;
      s.adults = adults;
      s.ages.addAll(ages);
      s.in = in;
      s.out = out;
      s.bed = bed;
      return s;
    }

    boolean same(Stay b) {
      return room == b.room
          && plan == b.plan
          && currency == b.currency
          && adults == b.adults
          && ages.equals(b.ages)
          && in.equals(b.in)
          && out.equals(b.out)
          && bed == b.bed;
    }

    int nights() {
      long n = ChronoUnit.DAYS.between(in, out);
      require(
          n > 0 && n <= 365 && in.getYear() > 0 && out.getYear() <= 9999,
          "Choose a stay of 1–365 nights.");
      return (int) n;
    }

    String guests() {
      return adults
          + " adult"
          + (adults == 1 ? "" : "s")
          + (ages.isEmpty()
              ? ""
              : ", " + ages.size() + (ages.size() == 1 ? " child" : " children"));
    }

    void check() {
      nights();
      require(adults >= 1 && adults <= 3 && ages.size() <= 3, "Up to 3 adults and 3 children.");
      for (int age : ages) require(age >= 0 && age <= 17, "Select each child’s age.");
      require(
          room >= 0 && room < 3 && plan >= 0 && plan < 3 && currency >= 0 && currency < 2,
          "Check stay details.");
    }
  }

  static final class Quote {
    int adults, paid, free, room, children, bed, nights;

    long nightly() {
      return (long) room + children + bed;
    }

    long total() {
      return nightly() * nights;
    }
  }

  static Quote price(Settings settings, Stay s) {
    s.check();
    require(s.currency == 0 || settings.hasUSD, "Set USD rates first.");
    Quote q = new Quote();
    q.adults = s.adults;
    q.nights = s.nights();
    for (int age : s.ages) {
      if (age < settings.freeUnder) q.free++;
      else if (age >= settings.adultFrom) q.adults++;
      else q.paid++;
    }
    require(
        q.adults <= 3,
        "Guests aged " + settings.adultFrom + "+ count as adults. Maximum 3 adults.");
    int[] rates = settings.rates[s.currency][s.room][s.plan];
    q.room = rates[q.adults - 1];
    q.children = q.paid * rates[3];
    q.bed = s.bed ? rates[4] : 0;
    return q;
  }

  static final class Booking {
    String id, name, phone, notes, created, updated;
    int status;
    Stay stay;
    Quote quote;

    boolean active() {
      return status == 0 || status == 1;
    }

    String ref() {
      return id.substring(0, 8).toUpperCase(Locale.US);
    }

    Booking change(int status) {
      Booking b = new Booking();
      b.id = id;
      b.name = name;
      b.phone = phone;
      b.notes = notes;
      b.created = created;
      b.updated = Instant.now().toString();
      b.stay = stay;
      b.quote = quote;
      b.status = status;
      return b;
    }
  }

  Settings settings = new Settings();
  List<Booking> bookings = new ArrayList<>();

  int peak(int room, Stay range, Booking skip) {
    TreeMap<LocalDate, Integer> events = new TreeMap<>();
    for (Booking b : bookings) {
      Stay s = b.stay;
      if (!b.active() || b == skip || s.room != room) continue;
      if (range != null && (!range.in.isBefore(s.out) || !s.in.isBefore(range.out))) continue;
      events.merge(s.in, 1, Integer::sum);
      events.merge(s.out, -1, Integer::sum);
    }
    int n = 0, highest = 0;
    for (int delta : events.values()) {
      n += delta;
      highest = Math.max(n, highest);
    }
    return highest;
  }

  int available(int room, Stay range, Booking skip) {
    return settings.inventory[room] - peak(room, range, skip);
  }

  void check() {
    settings.check();
    require(bookings.size() <= 10000, "Maximum 10,000 bookings.");
    for (int i = 0; i < 3; i++)
      require(
          settings.inventory[i] >= peak(i, null, null),
          "Not enough " + ROOMS[i] + " rooms for these dates.");
  }

  Hotel configure(Settings s) {
    Hotel next = new Hotel();
    next.settings = s;
    next.bookings = bookings;
    next.check();
    return next;
  }

  Hotel replace(Booking old, Booking next) {
    Hotel h = new Hotel();
    h.settings = settings;
    h.bookings = new ArrayList<>(bookings);
    if (old == null) h.bookings.add(0, next);
    else {
      int i = h.bookings.indexOf(old);
      require(i >= 0, "Booking changed. Reopen it.");
      if (next == null) h.bookings.remove(i);
      else h.bookings.set(i, next);
    }
    h.check();
    return h;
  }

  Hotel book(Booking old, Stay s, String name, String phone, String notes) {
    s.check();
    Booking b = new Booking();
    b.id = old == null ? UUID.randomUUID().toString() : old.id;
    b.updated = Instant.now().toString();
    b.created = old == null ? b.updated : old.created;
    b.status = old == null ? 0 : old.status;
    b.name = field(name, 120, true);
    b.phone = field(phone, 50, false);
    b.notes = field(notes, 2000, false);
    b.stay = s.copy();
    b.quote = old != null && old.stay.same(s) ? old.quote : price(settings, s);
    return replace(old, b);
  }
}
