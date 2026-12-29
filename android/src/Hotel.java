package com.itzaiguy.palmstay;

import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;

final class Hotel {
  static final String[] ROOMS = {"Superior", "Deluxe", "Super Deluxe"};
  static final String[] PLANS = {"BB", "HB", "FB"};
  static final String[] KEYS = {"single", "double", "triple", "child", "bed"};
  static final String[] STATUS = {"confirmed", "checked-in", "checked-out", "cancelled"};
  static final String[] CURRENCY = {"LKR", "USD"};
  static final int LIMIT = 32 * 1024 * 1024;
  static final String FORMAT = "palmstay-v3";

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

  static String field(String input, int limit, boolean required) {
    String value = input.trim();
    require(
        value.length() <= limit && (!required || !value.isEmpty()),
        "Enter a valid value up to " + limit + " characters.");
    return value;
  }

  static final class Settings {
    String hotel = "Palmstay";
    int freeUnder = 5, adultFrom = 12;
    int[] inventory = {5, 5, 5};
    boolean sample = true;
    int[][][] rates = new int[3][3][5];

    void check() {
      hotel = field(hotel, 100, true);
      require(
          freeUnder >= 0 && freeUnder < adultFrom && adultFrom <= 18,
          "Adult age must be above the child age and at most 18.");
      for (int n : inventory) require(n >= 0 && n <= 999, "Room counts must be 0–999.");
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

    int nights() {
      long n = ChronoUnit.DAYS.between(in, out);
      require(
          n > 0 && n <= 365 && in.getYear() > 0 && out.getYear() <= 9999,
          "Choose a stay of 1–365 nights.");
      return (int) n;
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

  static final class Booking {
    String roomNumber = "", id, name, phone, notes, created, updated;
    int status;
    Stay stay;
    Quote quote;

    boolean active() {
      return status == 0 || status == 1;
    }
  }

  Settings settings = new Settings();
  List<Booking> bookings = new ArrayList<>();

  int peak(int room) {
    TreeMap<LocalDate, Integer> events = new TreeMap<>();
    for (Booking b : bookings) {
      Stay s = b.stay;
      if (!b.active() || s.room != room) continue;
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

  void check() {
    settings.check();
    Map<String, LocalDate> ends = new HashMap<>();
    List<Booking> ordered = new ArrayList<>(bookings);
    ordered.sort(Comparator.comparing(b -> b.stay.in));
    for (Booking b : ordered) {
      if (!b.active() || b.roomNumber.isEmpty()) continue;
      String key =
          java.text.Normalizer.normalize(b.roomNumber, java.text.Normalizer.Form.NFKC)
              .toUpperCase(Locale.ROOT);
      LocalDate last = ends.put(key, b.stay.out);
      require(last == null || !b.stay.in.isBefore(last), "Overlapping room numbers.");
    }
    require(bookings.size() <= 10000, "Maximum 10,000 bookings.");
    for (int i = 0; i < 3; i++)
      require(
          settings.inventory[i] >= peak(i), "Not enough " + ROOMS[i] + " rooms for these dates.");
  }
}
