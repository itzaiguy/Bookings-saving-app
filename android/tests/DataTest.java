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
  @Test
  public void savedQuotesAndCurrencies() throws Exception {
    Settings s = new Settings();
    s.deriveUSD("300");
    assertEquals(6333, s.rates[1][0][0][1]);
    assertEquals(19000, s.rates[0][0][0][1]);
    assertEquals(999, amount("9.99", 1));
    assertThrows(IllegalArgumentException.class, () -> amount("9.999", 1));
    assertThrows(IllegalArgumentException.class, () -> amount("0.5", 0));
    assertThrows(IllegalArgumentException.class, () -> s.deriveUSD("0"));
    Stay a = new Stay(1);
    a.out = a.in.plusDays(3);
    a.ages.add(4);
    a.ages.add(5);
    a.bed = true;
    Hotel h = new Hotel().configure(s).book(null, a, "Ann", "", "");
    assertEquals(23499, h.bookings.get(0).quote.total());
    Settings next = s.copy();
    next.rates[1][0][0][1] = 9900;
    h = h.configure(next);
    h = h.book(h.bookings.get(0), a, "Ann 2", "", "");
    assertEquals(23499, h.bookings.get(0).quote.total());
    a.currency = 0;
    h = h.book(null, a, "Ben", "", "");
    assertEquals(70500, h.bookings.get(0).quote.total());
    assertEquals(3, h.available(0, a, null));
    Hotel reloaded = Json.decode(Json.encode(h));
    assertEquals(1, reloaded.bookings.get(1).stay.currency);
    assertEquals(23499, reloaded.bookings.get(1).quote.total());
    assertEquals(9900, reloaded.settings.rates[1][0][0][1]);
    assertEquals(19000, reloaded.settings.rates[0][0][0][1]);
  }

  @Test
  public void legacyAndTampering() throws Exception {
    Hotel h = new Hotel().book(null, new Stay(0), "Guest", "", "");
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
    Hotel h = new Hotel();
    h.settings.inventory[0] = 1;
    Stay a = new Stay(0);
    Hotel full = h.book(null, a, "A", "", "");
    assertThrows(IllegalArgumentException.class, () -> full.book(null, a, "B", "", ""));
    a.in = a.out;
    a.out = a.in.plusDays(1);
    assertEquals(1, full.available(0, a, null));
    Booking b = full.bookings.get(0);
    assertEquals(1, full.replace(b, b.change(3)).available(0, b.stay, null));
    Stay family = new Stay(0);
    family.adults = 3;
    family.ages.add(12);
    assertThrows(IllegalArgumentException.class, () -> Hotel.price(h.settings, family));
  }

  @Test
  public void diskRecovery() throws Exception {
    Storage store = new Storage(RuntimeEnvironment.getApplication());
    Hotel h = new Hotel().book(null, new Stay(0), "Guest", "", "");
    store.save(h);
    store.save(h.book(null, new Stay(0), "Guest 2", "", ""));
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
      Stay s = new Stay(0);
      s.in = s.in.plusDays(i);
      s.out = s.out.plusDays(i);
      h = h.book(null, s, "Record " + i, "", memo);
    }
    assertTrue(Json.encode(h).length > 131072);
    disk.save(h);
    assertEquals(84, disk.snapshot(0).bookings.size());
    Hotel finalHotel = h;
    Settings s = h.settings.copy();
    s.inventory[0] = 0;
    assertThrows(IllegalArgumentException.class, () -> finalHotel.configure(s));
    assertEquals(5, disk.load().settings.inventory[0]);
  }
}
