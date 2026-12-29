package com.itzaiguy.palmstay;

import android.app.Activity;
import android.graphics.*;
import android.graphics.pdf.PdfDocument;
import android.os.*;
import android.print.*;
import android.text.*;
import java.io.*;

final class Receipt extends PrintDocumentAdapter {
  private final String content;

  private Receipt(String text) {
    content = text;
  }

  static void print(Activity activity, String text) {
    PrintManager system = activity.getSystemService(PrintManager.class);
    if (system != null) system.print("Palmstay", new Receipt(text), null);
  }

  @Override
  public void onLayout(
      PrintAttributes before,
      PrintAttributes after,
      CancellationSignal cancel,
      LayoutResultCallback result,
      Bundle extras) {
    if (cancel.isCanceled()) result.onLayoutCancelled();
    else
      result.onLayoutFinished(
          new PrintDocumentInfo.Builder("Palmstay.pdf")
              .setPageCount(1)
              .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
              .build(),
          true);
  }

  @Override
  public void onWrite(
      PageRange[] pages,
      ParcelFileDescriptor output,
      CancellationSignal cancel,
      WriteResultCallback result) {
    PdfDocument document = new PdfDocument();
    try (FileOutputStream file = new FileOutputStream(output.getFileDescriptor())) {
      if (cancel.isCanceled()) {
        result.onWriteCancelled();
        return;
      }
      PdfDocument.Page page =
          document.startPage(new PdfDocument.PageInfo.Builder(595, 842, 1).create());
      TextPaint ink = new TextPaint(Paint.ANTI_ALIAS_FLAG);
      ink.setTextSize(15);
      ink.setColor(Color.BLACK);
      StaticLayout layout =
          StaticLayout.Builder.obtain(content, 0, content.length(), ink, 505)
              .setLineSpacing(5, 1)
              .build();
      Canvas canvas = page.getCanvas();
      canvas.translate(45, 50);
      float scale = Math.min(1, 742f / layout.getHeight());
      canvas.scale(scale, scale);
      layout.draw(canvas);
      document.finishPage(page);
      document.writeTo(file);
      result.onWriteFinished(new PageRange[] {PageRange.ALL_PAGES});
    } catch (IOException e) {
      result.onWriteFailed("Could not print the quote.");
    } finally {
      document.close();
    }
  }
}
