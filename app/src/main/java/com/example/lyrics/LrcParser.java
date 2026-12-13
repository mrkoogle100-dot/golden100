package com.example.lyrics;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses synchronized .lrc lyrics files and plain-text lyrics completely offline.
 */
public final class LrcParser {

    public static class LyricLine {
        public final long timestampMs;
        @NonNull
        public final String text;
        public final boolean isTimed;

        public LyricLine(long timestampMs, @NonNull String text, boolean isTimed) {
            this.timestampMs = timestampMs;
            this.text = text;
            this.isTimed = isTimed;
        }
    }

    private static final Pattern TIMESTAMP_PATTERN =
        Pattern.compile("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?\\]");

    private LrcParser() {}

    @NonNull
    public static List<LyricLine> parse(@NonNull String rawContent) {
        List<LyricLine> timedLines = new ArrayList<>();
        List<LyricLine> plainLines = new ArrayList<>();
        if (rawContent.trim().isEmpty()) {
            return Collections.emptyList();
        }

        String[] rawLines = rawContent.split("\\r?\\n");
        for (String line : rawLines) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) continue;

            Matcher matcher = TIMESTAMP_PATTERN.matcher(trimmed);
            List<Long> timestamps = new ArrayList<>();
            int lastEnd = 0;
            while (matcher.find()) {
                long minutes = parseLongSafe(matcher.group(1));
                long seconds = parseLongSafe(matcher.group(2));
                String fracStr = matcher.group(3);
                long millis = 0L;
                if (fracStr != null) {
                    if (fracStr.length() == 1) millis = parseLongSafe(fracStr) * 100L;
                    else if (fracStr.length() == 2) millis = parseLongSafe(fracStr) * 10L;
                    else millis = parseLongSafe(fracStr.substring(0, 3));
                }
                timestamps.add(minutes * 60_000L + seconds * 1_000L + millis);
                lastEnd = matcher.end();
            }

            if (!timestamps.isEmpty()) {
                String text = trimmed.substring(lastEnd).trim();
                if (!text.isEmpty()) {
                    for (Long ts : timestamps) {
                        timedLines.add(new LyricLine(ts, text, true));
                    }
                }
            } else if (!isMetadataTag(trimmed)) {
                plainLines.add(new LyricLine(-1L, trimmed, false));
            }
        }

        if (!timedLines.isEmpty()) {
            Collections.sort(timedLines, Comparator.comparingLong(a -> a.timestampMs));
            return timedLines;
        }
        return plainLines;
    }

    public static int findActiveLineIndex(@NonNull List<LyricLine> lines, long playbackPositionMs, long offsetMs) {
        if (lines.isEmpty() || !lines.get(0).isTimed) {
            return -1;
        }
        long adjustedPos = playbackPositionMs + offsetMs;
        int low = 0;
        int high = lines.size() - 1;
        int result = -1;
        while (low <= high) {
            int mid = (low + high) >>> 1;
            if (lines.get(mid).timestampMs <= adjustedPos) {
                result = mid;
                low = mid + 1;
            } else {
                high = mid - 1;
            }
        }
        return result;
    }

    private static boolean isMetadataTag(@NonNull String line) {
        return line.startsWith("[ti:") || line.startsWith("[ar:") || line.startsWith("[al:")
            || line.startsWith("[au:") || line.startsWith("[by:") || line.startsWith("[offset:")
            || line.startsWith("[re:") || line.startsWith("[ve:");
    }

    private static long parseLongSafe(@NonNull String s) {
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException e) {
            return 0L;
        }
    }
}
