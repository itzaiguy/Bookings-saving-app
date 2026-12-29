package com.itzaiguy.palmstay;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.print.PrintManager;
import android.view.WindowInsets;
import android.webkit.*;
import android.widget.FrameLayout;
import android.widget.Toast;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.Locale;

public final class MainActivity extends Activity {
  private static final String ORIGIN = "https://appassets.androidplatform.net";
  private static final int OPEN = 1, SAVE = 2;
  private WebView web;
  private static final java.util.concurrent.ExecutorService disk =
      java.util.concurrent.Executors.newSingleThreadExecutor();
  private ValueCallback<Uri[]> selected;
  private String pending;

  @Override
  public void onCreate(Bundle saved) {
    super.onCreate(saved);
    FrameLayout frame = new FrameLayout(this);
    web = new WebView(this);
    web.setBackgroundColor(0xffe7effa);
    frame.addView(web);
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
    setContentView(frame);
    if (Build.VERSION.SDK_INT >= 33) {
      getOnBackInvokedDispatcher()
          .registerOnBackInvokedCallback(
              android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::back);
    }
    WebSettings settings = web.getSettings();
    settings.setJavaScriptEnabled(true);
    settings.setDomStorageEnabled(true);
    settings.setAllowFileAccess(false);
    settings.setAllowContentAccess(false);
    settings.setBlockNetworkLoads(true);
    settings.setCacheMode(WebSettings.LOAD_NO_CACHE);
    settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
    settings.setSupportMultipleWindows(false);
    CookieManager.getInstance().setAcceptCookie(false);
    web.setWebViewClient(new LocalContent());
    web.setWebChromeClient(
        new WebChromeClient() {
          @Override
          public boolean onShowFileChooser(
              WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
            if (selected != null) selected.onReceiveValue(null);
            selected = callback;
            Intent open =
                new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("*/*");
            try {
              startActivityForResult(open, OPEN);
            } catch (ActivityNotFoundException e) {
              selected = null;
              callback.onReceiveValue(null);
              message("No file picker available");
            }
            return true;
          }
        });
    // Only the bundled page may load. Never expose this bridge to remote documents.
    web.addJavascriptInterface(new Device(), "PalmstayDevice");
    web.loadUrl(ORIGIN + "/");
  }

  private static String mime(String path) {
    if (path.equals("index.html")) return "text/html";
    if (path.endsWith(".js")) return "application/javascript";
    if (path.endsWith(".css")) return "text/css";
    if (path.endsWith(".webp")) return "image/webp";
    if (path.endsWith(".png")) return "image/png";
    if (path.endsWith(".svg")) return "image/svg+xml";
    if (path.endsWith(".woff2")) return "font/woff2";
    if (path.endsWith(".webmanifest")) return "application/manifest+json";
    return null;
  }

  private final class LocalContent extends WebViewClient {
    @Override
    public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
      // App navigation is handled inside React. Block document changes and external intents.
      return true;
    }

