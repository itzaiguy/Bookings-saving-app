package com.itzaiguy.palmstay;

import static com.itzaiguy.palmstay.Hotel.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import org.json.*;

final class Json {
  static byte[] read(InputStream in) throws IOException {
    ByteArrayOutputStream buffer = new ByteArrayOutputStream();
    byte[] part = new byte[32768];
    int n;
    while ((n = in.read(part)) != -1) {
      require(buffer.size() + n <= LIMIT, "Choose a backup up to 32 MB.");
      buffer.write(part, 0, n);
    }
    return buffer.toByteArray();
  }

  static JSONObject table(int[][][] rates) throws JSONException {
    JSONObject rooms = new JSONObject();
    for (int r = 0; r < 3; r++) {
      JSONObject room = new JSONObject();
      rooms.put(ROOMS[r], room);
      for (int p = 0; p < 3; p++) {
        JSONObject plan = new JSONObject();
        room.put(PLANS[p], plan);
        for (int k = 0; k < 5; k++) plan.put(KEYS[k], rates[r][p][k]);
      }
    }
    return rooms;
  }

  static byte[] encode(Hotel h) throws JSONException {
    Settings s = h.settings;
    JSONObject inv = new JSONObject();
    for (int i = 0; i < 3; i++) inv.put(ROOMS[i], s.inventory[i]);
    JSONObject config =
        new JSONObject()
            .put("hotel", s.hotel)
            .put("inventory", inv)
            .put("freeUnder", s.freeUnder)
            .put("adultFrom", s.adultFrom)
            .put("currency", CURRENCY[s.currency])
            .put("sampleRates", s.sample[0])
            .put("rates", table(s.rates[0]))
            .put("sampleUSD", s.sample[1]);
    if (s.hasUSD) config.put("usdCents", table(s.rates[1]));
    JSONArray list = new JSONArray();
    for (Booking b : h.bookings) {
      Stay a = b.stay;
      Quote q = b.quote;
      JSONObject snap =
          new JSONObject()
              .put("nights", q.nights)
              .put("adults", q.adults)
              .put("paidChildren", q.paid)
              .put("freeChildren", q.free)
              .put("room", q.room)
              .put("children", q.children)
              .put("bed", q.bed)
              .put("nightly", q.nightly())
              .put("total", q.total());
      list.put(
          new JSONObject()
              .put("id", b.id)
              .put("createdAt", b.created)
              .put("updatedAt", b.updated)
              .put("name", b.name)
              .put("phone", b.phone)
              .put("notes", b.notes)
              .put("status", STATUS[b.status])
              .put("currency", CURRENCY[a.currency])
              .put("checkIn", a.in.toString())
              .put("checkOut", a.out.toString())
              .put("adults", a.adults)
              .put("ages", new JSONArray(a.ages))
              .put("room", ROOMS[a.room])
              .put("plan", PLANS[a.plan])
              .put("extraBed", a.bed)
              .put("quote", snap));
    }
    byte[] bytes =
        new JSONObject()
            .put("format", FORMAT)
            .put("settings", config)
            .put("bookings", list)
            .toString()
            .getBytes(StandardCharsets.UTF_8);
    require(bytes.length <= LIMIT, "Data exceeds 32 MB. Export and archive older bookings.");
    return bytes;
  }

  static String str(JSONObject o, String key) throws JSONException {
    Object v = o.get(key);
    require(v instanceof String, "Expected text.");
    return (String) v;
  }

  static boolean flag(JSONObject o, String key) throws JSONException {
    Object v = o.get(key);
    require(v instanceof Boolean, "Expected a switch.");
    return (Boolean) v;
  }

  static long number(Object v, long upper) {
    require(
        (v instanceof Integer || v instanceof Long)
            && ((Number) v).longValue() >= 0
            && ((Number) v).longValue() <= upper,
        "Invalid number in backup.");
    return ((Number) v).longValue();
  }

  static int integer(JSONObject o, String key, int max) throws JSONException {
    return (int) number(o.get(key), max);
  }

  static void readRates(Settings s, int c, JSONObject rooms) throws JSONException {
    for (int r = 0; r < 3; r++)
      for (int p = 0; p < 3; p++) {
        JSONObject plan = rooms.getJSONObject(ROOMS[r]).getJSONObject(PLANS[p]);
        for (int k = 0; k < 5; k++) s.rates[c][r][p][k] = integer(plan, KEYS[k], max(c));
      }
  }

