package com.sba.routeengine.search;

import java.io.BufferedReader;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

/**
 * Loader of a saved rate projection. Verifies the source SHA-256 before reading, uses the header
 * names as the contract, and reports the file, line and field of every malformed value.
 *
 * <p>Missing columns {@code client_id} and {@code is_agent} must be supplied by an explicit
 * {@link MissingColumns} policy. NULL-able rate fields stay {@code null} so the SQL three-valued
 * comparisons can reject them at the step that owns the predicate.
 */
public final class RateCsvLoader {

    private static final List<String> REQUIRED = List.of(
            "id", "date_from", "date_to", "place_from", "place_to", "delivery_type", "unit_type",
            "charterer_id", "transporter_id", "place_across", "place_from_ext_id", "place_to_ext_id",
            "is_alarm");

    private RateCsvLoader() {
    }

    public static RateSet load(Path path, String expectedSha256, MissingColumns missingColumns) {
        String actual = sha256(path);
        if (expectedSha256 == null || !actual.equalsIgnoreCase(expectedSha256)) {
            throw new RateSourceException(path + ": SHA-256 mismatch, expected " + expectedSha256
                    + ", got " + actual);
        }
        try (BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            String headerLine = reader.readLine();
            if (headerLine == null) {
                throw new RateSourceException(path + ": empty rate source");
            }
            List<String> header = parseLine(headerLine);
            Map<String, Integer> column = new HashMap<>();
            for (int i = 0; i < header.size(); i++) {
                column.put(header.get(i), i);
            }
            for (String name : REQUIRED) {
                if (!column.containsKey(name)) {
                    throw new RateSourceException(path + ": missing required column " + name);
                }
            }
            if (!column.containsKey("client_id") && (missingColumns == null
                    || missingColumns.clientId() == null)) {
                throw new RateSourceException(path + ": missing required column client_id; "
                        + "an explicit MissingColumns policy is required");
            }
            if (!column.containsKey("is_agent") && (missingColumns == null
                    || missingColumns.isAgent() == null)) {
                throw new RateSourceException(path + ": missing required column is_agent; "
                        + "an explicit MissingColumns policy is required");
            }
            if (!column.containsKey("condition_id") && (missingColumns == null
                    || missingColumns.conditionId() == null)) {
                throw new RateSourceException(path + ": missing required column condition_id; "
                        + "an explicit MissingColumns policy is required");
            }

            List<Rate> rates = new ArrayList<>();
            int nextLine = 2;
            while (true) {
                String first = reader.readLine();
                if (first == null) {
                    break;
                }
                int startLine = nextLine++;
                StringBuilder record = new StringBuilder(first);
                while (countQuotes(record) % 2 != 0) {
                    String continuation = reader.readLine();
                    if (continuation == null) {
                        throw new RateSourceException(path + ": line " + startLine
                                + ": unterminated quoted field");
                    }
                    nextLine++;
                    record.append('\n').append(continuation);
                }
                if (record.isEmpty()) {
                    continue;
                }
                rates.add(parseRow(path, startLine, parseLine(record.toString()), column, missingColumns));
            }
            return RateSet.of(rates);
        } catch (IOException e) {
            throw new RateSourceException(path + ": cannot read rate source: " + e.getMessage());
        }
    }

