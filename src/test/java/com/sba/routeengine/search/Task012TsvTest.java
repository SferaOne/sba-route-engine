package com.sba.routeengine.search;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Task012TsvTest {

    private static final String HEADER = "key\tdeliveryTypes\trateIds\tplaceFrom\tplaceTo\t"
            + "dateFrom\tdateTo\toperationIds\toperationPlace";

    @Test
    void emptyResultContainsOnlyTheHeader() {
        assertEquals(HEADER + "\n", RouteEngineCli.tsv(List.of()));
    }

    @Test
    void formatsFieldsInContractOrderAndSortsOperationIdsNumerically() {
        RouteCandidate candidate = new RouteCandidate(
                List.of(215, 1222), List.of(1828033, 1813157),
                "1642435f68033c3bf93ea7727e1f320c", 2, 72,
                LocalDate.of(2024, 4, 1), LocalDate.of(2024, 4, 30),
                Set.of(1835875, 1792274), 59);

        assertEquals(HEADER + "\n"
                        + "1642435f68033c3bf93ea7727e1f320c\t215,1222\t1828033,1813157\t"
                        + "2\t72\t2024-04-01\t2024-04-30\t1792274,1835875\t59\n",
                RouteEngineCli.tsv(List.of(candidate)));
    }

    @Test
    void leavesNullableColumnsEmptyAndKeepsRepeatedCandidates() {
        RouteCandidate single = new RouteCandidate(List.of(952), List.of(7), "k",
                2, 72, null, LocalDate.of(2024, 4, 30), Set.of(), null);
        String line = "k\t952\t7\t2\t72\t\t2024-04-30\t\t\n";

        assertEquals(HEADER + "\n" + line + line,
                RouteEngineCli.tsv(List.of(single, single)));
    }

    @Test
    void parsesOptionalExternalPointAsNullOrZero() {
        RouteEngineCli.Arguments absent = RouteEngineCli.parse(new String[]{
                "--manifest", "m.properties", "--from", "2", "--to", "72", "--unit-type", "8"});
        assertEquals(Path.of("m.properties"), absent.manifest());
        assertEquals(new SearchRequest(2, null, 72, 8), absent.request());

        RouteEngineCli.Arguments zero = RouteEngineCli.parse(new String[]{
                "--manifest", "m.properties", "--from", "2", "--to", "72", "--unit-type", "8",
                "--from-ext-id", "0"});
        assertEquals(new SearchRequest(2, 0, 72, 8), zero.request());
    }

    @Test
    void rejectsUnknownMissingOrMalformedArguments() {
        assertThrows(IllegalArgumentException.class, () -> RouteEngineCli.parse(new String[]{
                "--manifest", "m", "--from", "2", "--to", "72"}));
        assertThrows(IllegalArgumentException.class, () -> RouteEngineCli.parse(new String[]{
                "--manifest", "m", "--from", "2", "--to", "72", "--unit-type", "8",
                "--bogus", "1"}));
        assertThrows(IllegalArgumentException.class, () -> RouteEngineCli.parse(new String[]{
                "--manifest", "m", "--from", "x", "--to", "72", "--unit-type", "8"}));
        assertThrows(IllegalArgumentException.class, () -> RouteEngineCli.parse(new String[]{
                "--manifest", "m", "--from", "2", "--to", "72", "--unit-type", "8",
                "--from-ext-id"}));
    }

    @Test
    void runReturnsTwoForArgumentErrorWithEmptyStdout() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();

        int code = RouteEngineCli.run(new String[]{"--from", "x"},
                new PrintStream(out, true, StandardCharsets.UTF_8),
                new PrintStream(err, true, StandardCharsets.UTF_8));

        assertEquals(2, code);
        assertEquals("", out.toString(StandardCharsets.UTF_8));
        assertTrue(err.toString(StandardCharsets.UTF_8).contains("--from"));
    }
}
