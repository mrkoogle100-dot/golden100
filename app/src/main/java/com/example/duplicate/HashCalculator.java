package com.example.duplicate;

import android.content.ContentResolver;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.InputStream;
import java.security.MessageDigest;

/**
 * Computes SHA-256 hashes for local audio streams on a background thread.
 */
public final class HashCalculator {

    private HashCalculator() {}

    @Nullable
    public static String sha256(@NonNull ContentResolver resolver, @NonNull Uri uri) {
        try (InputStream is = resolver.openInputStream(uri)) {
            if (is == null) return null;
            return sha256(is);
        } catch (Throwable t) {
            return null;
        }
    }

    @NonNull
    public static String sha256(@NonNull InputStream is) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] buffer = new byte[16 * 1024];
        int read;
        while ((read = is.read(buffer)) != -1) {
            digest.update(buffer, 0, read);
        }
        byte[] hash = digest.digest();
        StringBuilder hex = new StringBuilder(hash.length * 2);
        for (byte b : hash) {
            hex.append(String.format("%02x", b));
        }
        return hex.toString();
    }
}
