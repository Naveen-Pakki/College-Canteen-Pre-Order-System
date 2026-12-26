package com.pragati.canteen.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * RFC 4180-compliant CSV formatting and escaping utility for Admin report exports.
 */
public final class CsvExportUtil {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ISO_LOCAL_DATE;
    private static final DateTimeFormatter DATE_TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private CsvExportUtil() {
    }

    /**
     * Escapes a single CSV field according to RFC 4180 rules.
     * Wraps values containing commas, quotes, newlines, or leading/trailing spaces in double quotes,
     * doubling any embedded double-quote characters.
     */
    public static String escape(String value) {
        if (value == null) {
            return "";
        }
        String sanitized = neutralizeFormulaPrefix(value);
        boolean needsQuotes = sanitized.contains(",") ||
                sanitized.contains("\"") ||
                sanitized.contains("\n") ||
                sanitized.contains("\r") ||
                (!sanitized.isEmpty() && (Character.isWhitespace(sanitized.charAt(0)) ||
                        Character.isWhitespace(sanitized.charAt(sanitized.length() - 1))));

        if (needsQuotes) {
            return "\"" + sanitized.replace("\"", "\"\"") + "\"";
        }
        return sanitized;
    }

    private static String neutralizeFormulaPrefix(String value) {
        if (value.isEmpty()) {
            return value;
        }
        char first = value.charAt(0);
        if (first == '=' || first == '+' || first == '@' || first == '\t' || first == '\r') {
            return "'" + value;
        }
        // Prefix '-' only if not a plain negative number
        if (first == '-' && !value.matches("^-?\\d+(\\.\\d+)?$")) {
            return "'" + value;
        }
        return value;
    }

    public static String formatMoney(BigDecimal amount) {
        BigDecimal safe = amount != null ? amount : BigDecimal.ZERO;
        return safe.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    public static String formatDate(LocalDate date) {
        return date != null ? date.format(DATE_FMT) : "";
    }

    public static String formatDateTime(LocalDateTime dateTime) {
        return dateTime != null ? dateTime.format(DATE_TIME_FMT) : "";
    }

    public static void appendRow(StringBuilder sb, List<String> columns) {
        for (int i = 0; i < columns.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(escape(columns.get(i)));
        }
        sb.append("\r\n");
    }
}
