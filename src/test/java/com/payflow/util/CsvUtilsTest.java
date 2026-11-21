package com.payflow.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CsvUtilsTest {

    @Test
    void plainTextIsUnchanged() {
        assertEquals("Dinner", CsvUtils.field("Dinner"));
    }

    @Test
    void nullBecomesAnEmptyField() {
        assertEquals("", CsvUtils.field(null));
    }

    @Test
    void commasAndQuotesAreEscaped() {
        assertEquals("\"Rent, November\"", CsvUtils.field("Rent, November"));
        assertEquals("\"He said \"\"hi\"\"\"", CsvUtils.field("He said \"hi\""));
        assertEquals("\"line1\nline2\"", CsvUtils.field("line1\nline2"));
    }

    @Test
    void formulasAreNeutralised() {
        assertEquals("'=1+1", CsvUtils.field("=1+1"));
        assertEquals("'@SUM(A1)", CsvUtils.field("@SUM(A1)"));
        // Both rules together: apostrophe first, then quoting because of the comma
        assertEquals("\"'=HYPERLINK(\"\"http://x\"\",\"\"click\"\")\"",
                CsvUtils.field("=HYPERLINK(\"http://x\",\"click\")"));
    }
}