  static Hotel decode(byte[] bytes) throws IOException {
    try {
      require(bytes.length <= LIMIT, "Backup too large.");
      String data =
          StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString();
      JSONTokener parser = new JSONTokener(data);
      JSONObject root = (JSONObject) parser.nextValue();
      require(parser.nextClean() == 0, "Invalid backup.");
      String version = str(root, "format");
      boolean legacy = version.equals("palmstay-v1");
      require(legacy || version.equals(FORMAT), "Unsupported backup version.");
      JSONObject config = root.getJSONObject("settings");
      Hotel h = new Hotel();
      Settings s = h.settings;
      s.hotel = str(config, "hotel");
      s.freeUnder = integer(config, "freeUnder", 17);
      s.adultFrom = integer(config, "adultFrom", 18);
      for (int r = 0; r < 3; r++)
        s.inventory[r] = integer(config.getJSONObject("inventory"), ROOMS[r], 999);
      s.sample[0] = flag(config, "sampleRates");
      readRates(s, 0, config.getJSONObject("rates"));
      if (!legacy) {
        s.currency = index(CURRENCY, str(config, "currency"));
        s.sample[1] = flag(config, "sampleUSD");
        if (config.has("usdCents")) {
          readRates(s, 1, config.getJSONObject("usdCents"));
          s.hasUSD = true;
        }
      }
      s.check();
      Set<String> ids = new HashSet<>();
      JSONArray list = root.getJSONArray("bookings");
      require(list.length() <= 10000, "Too many bookings.");
      for (int i = 0; i < list.length(); i++) {
        JSONObject o = list.getJSONObject(i);
        Booking b = new Booking();
        b.id = str(o, "id");
        require(
            UUID.fromString(b.id).toString().equals(b.id) && ids.add(b.id), "Invalid booking ID.");
        b.created = Instant.parse(str(o, "createdAt")).toString();
        b.updated = Instant.parse(str(o, "updatedAt")).toString();
        b.name = field(str(o, "name"), 120, true);
        b.phone = field(str(o, "phone"), 50, false);
        b.notes = field(str(o, "notes"), 2000, false);
        b.status = index(STATUS, str(o, "status"));
        Stay a = new Stay(legacy ? 0 : index(CURRENCY, str(o, "currency")));
        b.stay = a;
        require(a.currency == 0 || s.hasUSD, "Missing USD table.");
        a.room = index(ROOMS, str(o, "room"));
        a.plan = index(PLANS, str(o, "plan"));
        a.in = LocalDate.parse(str(o, "checkIn"));
        a.out = LocalDate.parse(str(o, "checkOut"));
        a.bed = flag(o, "extraBed");
        a.adults = integer(o, "adults", 3);
        JSONArray ages = o.getJSONArray("ages");
        require(ages.length() <= 3, "Too many children.");
        for (int j = 0; j < ages.length(); j++) a.ages.add((int) number(ages.get(j), 17));
        a.check();
        JSONObject v = o.getJSONObject("quote");
        Quote q = new Quote();
        b.quote = q;
        q.nights = integer(v, "nights", 365);
        q.adults = integer(v, "adults", 3);
        q.free = integer(v, "freeChildren", 3);
        q.paid = integer(v, "paidChildren", 3);
        q.room = integer(v, "room", max(a.currency));
        q.children = integer(v, "children", q.paid * max(a.currency));
        q.bed = integer(v, "bed", a.bed ? max(a.currency) : 0);
        require(
            q.nights == a.nights()
                && q.adults >= a.adults
                && q.adults + q.free + q.paid == a.adults + a.ages.size()
                && (q.paid == 0 || q.children % q.paid == 0)
                && number(v.get("nightly"), Long.MAX_VALUE) == q.nightly()
                && number(v.get("total"), Long.MAX_VALUE) == q.total(),
            "Invalid saved quote.");
        h.bookings.add(b);
      }
      h.check();
      return h;
    } catch (Exception | StackOverflowError error) {
      throw new IOException("Choose a valid Palmstay backup up to 32 MB.", error);
    }
  }
}
