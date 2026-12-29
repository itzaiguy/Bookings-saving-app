package com.itzaiguy.palmstay;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import java.io.*;
import java.nio.file.*;
import java.util.Arrays;

/** Only accessed on the single storage executor. JSON is authoritative. */
final class Storage {
  final File main;
  private final Context app;
  String warning;
  boolean recovered;

  Storage(Context context) {
    app = context.getApplicationContext();
    main = new File(app.getFilesDir(), "palmstay.json");
  }

  private static final String DB = "palmstay-recovery.db";

  private SQLiteDatabase open() {
    SQLiteDatabase db = app.openOrCreateDatabase(DB, Context.MODE_PRIVATE, null);
    db.execSQL(
        "CREATE TABLE IF NOT EXISTS copies(slot INTEGER,part INTEGER,bytes BLOB,PRIMARY"
            + " KEY(slot,part))");
    return db;
  }

  // Store short chunks to stay below Android CursorWindow row limits.
  private void mirror(byte[] bytes) {
    try (SQLiteDatabase db = open()) {
      db.beginTransaction();
      try {
        db.execSQL("DELETE FROM copies WHERE slot=1");
        db.execSQL("UPDATE copies SET slot=1 WHERE slot=0");
        for (int pos = 0; pos < bytes.length; pos += 131072) {
          byte[] part = Arrays.copyOfRange(bytes, pos, Math.min(pos + 131072, bytes.length));
          db.execSQL("INSERT INTO copies VALUES(0,?,?)", new Object[] {pos, part});
        }
        db.setTransactionSuccessful();
      } finally {
        db.endTransaction();
      }
    }
  }

  Hotel snapshot(int slot) throws IOException {
    try (SQLiteDatabase db = open();
        Cursor rows =
            db.rawQuery(
                "SELECT part,bytes FROM copies WHERE slot=? ORDER BY part",
                new String[] {String.valueOf(slot)})) {
      ByteArrayOutputStream buffer = new ByteArrayOutputStream();
      while (rows.moveToNext()) {
        if (rows.getInt(0) != buffer.size()) throw new IOException("Incomplete recovery copy.");
        byte[] part = rows.getBlob(1);
        if (buffer.size() + part.length > Hotel.LIMIT)
          throw new IOException("Recovery copy is too large.");
        buffer.write(part);
      }
      if (buffer.size() == 0) throw new IOException("No saved copy yet.");
      return Json.decode(buffer.toByteArray());
    } catch (RuntimeException e) {
      throw new IOException("Recovery storage unavailable.", e);
    }
  }

  private void write(byte[] data) throws IOException {
    File temp = new File(main.getParentFile(), "palmstay.tmp");
    try {
      try (FileOutputStream out = new FileOutputStream(temp)) {
        out.write(data);
        out.getFD().sync();
      }
      Files.move(
          temp.toPath(),
          main.toPath(),
          StandardCopyOption.ATOMIC_MOVE,
          StandardCopyOption.REPLACE_EXISTING);
    } finally {
      temp.delete();
    }
  }

  void save(Hotel value) throws Exception {
    byte[] bytes = Json.encode(value);
    write(bytes);
    warning = null;
    try {
      mirror(bytes);
    } catch (RuntimeException ex) {
      warning = "JSON saved. Recovery copy failed. Export a backup.";
    }
  }

  boolean exists() {
    return main.exists() || app.getDatabasePath(DB).exists();
  }

  Hotel load() throws IOException {
    warning = null;
    recovered = false;
    if (main.exists()) {
      try (FileInputStream input = new FileInputStream(main)) {
        return Json.decode(Json.read(input));
      } catch (IOException invalid) {
        /* Keep the damaged file until recovery succeeds. */
      }
    } else if (!app.getDatabasePath(DB).exists()) return new Hotel();
    for (int slot = 0; slot <= 1; slot++) {
      Hotel candidate;
      try {
        candidate = snapshot(slot);
      } catch (IOException e) {
        continue;
      }
      try {
        if (main.exists())
          Files.copy(
              main.toPath(),
              new File(main.getParentFile(), "palmstay.damaged").toPath(),
              StandardCopyOption.REPLACE_EXISTING);
        write(Json.encode(candidate));
      } catch (Exception e) {
        warning = "Recovery copy loaded. Export a backup before making changes.";
      }
      recovered = true;
      return candidate;
    }
    throw new IOException("Could not read saved data. Restore a backup to continue.");
  }
}
