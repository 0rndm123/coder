package pt.nm.codereader;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.graphics.Rect;
import android.net.Uri;
import androidx.exifinterface.media.ExifInterface;
import com.google.mlkit.vision.barcode.BarcodeScanner;
import com.google.mlkit.vision.barcode.BarcodeScanning;
import com.google.mlkit.vision.barcode.common.Barcode;
import com.google.mlkit.vision.common.InputImage;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Searches for barcodes in a selected image using a whole-image pass followed
 * by overlapping crops. Crops preserve the pixels of a small printed code
 * that would otherwise be downscaled with the rest of the photograph.
 */
final class ImageCodeScanner {
    interface Callback {
        void onProgress(int pass, int total);
        void onComplete(List<Result> results);
        void onError(Exception error);
    }
    static final class Result {
        final String value;
        final int format;
        Result(String value, int format) {
            this.value = value;
            this.format = format;
        }
    }

    private final Context context;
    private final BarcodeScanner barcodeScanner = BarcodeScanning.getClient();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final LinkedHashMap<String, Result> found = new LinkedHashMap<>();
    private Bitmap source;
    private boolean closed;

    ImageCodeScanner(Context context) {
        this.context = context.getApplicationContext();
    }

    void scan(Uri uri, Callback callback) {
        executor.execute(() -> {
            try {
                Bitmap bitmap = loadOrientedBitmap(uri);
                if (closed) {
                    bitmap.recycle();
                    return;
                }
                source = bitmap;
                android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
                main.post(() -> scanPass(0, callback));
            } catch (Exception e) {
                android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
                main.post(() -> {
                    if (!closed) callback.onError(e);
                });
            }
        });
    }

    // Whole image, four overlapping quadrants, central crop and two strips.
    // These passes cover codes close to edges as well as centered symbols.
    private static final float[][] REGIONS = {
        {0f, 0f, 1f, 1f},
        {0f, 0f, .60f, .60f},
        {.40f, 0f, 1f, .60f},
        {0f, .40f, .60f, 1f},
        {.40f, .40f, 1f, 1f},
        {.20f, .20f, .80f, .80f},
        {0f, .20f, 1f, .80f},
        {.20f, 0f, .80f, 1f}
    };

    private void scanPass(int index, Callback callback) {
        if (closed || source == null) return;
        if (index >= REGIONS.length) {
            List<Result> result = new ArrayList<>(found.values());
            recycleSource();
            callback.onComplete(result);
            return;
        }
        callback.onProgress(index + 1, REGIONS.length);
        float[] r = REGIONS[index];
        int w = source.getWidth(), h = source.getHeight();
        int left = Math.min(w - 1, Math.max(0, Math.round(r[0] * w)));
        int top = Math.min(h - 1, Math.max(0, Math.round(r[1] * h)));
        int right = Math.max(left + 1, Math.min(w, Math.round(r[2] * w)));
        int bottom = Math.max(top + 1, Math.min(h, Math.round(r[3] * h)));
        Bitmap crop = Bitmap.createBitmap(source, left, top, right - left, bottom - top);
        // Keep enough detail for a tiny Data Matrix without feeding a 12 MP
        // photograph into every ML Kit invocation.
        int maxDimension = index == 0 ? 2400 : 2100;
        int longest = Math.max(crop.getWidth(), crop.getHeight());
        if (longest > maxDimension) {
            float scale = (float) maxDimension / longest;
            Bitmap scaled = Bitmap.createScaledBitmap(crop,
                Math.max(1, Math.round(crop.getWidth() * scale)),
                Math.max(1, Math.round(crop.getHeight() * scale)), true);
            if (scaled != crop && crop != source) crop.recycle();
            crop = scaled;
        }
        final Bitmap frame = crop;
        barcodeScanner.process(InputImage.fromBitmap(frame, 0))
            .addOnSuccessListener(barcodes -> {
                for (Barcode barcode : barcodes) {
                    String value = barcode.getRawValue();
                    if (value != null && !value.isEmpty()) {
                        String key = barcode.getFormat() + "|" + value;
                        found.putIfAbsent(key, new Result(value, barcode.getFormat()));
                    }
                }
            })
            .addOnFailureListener(error ->
                android.util.Log.w("ImageCodeScanner", "Decode pass " + index + " failed", error))
            .addOnCompleteListener(task -> {
                if (frame != source && !frame.isRecycled()) frame.recycle();
                // Continue all passes: one photograph can contain multiple codes.
                scanPass(index + 1, callback);
            });
    }

    private Bitmap loadOrientedBitmap(Uri uri) throws Exception {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream stream = context.getContentResolver().openInputStream(uri)) {
            if (stream == null) throw new IllegalStateException("Imagem inacessível");
            BitmapFactory.decodeStream(stream, null, bounds);
        }
        if (bounds.outWidth < 1 || bounds.outHeight < 1)
            throw new IllegalArgumentException("Imagem inválida ou formato não suportado");
        // Maximum decoded dimension ~4096, avoiding unbounded memory on 50MP images.
        int sample = 1;
        while (Math.max(bounds.outWidth / sample, bounds.outHeight / sample) > 4096) sample *= 2;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sample;
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap bitmap;
        try (InputStream stream = context.getContentResolver().openInputStream(uri)) {
            if (stream == null) throw new IllegalStateException("Imagem inacessível");
            bitmap = BitmapFactory.decodeStream(stream, null, options);
        }
        if (bitmap == null) throw new IllegalArgumentException("Imagem não descodificável");
        int orientation = ExifInterface.ORIENTATION_NORMAL;
        try (InputStream stream = context.getContentResolver().openInputStream(uri)) {
            if (stream != null)
                orientation = new ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
        } catch (Exception e) {
            android.util.Log.w("ImageCodeScanner", "EXIF unavailable", e);
        }
        Matrix matrix = new Matrix();
        switch (orientation) {
            case ExifInterface.ORIENTATION_ROTATE_90: matrix.postRotate(90); break;
            case ExifInterface.ORIENTATION_ROTATE_180: matrix.postRotate(180); break;
            case ExifInterface.ORIENTATION_ROTATE_270: matrix.postRotate(270); break;
            case ExifInterface.ORIENTATION_FLIP_HORIZONTAL: matrix.postScale(-1, 1); break;
            case ExifInterface.ORIENTATION_FLIP_VERTICAL: matrix.postScale(1, -1); break;
            case ExifInterface.ORIENTATION_TRANSPOSE: matrix.postRotate(90); matrix.postScale(-1, 1); break;
            case ExifInterface.ORIENTATION_TRANSVERSE: matrix.postRotate(270); matrix.postScale(-1, 1); break;
            default: break;
        }
        if (!matrix.isIdentity()) {
            Bitmap oriented = Bitmap.createBitmap(bitmap, 0, 0,
                bitmap.getWidth(), bitmap.getHeight(), matrix, true);
            if (oriented != bitmap) bitmap.recycle();
            bitmap = oriented;
        }
        return bitmap;
    }

    private void recycleSource() {
        if (source != null && !source.isRecycled()) source.recycle();
        source = null;
    }

    void close() {
        closed = true;
        barcodeScanner.close();
        executor.shutdownNow();
        recycleSource();
    }
}
