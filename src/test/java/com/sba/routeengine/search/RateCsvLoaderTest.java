package com.sba.routeengine.search;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RateCsvLoaderTest {

    private static final String HEADER = "\"id\";\"date_from\";\"date_to\";\"place_from\";\"place_to\";"
            + "\"delivery_type\";\"unit_type\";\"charterer_id\";\"transporter_id\";\"place_across\";"
            + "\"place_from_ext_id\";\"place_to_ext_id\";\"is_alarm\";\"condition_id\"\n";

    @TempDir
    Path tmp;

    @Test
    void loadsRowsAndAppliesExplicitMissingColumns() throws IOException {
        Path csv = csv("""
                1;2024-04-01;2024-04-30;2;214;215;8;8332;13384;214;2;4561;0;
                2;2024-03-01;;58;72;214;8;;;;;;;
                """);

        RateSet set = RateCsvLoader.load(csv, RateCsvLoader.sha256(csv),
                MissingColumns.of(964, true, 99));

        assertEquals(2, set.rates().size());
        Rate first = set.rates().get(0);
        assertEquals(1, first.id());
        assertEquals(Rate.SEA, first.deliveryType());
        assertEquals(LocalDate.of(2024, 4, 1), first.dateFrom());
        assertEquals(8332, first.chartererId());
        assertEquals(4561, first.placeToExtId());
        assertEquals(964, first.clientId());
        assertTrue(first.isAgent());
        assertEquals(99, first.conditionId());
        Rate second = set.rates().get(1);
        assertNull(second.dateTo());
        assertNull(second.chartererId());
        assertNull(second.isAlarm());
    }

    @Test
    void rejectsChangedSourceBySha256() throws IOException {
        Path csv = csv("1;2024-04-01;2024-04-30;2;214;215;8;8332;13384;214;2;4561;0;\n");

        RateSourceException e = assertThrows(RateSourceException.class,
                () -> RateCsvLoader.load(csv, "0".repeat(64), MissingColumns.of(0, false, null)));

        assertTrue(e.getMessage().contains(csv.getFileName().toString()), e.getMessage());
        assertTrue(e.getMessage().contains("SHA-256"), e.getMessage());
    }

    @Test
    void requiresPolicyWhenColumnsAreAbsent() throws IOException {
        Path csv = csv("1;2024-04-01;2024-04-30;2;214;215;8;8332;13384;214;2;4561;0;\n");

        RateSourceException e = assertThrows(RateSourceException.class,
                () -> RateCsvLoader.load(csv, RateCsvLoader.sha256(csv), null));

        assertTrue(e.getMessage().contains("client_id"), e.getMessage());
    }

    @Test
    void requiresPolicyWhenConditionIdColumnIsAbsent() throws IOException {
        String header = "\"id\";\"date_from\";\"date_to\";\"place_from\";\"place_to\";"
                + "\"delivery_type\";\"unit_type\";\"charterer_id\";\"transporter_id\";\"place_across\";"
                + "\"place_from_ext_id\";\"place_to_ext_id\";\"is_alarm\";\"client_id\";\"is_agent\"\n";
        Path csv = csvWithHeader(header,
                "1;2024-04-01;2024-04-30;2;214;215;8;8332;13384;214;2;4561;0;0;0\n");

        RateSourceException e = assertThrows(RateSourceException.class,
                () -> RateCsvLoader.load(csv, RateCsvLoader.sha256(csv), null));

        assertTrue(e.getMessage().contains(csv.getFileName().toString()), e.getMessage());
        assertTrue(e.getMessage().contains("condition_id"), e.getMessage());

        assertThrows(RateSourceException.class,
                () -> RateCsvLoader.load(csv, RateCsvLoader.sha256(csv),
                        MissingColumns.of(0, false, null)));

        RateSet set = RateCsvLoader.load(csv, RateCsvLoader.sha256(csv),
                MissingColumns.of(0, false, 99));
        assertEquals(99, set.rates().get(0).conditionId());
    }

    @Test
    void reportsMissingMandatoryValueWithLineAndField() throws IOException {
        Path csv = csv("""
                ;2024-04-01;2024-04-30;2;214;215;8;8332;13384;214;2;4561;0;
                """);

        RateSourceException e = assertThrows(RateSourceException.class,
                () -> RateCsvLoader.load(csv, RateCsvLoader.sha256(csv), MissingColumns.of(0, false, null)));

        assertTrue(e.getMessage().contains("line 2"), e.getMessage());
        assertTrue(e.getMessage().contains("id"), e.getMessage());
    }

    @Test
    void reportsMalformedDate() throws IOException {
        Path csv = csv("1;2024-13-01;2024-04-30;2;214;215;8;8332;13384;214;2;4561;0;\n");

        RateSourceException e = assertThrows(RateSourceException.class,
                () -> RateCsvLoader.load(csv, RateCsvLoader.sha256(csv), MissingColumns.of(0, false, null)));

        assertTrue(e.getMessage().contains("date_from"), e.getMessage());
    }

    @Test
    void parsesQuotedDelimitersAndEscapedQuotes() {
        List<String> fields = RateCsvLoader.parseLine("\"a;b\";\"c\"\"d\";");

        assertEquals(List.of("a;b", "c\"d", ""), fields);
    }

    private Path csv(String rows) throws IOException {
        return csvWithHeader(HEADER, rows);
    }

    private Path csvWithHeader(String header, String rows) throws IOException {
        Path file = tmp.resolve("rates.csv");
        Files.writeString(file, header + rows);
        return file;
    }
}
