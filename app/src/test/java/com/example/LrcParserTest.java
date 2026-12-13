package com.example;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.lyrics.LrcParser;

import org.junit.Test;

import java.util.List;

public class LrcParserTest {

    @Test
    public void parse_timedLrcAndActiveLineWithOffset() {
        String lrc = "[ti:Golden Hour]\n"
            + "[00:05.00]Here comes the morning\n"
            + "[00:10.50][00:25.00]With a golden light\n"
            + "[00:15.00]Another chance to dream\n";

        List<LrcParser.LyricLine> lines = LrcParser.parse(lrc);
        assertEquals(4, lines.size());
        assertTrue(lines.get(0).isTimed);
        assertEquals(5000L, lines.get(0).timestampMs);
        assertEquals("Here comes the morning", lines.get(0).text);
        assertEquals(25000L, lines.get(3).timestampMs);

        // At 11.0s with 0ms offset -> line index 1 (10.5s)
        assertEquals(1, LrcParser.findActiveLineIndex(lines, 11_000L, 0L));
        // With -1000ms offset -> effective 10.0s -> line index 0 (5.0s)
        assertEquals(0, LrcParser.findActiveLineIndex(lines, 11_000L, -1_000L));
        // With +5000ms offset -> effective 16.0s -> line index 2 (15.0s)
        assertEquals(2, LrcParser.findActiveLineIndex(lines, 11_000L, 5_000L));
    }

    @Test
    public void parse_plainTextFallback() {
        String plain = "Line one\nLine two\n";
        List<LrcParser.LyricLine> lines = LrcParser.parse(plain);
        assertEquals(2, lines.size());
        assertFalse(lines.get(0).isTimed);
        assertEquals(-1, LrcParser.findActiveLineIndex(lines, 1000L, 0L));
    }
}
