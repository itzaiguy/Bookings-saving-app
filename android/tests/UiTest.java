package com.itzaiguy.palmstay;

import static org.junit.Assert.*;

import android.os.Looper;
import android.view.*;
import android.webkit.WebView;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowWebView;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w390dp-h844dp-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
public class UiTest {
  @Test
  public void offlineHostAndDeviceBridge() throws Exception {
    MainActivity app = Robolectric.buildActivity(MainActivity.class).setup().get();
    ViewGroup root = app.findViewById(android.R.id.content);
    WebView web = (WebView) ((ViewGroup) root.getChildAt(0)).getChildAt(0);
    ShadowWebView shadow = Shadows.shadowOf(web);
    assertEquals("https://appassets.androidplatform.net/", shadow.getLastLoadedUrl());
    assertFalse(web.getSettings().getAllowFileAccess());
    assertFalse(web.getSettings().getAllowContentAccess());
    assertTrue(web.getSettings().getBlockNetworkLoads());
    Object device = shadow.getJavascriptInterface("PalmstayDevice");
    assertNotNull(device);
    Class<?> c = device.getClass();
    c.getDeclaredMethod("beginBackup").invoke(device);
    String json = new String(Json.encode(DataTest.hotel()), "UTF-8");
    assertEquals(true, c.getDeclaredMethod("appendBackup", String.class).invoke(device, json));
    c.getDeclaredMethod("saveHotel", int.class).invoke(device, 1);
    c.getDeclaredMethod("readHotel", boolean.class, int.class).invoke(device, false, 2);
    String result = "";
    for (int i = 0; i < 200 && result.isEmpty(); i++) {
      Thread.sleep(20);
      Shadows.shadowOf(Looper.getMainLooper()).idle();
      result = (String) c.getDeclaredMethod("readPart", int.class).invoke(device, 0);
    }
    assertEquals(json, result);
    assertEquals(1, new Storage(app).snapshot(0).bookings.size());
  }
}