    public static String sha256(Path path) {
        try (var input = Files.newInputStream(path)) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[1 << 16];
            int read;
            while ((read = input.read(buffer)) >= 0) {
                digest.update(buffer, 0, read);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (Exception e) {
            throw new RateSourceException(path + ": cannot hash rate source: " + e.getMessage());
        }
    }

    /** Splits one quoted semicolon-separated line. Package-private for the reference-tree reader. */
    static List<String> parseLine(String line) {
        List<String> fields = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char character = line.charAt(i);
            if (quoted) {
                if (character == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        current.append('"');
                        i++;
                    } else {
                        quoted = false;
                    }
                } else {
                    current.append(character);
                }
            } else if (character == '"') {
                quoted = true;
            } else if (character == ';') {
                fields.add(current.toString());
                current.setLength(0);
            } else {
                current.append(character);
            }
        }
        if (quoted) {
            throw new RateSourceException("unterminated quoted field");
        }
        fields.add(current.toString());
        return fields;
    }

    private static Rate parseRow(Path path, int line, List<String> fields,
            Map<String, Integer> column, MissingColumns missing) {
        return new Rate(
                requiredInt(path, line, fields, column, "id"),
                requiredInt(path, line, fields, column, "delivery_type"),
                requiredInt(path, line, fields, column, "place_from"),
                requiredInt(path, line, fields, column, "place_to"),
                nullableInt(path, line, fields, column, "place_from_ext_id"),
                nullableInt(path, line, fields, column, "place_to_ext_id"),
                nullableInt(path, line, fields, column, "place_across"),
                nullableDate(path, line, fields, column, "date_from"),
                nullableDate(path, line, fields, column, "date_to"),
                requiredInt(path, line, fields, column, "unit_type"),
                nullableInt(path, line, fields, column, "is_alarm"),
                nullableInt(path, line, fields, column, "charterer_id"),
                nullableInt(path, line, fields, column, "transporter_id"),
                clientId(path, line, fields, column, missing),
                isAgent(path, line, fields, column, missing),
                conditionId(path, line, fields, column, missing),
                nullableDecimal(path, line, fields, column, "summa"),
                nullableInt(path, line, fields, column, "currency_id"),
                nullableString(path, line, fields, column, "cur_code"));
    }

    private static String value(Path path, int line, List<String> fields,
            Map<String, Integer> column, String name) {
        Integer index = column.get(name);
        if (index == null) {
            return null;
        }
        if (index >= fields.size()) {
            throw new RateSourceException(path + ": line " + line + ": field " + name
                    + ": expected " + column.size() + " fields, got " + fields.size());
        }
        return fields.get(index);
    }

    private static int requiredInt(Path path, int line, List<String> fields,
            Map<String, Integer> column, String name) {
        String text = value(path, line, fields, column, name);
        if (text == null || text.isEmpty()) {
            throw new RateSourceException(path + ": line " + line + ": field " + name
                    + ": a value is required");
        }
        return parseInt(path, line, name, text);
    }

    private static Integer nullableInt(Path path, int line, List<String> fields,
            Map<String, Integer> column, String name) {
        String text = value(path, line, fields, column, name);
        return text == null || text.isEmpty() ? null : parseInt(path, line, name, text);
    }

    private static LocalDate nullableDate(Path path, int line, List<String> fields,
            Map<String, Integer> column, String name) {
        String text = value(path, line, fields, column, name);
        if (text == null || text.isEmpty()) {
            return null;
        }
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException e) {
            throw new RateSourceException(path + ": line " + line + ": field " + name
                    + ": invalid date '" + text + "'");
        }
    }

    private static BigDecimal nullableDecimal(Path path, int line, List<String> fields,
            Map<String, Integer> column, String name) {
        String text = value(path, line, fields, column, name);
        if (text == null || text.isEmpty()) {
            return null;
        }
        try {
            return new BigDecimal(text);
        } catch (NumberFormatException e) {
            throw new RateSourceException(path + ": line " + line + ": field " + name
                    + ": invalid decimal '" + text + "'");
        }
    }

    private static String nullableString(Path path, int line, List<String> fields,
            Map<String, Integer> column, String name) {
        String text = value(path, line, fields, column, name);
        return text == null || text.isEmpty() ? null : text;
    }

    private static int countQuotes(CharSequence text) {
        int count = 0;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '"') {
                count++;
            }
        }
        return count;
    }

    private static Integer clientId(Path path, int line, List<String> fields,
            Map<String, Integer> column, MissingColumns missing) {
        if (!column.containsKey("client_id")) {
            return missing.clientId();
        }
        String text = value(path, line, fields, column, "client_id");
        if (text == null || text.isEmpty()) {
            return missing == null ? null : missing.clientId();
        }
        return parseInt(path, line, "client_id", text);
    }

    private static boolean isAgent(Path path, int line, List<String> fields,
            Map<String, Integer> column, MissingColumns missing) {
        if (!column.containsKey("is_agent")) {
            return Boolean.TRUE.equals(missing.isAgent());
        }
        String text = value(path, line, fields, column, "is_agent");
        if (text == null || text.isEmpty()) {
            if (missing != null && missing.isAgent() != null) {
                return missing.isAgent();
            }
            throw new RateSourceException(path + ": line " + line + ": field is_agent"
                    + ": a value is required");
        }
        if ("1".equals(text) || "true".equalsIgnoreCase(text)) {
            return true;
        }
        if ("0".equals(text) || "false".equalsIgnoreCase(text)) {
            return false;
        }
        throw new RateSourceException(path + ": line " + line + ": field is_agent"
                + ": expected 0, 1, true or false, got '" + text + "'");
    }

    private static Integer conditionId(Path path, int line, List<String> fields,
            Map<String, Integer> column, MissingColumns missing) {
        if (!column.containsKey("condition_id")) {
            return missing.conditionId();
        }
        String text = value(path, line, fields, column, "condition_id");
        if (text == null || text.isEmpty()) {
            return missing == null ? null : missing.conditionId();
        }
        return parseInt(path, line, "condition_id", text);
    }

    private static int parseInt(Path path, int line, String name, String text) {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            throw new RateSourceException(path + ": line " + line + ": field " + name
                    + ": invalid integer '" + text + "'");
        }
    }
}
