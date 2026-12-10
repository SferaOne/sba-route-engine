package com.sba.routeengine.search;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Independent CSV reader of the TASK-004 verification. It deliberately does not call the production
 * loader or its line splitter: logical rows, quoted semicolons and embedded newlines are parsed here
 * from scratch. Tests only.
 */
final class Task004Csv {

    interface RowConsumer {
        void accept(Map<String, String> row);
    }

    private Task004Csv() {
    }

    static long count(Path path) throws IOException {
        return forEach(path, null);
    }

    static long forEach(Path path, RowConsumer consumer) throws IOException {
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            List<String> header = null;
            List<String> row = new ArrayList<>();
            StringBuilder field = new StringBuilder();
            boolean quoted = false;
            int pushback = -2;
            long count = 0;
            while (true) {
                int read = pushback != -2 ? pushback : reader.read();
                pushback = -2;
                if (read == -1) {
                    break;
                }
                char character = (char) read;
                if (quoted) {
                    if (character == '"') {
                        int next = reader.read();
                        if (next == '"') {
                            field.append('"');
                        } else {
                            quoted = false;
                            if (next != -1) {
                                pushback = next;
                            }
                        }
                    } else {
                        field.append(character);
                    }
                    continue;
                }
                if (character == '"') {
                    quoted = true;
                } else if (character == ';') {
                    row.add(field.toString());
                    field.setLength(0);
                } else if (character == '\n') {
                    row.add(field.toString());
                    field.setLength(0);
                    if (header == null) {
                        header = row;
                    } else if (!blank(row)) {
                        if (consumer != null) {
                            consumer.accept(map(header, row));
                        }
                        count++;
                    }
                    row = new ArrayList<>();
                } else if (character != '\r') {
                    field.append(character);
                }
            }
            if (quoted) {
                throw new IOException(path + ": unterminated quoted field");
            }
            if (!row.isEmpty() || field.length() > 0) {
                row.add(field.toString());
                if (header != null && !blank(row)) {
                    if (consumer != null) {
                        consumer.accept(map(header, row));
                    }
                    count++;
                }
            }
            return count;
        }
    }

    static Map<String, String> find(Path path, int id) throws IOException {
        List<Map<String, String>> found = new ArrayList<>();
        forEach(path, row -> {
            if (found.isEmpty() && String.valueOf(id).equals(row.get("id"))) {
                found.add(row);
            }
        });
        return found.isEmpty() ? null : found.get(0);
    }

    static String sha256(Path path) {
        try (var input = Files.newInputStream(path)) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[1 << 16];
            int read;
            while ((read = input.read(buffer)) >= 0) {
                digest.update(buffer, 0, read);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static boolean blank(List<String> row) {
        return row.size() == 1 && row.get(0).isEmpty();
    }

    private static Map<String, String> map(List<String> header, List<String> row) {
        Map<String, String> values = new LinkedHashMap<>();
        for (int i = 0; i < header.size(); i++) {
            values.put(header.get(i), i < row.size() ? row.get(i) : "");
        }
        return values;
    }
}
