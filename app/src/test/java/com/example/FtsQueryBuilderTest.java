package com.example;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import androidx.sqlite.db.SupportSQLiteQuery;

import com.example.search.FtsQueryBuilder;

import org.junit.Test;

public class FtsQueryBuilderTest {

    @Test
    public void buildFtsMatchExpression_handlesApostrophesQuotesAndOperatorsSafely() {
        String expr = FtsQueryBuilder.buildFtsMatchExpression("Don't \"Stop\" - Rock'n'Roll (Live)*");
        assertTrue(expr.contains("\"Don\"*"));
        assertTrue(expr.contains("\"Stop\"*"));
        assertTrue(expr.contains("\"Rock\"*"));
        assertFalse(expr.contains("'"));
    }

    @Test
    public void buildFtsMatchExpression_quotesBooleanKeywords() {
        String expr = FtsQueryBuilder.buildFtsMatchExpression("OR AND NOT");
        assertEquals("\"OR\" \"AND\" \"NOT\"", expr);
    }

    @Test
    public void buildSongFtsQuery_usesParameterizedSql() {
        SupportSQLiteQuery q = FtsQueryBuilder.buildSongFtsQuery("'; DROP TABLE songs; --", 20, 0);
        String sql = q.getSql();
        assertFalse(sql.contains("DROP TABLE"));
        assertTrue(sql.contains("MATCH ?"));
        assertTrue(sql.contains("LIMIT ? OFFSET ?"));
    }
}
