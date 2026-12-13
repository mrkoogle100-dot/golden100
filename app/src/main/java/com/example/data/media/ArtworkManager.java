package com.example.data.media;

import android.content.ContentUris;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.LruCache;
import android.util.Size;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.R;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.security.MessageDigest;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Strictly local album artwork loader with background decoding, resizing,
 * LRU memory cache, and disk cache. Never accesses network.
 */
public class ArtworkManager {

    private static volatile ArtworkManager instance;

    private final Context appContext;
    private final File diskCacheDir;
    private final LruCache<String, Bitmap> memoryCache;
    private final ExecutorService executor = Executors.newFixedThreadPool(3);
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Map<ImageView, Future<?>> activeRequests = new WeakHashMap<>();

    private ArtworkManager(@NonNull Context context) {
        this.appContext = context.getApplicationContext();
        this.diskCacheDir = new File(appContext.getCacheDir(), "aurum_artwork");
        if (!diskCacheDir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            diskCacheDir.mkdirs();
        }
        int maxMemoryKb = (int) (Runtime.getRuntime().maxMemory() / 1024);
        int cacheSizeKb = Math.max(4096, maxMemoryKb / 8);
        this.memoryCache = new LruCache<String, Bitmap>(cacheSizeKb) {
            @Override
            protected int sizeOf(String key, Bitmap value) {
                return value.getByteCount() / 1024;
            }
        };
    }

    public static ArtworkManager getInstance(@NonNull Context context) {
        if (instance == null) {
            synchronized (ArtworkManager.class) {
                if (instance == null) {
                    instance = new ArtworkManager(context);
                }
            }
        }
        return instance;
    }

    public void loadArtwork(@NonNull ImageView imageView, @Nullable String contentUri, long albumId, int targetPx) {
        cancelRequest(imageView);
        if ((contentUri == null || contentUri.isEmpty()) && albumId <= 0) {
            showPlaceholder(imageView);
            return;
        }
        String cacheKey = buildKey(contentUri, albumId, targetPx);
        imageView.setTag(R.id.tag_artwork_key, cacheKey);

        Bitmap mem = memoryCache.get(cacheKey);
        if (mem != null && !mem.isRecycled()) {
            imageView.setImageBitmap(mem);
            imageView.setScaleType(ImageView.ScaleType.CENTER_CROP);
            return;
        }

        showPlaceholder(imageView);
        WeakReference<ImageView> ref = new WeakReference<>(imageView);
        Future<?> future = executor.submit(() -> {
            Bitmap bmp = loadBitmapSync(contentUri, albumId, targetPx, cacheKey);
            mainHandler.post(() -> {
                ImageView view = ref.get();
                if (view == null) return;
                Object tag = view.getTag(R.id.tag_artwork_key);
                if (!cacheKey.equals(tag)) return;
                if (bmp != null && !bmp.isRecycled()) {
                    view.setAlpha(0.65f);
                    view.setImageBitmap(bmp);
                    view.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    view.animate().alpha(1f).setDuration(180).start();
                } else {
                    showPlaceholder(view);
                }
            });
        });
        synchronized (activeRequests) {
            activeRequests.put(imageView, future);
        }
    }

    public void cancelRequest(@NonNull ImageView imageView) {
        synchronized (activeRequests) {
            Future<?> prev = activeRequests.remove(imageView);
            if (prev != null) {
                prev.cancel(false);
            }
        }
    }

    @Nullable
    public Bitmap loadBitmapSync(@Nullable String contentUri, long albumId, int targetPx) {
        return loadBitmapSync(contentUri, albumId, targetPx, buildKey(contentUri, albumId, targetPx));
    }

    @Nullable
    private Bitmap loadBitmapSync(@Nullable String contentUri, long albumId, int targetPx, @NonNull String cacheKey) {
        Bitmap mem = memoryCache.get(cacheKey);
        if (mem != null && !mem.isRecycled()) {
            return mem;
        }

        File diskFile = new File(diskCacheDir, hashKey(cacheKey) + ".jpg");
        if (diskFile.exists() && diskFile.length() > 0) {
            Bitmap fromDisk = decodeSampledFile(diskFile.getAbsolutePath(), targetPx);
            if (fromDisk != null) {
                memoryCache.put(cacheKey, fromDisk);
                return fromDisk;
            }
        }

        Bitmap extracted = null;
        if (contentUri != null && !contentUri.isEmpty()) {
            extracted = extractFromAudioUri(Uri.parse(contentUri), targetPx);
        }
        if (extracted == null && albumId > 0) {
            extracted = extractFromMediaStoreAlbum(albumId, targetPx);
        }

        if (extracted != null) {
            memoryCache.put(cacheKey, extracted);
            saveToDiskCache(diskFile, extracted);
        }
        return extracted;
    }

