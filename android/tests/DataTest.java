package com.itzaiguy.palmstay;

import static com.itzaiguy.palmstay.Hotel.*;
import static org.junit.Assert.*;

import java.io.*;
import java.nio.file.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, manifest = Config.NONE)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
public class DataTest {
  static Booking guest(int n) {
    Booking b = new Booking();
    b.id = java.util.UUID.randomUUID().toString();
    b.name = "Guest " + n;
    b.roomNumber = "A-" + n;
    b.phone = "";
    b.notes = "";
    b.created = b.updated = "2026-12-29T10:32:00.123456789Z";
    b.stay = new Stay(0);
    b.stay.in = b.stay.in.plusDays(n);
    b.stay.out = b.stay.in.plusDays(1);
    b.quote = new Quote();
    b.quote.room = 19000;
    b.quote.adults = 2;
    b.quote.nights = 1;
    return b;
  }

  static Hotel hotel() {
    Hotel h = new Hotel();
    h.bookings.add(guest(0));
    return h;
  }

  @Test
  public void migrationFromV2() throws Exception {
    JSONObject json = new JSONObject(new String(Json.encode(hotel()), "UTF-8"));
    json.put("format", "palmstay-v2");
    JSONObject b = json.getJSONArray("bookings").getJSONObject(0);
    b.remove("roomNumber");
    b.put("currency", "USD");
    json.getJSONObject("settings").put("currency", "USD").put("sampleUSD", true);
    Hotel h = Json.decode(json.toString().getBytes("UTF-8"));
    assertEquals("", h.bookings.get(0).roomNumber);
    h.bookings.get(0).roomNumber = "502";
    Hotel next = Json.decode(Json.encode(h));
    assertEquals("502", next.bookings.get(0).roomNumber);
    assertEquals(1, next.bookings.get(0).stay.currency);
    assertEquals(19000, next.bookings.get(0).quote.total());
  }

  @Test
  public void legacyAndTampering() throws Exception {
    Hotel h = hotel();
    JSONObject json = new JSONObject(new String(Json.encode(h), "UTF-8"));
    json.put("format", "palmstay-v1");
    JSONObject b = json.getJSONArray("bookings").getJSONObject(0);
    b.remove("currency");
    json.getJSONObject("settings").remove("currency");
    assertEquals(0, Json.decode(json.toString().getBytes("UTF-8")).bookings.get(0).stay.currency);
    b.getJSONObject("quote").put("total", 1);
    assertThrows(IOException.class, () -> Json.decode(json.toString().getBytes("UTF-8")));
    assertThrows(IOException.class, () -> Json.decode(new byte[] {1, 2, 3}));
  }

  @Test
  public void availability() throws Exception {
    Hotel h = hotel();
    Booking next = guest(0);
    next.roomNumber = "a-0";
    h.bookings.add(next);
    assertThrows(IOException.class, () -> Json.decode(Json.encode(h)));
    next.status = 3;
    Json.decode(Json.encode(h));
    next.status = 0;
    next.stay = guest(1).stay;
    Json.decode(Json.encode(h));
  }

  @Test
  public void diskRecovery() throws Exception {
    Storage store = new Storage(RuntimeEnvironment.getApplication());
    Hotel h = hotel();
    store.save(h);
    h.bookings.add(guest(1));
    store.save(h);
    assertEquals(1, store.snapshot(1).bookings.size());
    assertEquals(2, store.load().bookings.size());
    Files.write(store.main.toPath(), new byte[] {1, 2, 3});
    assertEquals(2, store.load().bookings.size());
    assertTrue(store.recovered);
    assertEquals(2, Json.decode(Files.readAllBytes(store.main.toPath())).bookings.size());
    assertTrue(store.main.delete());
    assertEquals(2, store.load().bookings.size());
  }

  @Test
  public void largeSnapshotAndInventory() throws Exception {
    Storage disk = new Storage(RuntimeEnvironment.getApplication());
    Hotel h = new Hotel();
    String memo = String.join("", java.util.Collections.nCopies(1850, "x"));
    for (int i = 0; i < 84; i++) {
      Booking b = guest(i);
      b.notes = memo;
      h.bookings.add(b);
    }
    assertTrue(Json.encode(h).length > 131072);
    disk.save(h);
    assertEquals(84, disk.snapshot(0).bookings.size());
    h.settings.inventory[0] = 0;
    assertThrows(IOException.class, () -> Json.decode(Json.encode(h)));
    assertEquals(5, disk.load().settings.inventory[0]);
  }
}
