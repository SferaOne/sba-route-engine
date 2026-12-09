package com.sba.routeengine.search;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Money projection of the SOC sources. The saved view carries {@code summa}, {@code currency_id} and
 * {@code cur_code}; the composite result keeps them exactly and keeps NULL distinct from zero.
 */
class SocProjectionTest {

    private static final String HEADER = "\"id\";\"date_from\";\"date_to\";\"place_from\";\"place_to\";"
            + "\"delivery_type\";\"unit_type\";\"charterer_id\";\"transporter_id\";\"place_across\";"
            + "\"place_from_ext_id\";\"place_to_ext_id\";\"is_alarm\";\"condition_id\";"
            + "\"summa\";\"currency_id\";\"cur_code\"\n";

    @TempDir
    Path tmp;

    @Test
    void loadsOriginalSumAndCurrencyAndKeepsNullDistinctFromZero() throws IOException {
        Path csv = csv("""
                1;2024-04-01;2024-04-30;2;214;995;8;8332;11711;214;2;4596;0;;800.00;840;USD
                2;2024-04-01;2024-04-30;2;214;995;8;8332;11711;214;2;4596;0;;0.00;840;USD
                3;2024-04-01;2024-04-30;2;214;995;8;8332;11711;214;2;4596;0;;;;
                """);

        RateSet set = RateCsvLoader.load(csv, RateCsvLoader.sha256(csv),
                MissingColumns.of(0, false, 0));

        Rate priced = set.rates().get(0);
        assertEquals(new BigDecimal("800.00"), priced.summa());
        assertEquals(840, priced.currencyId());
        assertEquals("USD", priced.curCode());
        Rate zero = set.rates().get(1);
        assertEquals(new BigDecimal("0.00"), zero.summa());
        assertTrue(new BigDecimal("0.00").compareTo(BigDecimal.ZERO) == 0);
        Rate missing = set.rates().get(2);
        assertNull(missing.summa());
        assertNull(missing.currencyId());
        assertNull(missing.curCode());
    }

    @Test
    void reportsMalformedSumWithLineAndField() throws IOException {
        Path csv = csv("1;2024-04-01;2024-04-30;2;214;995;8;8332;11711;214;2;4596;0;;nope;840;USD\n");

        RateSourceException e = assertThrows(RateSourceException.class,
                () -> RateCsvLoader.load(csv, RateCsvLoader.sha256(csv),
                        MissingColumns.of(0, false, 0)));

        assertTrue(e.getMessage().contains("summa"), e.getMessage());
        assertTrue(e.getMessage().contains("line 2"), e.getMessage());
    }

    @Test
    void keepsBaselineSourcesWithoutMoneyColumnsLoadable() throws IOException {
        String header = "\"id\";\"date_from\";\"date_to\";\"place_from\";\"place_to\";"
                + "\"delivery_type\";\"unit_type\";\"charterer_id\";\"transporter_id\";\"place_across\";"
                + "\"place_from_ext_id\";\"place_to_ext_id\";\"is_alarm\";\"condition_id\"\n";
        Path csv = tmp.resolve("rates.csv");
        Files.writeString(csv, header
                + "1;2024-04-01;2024-04-30;2;214;995;8;8332;11711;214;2;4596;0;\n");

        RateSet set = RateCsvLoader.load(csv, RateCsvLoader.sha256(csv),
                MissingColumns.of(0, false, 0));

        assertEquals(List.of(), set.rates().stream().filter(rate -> rate.summa() != null).toList());
    }

    private Path csv(String rows) throws IOException {
        Path file = tmp.resolve("rates.csv");
        Files.writeString(file, HEADER + rows);
        return file;
    }
}