    @Override
    public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
      Uri uri = request.getUrl();
      String path = uri.getPath();
      if ("GET".equals(request.getMethod())
          && "https".equals(uri.getScheme())
          && "appassets.androidplatform.net".equals(uri.getAuthority())
          && path != null
          && path.matches("/[A-Za-z0-9._/-]*")
          && !path.contains("..")) {
        String name = path.equals("/") ? "index.html" : path.substring(1);
        String type = mime(name);
        if (type != null && (!request.isForMainFrame() || name.equals("index.html"))) {
          try {
            return new WebResourceResponse(
                type,
                null,
                200,
                "OK",
                Collections.singletonMap(
                    "Content-Security-Policy",
                    "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; "
                        + "img-src 'self' data:; frame-src 'none'; object-src 'none'; "
                        + "base-uri 'none'; form-action 'none'; connect-src 'none'"),
                getAssets().open("www/" + name));
          } catch (IOException ignored) {
            /* Finish with the same local 404. */
          }
        }
      }
      return new WebResourceResponse(
          "text/plain",
          "UTF-8",
          404,
          "Not Found",
          Collections.emptyMap(),
          new ByteArrayInputStream(new byte[0]));
    }
  }

  private void message(String text) {
    Toast.makeText(getApplicationContext(), text, Toast.LENGTH_SHORT).show();
  }

  private final class Device {
    // Short transfers avoid IPC limits for larger JSON backups.
    private StringBuilder data;
    private final Storage store = new Storage(MainActivity.this);
    private volatile String loaded;

    private void finish(int id, int result, String note) {
      runOnUiThread(
          () -> {
            if (isDestroyed()) return;
            if (note != null) message(note);
            web.evaluateJavascript("window.PalmstayResult?.(" + id + "," + result + ")", null);
          });
    }

    @JavascriptInterface
    public void readHotel(boolean previous, int id) {
      disk.execute(
          () -> {
            try {
              if (!store.exists()) {
                finish(id, -1, null);
                return;
              }
              Hotel hotel = previous ? store.snapshot(1) : store.load();
              loaded = new String(Json.encode(hotel), StandardCharsets.UTF_8);
              finish(
                  id,
                  loaded.length(),
                  previous
                      ? null
                      : store.warning != null
                          ? store.warning
                          : store.recovered ? "Restored from local recovery copy" : null);
            } catch (Exception e) {
              finish(id, -2, null);
            }
          });
    }

    @JavascriptInterface
    public String readPart(int offset) {
      String source = loaded;
      if (source == null || offset < 0 || offset >= source.length()) return "";
      int end = Math.min(offset + 32768, source.length());
      if (end < source.length() && Character.isHighSurrogate(source.charAt(end - 1))) end--;
      if (end == source.length()) loaded = null;
      return source.substring(offset, end);
    }

    @JavascriptInterface
    public void saveHotel(int id) {
      if (data == null) {
        finish(id, -2, null);
        return;
      }
      String json = data.toString();
      data = null;
      disk.execute(
          () -> {
            try {
              store.save(Json.decode(json.getBytes(StandardCharsets.UTF_8)));
              finish(id, 0, store.warning);
            } catch (Exception e) {
              finish(id, -2, null);
            }
          });
    }

    @JavascriptInterface
    public void beginBackup() {
      data = new StringBuilder();
    }

    @JavascriptInterface
    public boolean appendBackup(String part) {
      if (data == null
          || part == null
          || part.length() > 65536
          || data.length() + part.length() > 32 * 1024 * 1024) {
        data = null;
        return false;
      }
      data.append(part);
      return true;
    }

    @JavascriptInterface
    public void saveBackup() {
      if (data == null || data.length() == 0) return;
      String json = data.toString();
      data = null;
      runOnUiThread(
          () -> {
            if (pending != null || isDestroyed()) return;
            pending = json;
            String day = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
            Intent save =
                new Intent(Intent.ACTION_CREATE_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("application/json")
                    .putExtra(Intent.EXTRA_TITLE, "palmstay-" + day + ".json");
            try {
              startActivityForResult(save, SAVE);
            } catch (ActivityNotFoundException e) {
              pending = null;
              message("No file picker available");
            }
          });
    }

    @JavascriptInterface
    public void printQuote() {
      runOnUiThread(
          () -> {
            PrintManager printer = getSystemService(PrintManager.class);
            if (printer == null) {
              message("Printing unavailable");
              return;
            }
            printer.print("Palmstay", web.createPrintDocumentAdapter("Palmstay"), null);
          });
    }

    @JavascriptInterface
    public void copyQuote(String text) {
      if (text == null || text.length() > 4096) return;
      runOnUiThread(
          () ->
              getSystemService(ClipboardManager.class)
                  .setPrimaryClip(ClipData.newPlainText("Palmstay", text)));
    }
  }

  @Override
  protected void onActivityResult(int code, int result, Intent data) {
    super.onActivityResult(code, result, data);
    Uri uri = result == RESULT_OK && data != null ? data.getData() : null;
    if (uri != null && !"content".equals(uri.getScheme())) uri = null;
    if (code == OPEN && selected != null) {
      selected.onReceiveValue(uri == null ? null : new Uri[] {uri});
      selected = null;
    } else if (code == SAVE) {
      final String json = pending;
      final Uri target = uri;
      pending = null;
      if (target == null) return;
      if (json == null) {
        message("Export interrupted. Please retry.");
        return;
      }
      new Thread(
              () -> {
                try {
                  try (OutputStream out = getContentResolver().openOutputStream(target, "wt")) {
                    if (out == null) throw new IOException();
                    out.write(json.getBytes(StandardCharsets.UTF_8));
                  }
                  runOnUiThread(() -> message("Backup saved"));
                } catch (IOException | RuntimeException e) {
                  runOnUiThread(() -> message("Could not save backup"));
                }
              })
          .start();
    }
  }

  @Override
  public void onBackPressed() {
    back();
  }

  private void back() {
    web.evaluateJavascript(
        "(() => {"
            + "const d = Array.from(document.querySelectorAll('dialog[open]')).pop();"
            + "if(d){d.querySelector('button[aria-label=Close]').click();return true;}"
            + "const date = document.querySelector('.date-button[aria-expanded=true]');"
            + "if(date){date.click();return true;}return false;})()",
        handled -> {
          if (!"true".equals(handled)) moveTaskToBack(true);
        });
  }

  @Override
  protected void onDestroy() {
    if (selected != null) selected.onReceiveValue(null);
    web.removeJavascriptInterface("PalmstayDevice");
    web.destroy();
    super.onDestroy();
  }
}
