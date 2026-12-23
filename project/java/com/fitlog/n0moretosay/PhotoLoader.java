package com.fitlog.n0moretosay;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.LruCache;
import android.widget.ImageView;

import org.json.JSONObject;

import java.io.File;

/** Async photo decoder with size-aware memory caching and stale-view protection. */
final class PhotoLoader {
    private static final int CACHE_KB = (int) Math.min(24 * 1024L,
            Runtime.getRuntime().maxMemory() / 1024L / 8L);
    private static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>(CACHE_KB) {
        @Override protected int sizeOf(String key, Bitmap value) {
            return Math.max(1, value.getByteCount() / 1024);
        }
    };

    static void load(ImageView target, JSONObject photo, int maxPx) {
        if (target == null || photo == null) return;
        String id = photo.optString("id");
        String ext = photo.optString("ext", "jpg");
        String key = id + "." + ext + "@" + maxPx;
        target.setTag(key);
        Bitmap cached = CACHE.get(key);
        if (cached != null && !cached.isRecycled()) {
            target.setImageBitmap(cached);
            return;
        }
        target.setImageDrawable(null);
        AppExecutors.io(() -> {
            Bitmap bitmap = decode(Store.photoFile(id, ext), maxPx);
            if (bitmap != null) CACHE.put(key, bitmap);
            AppExecutors.main(() -> {
                if (key.equals(target.getTag()) && bitmap != null) target.setImageBitmap(bitmap);
            });
        });
    }

    static void invalidate(JSONObject photo) {
        if (photo == null) return;
        String prefix = photo.optString("id") + "." + photo.optString("ext", "jpg") + "@";
        for (String key : CACHE.snapshot().keySet()) if (key.startsWith(prefix)) CACHE.remove(key);
    }

    private static Bitmap decode(File file, int maxPx) {
        if (file == null || !file.isFile() || maxPx <= 0) return null;
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
        int sample = 1;
        while (bounds.outWidth / sample > maxPx * 2 || bounds.outHeight / sample > maxPx * 2) sample *= 2;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sample;
        options.inPreferredConfig = Bitmap.Config.RGB_565;
        return BitmapFactory.decodeFile(file.getAbsolutePath(), options);
    }

    private PhotoLoader() {}
}