    @Nullable
    private Bitmap extractFromAudioUri(@NonNull Uri uri, int targetPx) {
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            retriever.setDataSource(appContext, uri);
            byte[] data = retriever.getEmbeddedPicture();
            if (data != null && data.length > 0) {
                return decodeSampledBytes(data, targetPx);
            }
        } catch (Throwable ignored) {
            // Corrupt or unsupported metadata should never crash the app
        } finally {
            try {
                retriever.release();
            } catch (Throwable ignored) {}
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                return appContext.getContentResolver().loadThumbnail(uri, new Size(targetPx, targetPx), null);
            } catch (Throwable ignored) {}
        }
        return null;
    }

    @Nullable
    private Bitmap extractFromMediaStoreAlbum(long albumId, int targetPx) {
        Uri albumArtUri = ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), albumId);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                Uri mediaAlbumUri = ContentUris.withAppendedId(MediaStore.Audio.Albums.EXTERNAL_CONTENT_URI, albumId);
                return appContext.getContentResolver().loadThumbnail(mediaAlbumUri, new Size(targetPx, targetPx), null);
            } catch (Throwable ignored) {}
        }
        try (InputStream is = appContext.getContentResolver().openInputStream(albumArtUri)) {
            if (is != null) {
                byte[] bytes = readAllBytes(is);
                return decodeSampledBytes(bytes, targetPx);
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private void showPlaceholder(@NonNull ImageView imageView) {
        imageView.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        imageView.setImageResource(R.drawable.ic_music_note_gold);
    }

    public long getCacheSizeBytes() {
        long total = 0L;
        File[] files = diskCacheDir.listFiles();
        if (files != null) {
            for (File f : files) {
                total += f.length();
            }
        }
        return total;
    }

    public void clearArtworkCache() {
        memoryCache.evictAll();
        executor.execute(() -> {
            File[] files = diskCacheDir.listFiles();
            if (files != null) {
                for (File f : files) {
                    //noinspection ResultOfMethodCallIgnored
                    f.delete();
                }
            }
        });
    }

    @Nullable
    private static Bitmap decodeSampledBytes(@NonNull byte[] data, int targetPx) {
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data, 0, data.length, opts);
        opts.inSampleSize = calculateInSampleSize(opts, targetPx, targetPx);
        opts.inJustDecodeBounds = false;
        opts.inPreferredConfig = Bitmap.Config.RGB_565;
        return BitmapFactory.decodeByteArray(data, 0, data.length, opts);
    }

    @Nullable
    private static Bitmap decodeSampledFile(@NonNull String path, int targetPx) {
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, opts);
        opts.inSampleSize = calculateInSampleSize(opts, targetPx, targetPx);
        opts.inJustDecodeBounds = false;
        opts.inPreferredConfig = Bitmap.Config.RGB_565;
        return BitmapFactory.decodeFile(path, opts);
    }

    private static int calculateInSampleSize(@NonNull BitmapFactory.Options options, int reqWidth, int reqHeight) {
        int height = options.outHeight;
        int width = options.outWidth;
        int inSampleSize = 1;
        if (height > reqHeight || width > reqWidth) {
            int halfHeight = height / 2;
            int halfWidth = width / 2;
            while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
                inSampleSize *= 2;
            }
        }
        return Math.max(1, inSampleSize);
    }

    private static void saveToDiskCache(@NonNull File file, @NonNull Bitmap bitmap) {
        try (FileOutputStream fos = new FileOutputStream(file)) {
            bitmap.compress(Bitmap.CompressFormat.JPEG, 86, fos);
        } catch (Throwable ignored) {}
    }

    private static byte[] readAllBytes(@NonNull InputStream is) throws Exception {
        byte[] buffer = new byte[8192];
        java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
        int n;
        while ((n = is.read(buffer)) != -1) {
            baos.write(buffer, 0, n);
        }
        return baos.toByteArray();
    }

    @NonNull
    private static String buildKey(@Nullable String uri, long albumId, int targetPx) {
        int bucket = targetPx > 280 ? 512 : 192;
        return (uri != null ? uri : "") + "|" + albumId + "|" + bucket;
    }

    @NonNull
    private static String hashKey(@NonNull String key) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(key.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            return String.valueOf(key.hashCode());
        }
    }
}
