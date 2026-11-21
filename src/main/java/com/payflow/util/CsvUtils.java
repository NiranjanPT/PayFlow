package com.payflow.util;

/**
 * Turns a value into one safe CSV field (RFC 4180 rules + spreadsheet safety).
 */
public final class CsvUtils {

    private CsvUtils() {
        // utility class: static methods only, never instantiated
    }

    public static String field(String value) {
        if (value == null) {
            return "";
        }
        String safe = value;
        // CSV / formula injection: Excel treats a cell starting with = + - @ as a
        // formula. A remark like =HYPERLINK("http://evil...") would become a live
        // link on the customer's computer. A leading apostrophe makes it plain text.
        if (!safe.isEmpty() && "=+-@\t\r".indexOf(safe.charAt(0)) >= 0) {
            safe = "'" + safe;
        }
        // A comma, quote or line break would break the row apart, so wrap the
        // field in quotes and double any quote inside it: He said "hi" -> "He said ""hi"""
        if (safe.contains(",") || safe.contains("\"") || safe.contains("\n") || safe.contains("\r")) {
            safe = "\"" + safe.replace("\"", "\"\"") + "\"";
        }
        return safe;
    }
}
