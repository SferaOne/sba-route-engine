package com.sba.routeengine.verification;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ComparatorTest {

    private static List<Difference> diff(String expected, String actual) {
        return Comparator.compare(JsonUtil.parse(expected), JsonUtil.parse(actual));
    }

    @Test
    void equalObjectsWithDifferentFieldOrderAndWhitespaceMatch() {
        String a = "{\"x\": 1, \"y\": 2}";
        String b = "{ \"y\": 2, \"x\": 1 }";

        assertTrue(diff(a, b).isEmpty());
    }

    @Test
    void decimalScaleIsSignificantOnlyByValueNotRepresentation() {
        // 1.0 and 1.00 are equal; scale itself is not significant.
        assertTrue(diff("{\"m\": 1.0}", "{\"m\": 1.00}").isEmpty());
        // but a real value difference is detected
        assertEquals(1, diff("{\"m\": 1.00}", "{\"m\": 1.01}").size());
    }

    @Test
    void largeExactDecimalValuesAreComparedExactly() {
        String big = "0.10000000000000000001";
        assertTrue(diff("{\"m\": " + big + "}", "{\"m\": " + big + "}").isEmpty());
        assertEquals(1, diff("{\"m\": " + big + "}", "{\"m\": 0.1}").size());
    }

    @Test
    void missingNullEmptyStringAndZeroAreDistinct() {
        assertEquals(1, diff("{}", "{\"a\": null}").size());       // missing vs null
        assertEquals(1, diff("{\"a\": null}", "{\"a\": \"\"}").size()); // null vs empty string
        assertEquals(1, diff("{\"a\": \"\"}", "{\"a\": 0}").size());    // empty string vs zero
        assertEquals(1, diff("{\"a\": 0}", "{\"a\": -1}").size());      // zero vs -1
    }

    @Test
    void extraFieldIsADifference() {
        assertEquals(1, diff("{\"a\": 1}", "{\"a\": 1, \"b\": 2}").size());
    }

    @Test
    void numericStringStaysStringAndIsNotANumber() {
        assertEquals(1, diff("{\"a\": \"1\"}", "{\"a\": 1}").size());
    }

    @Test
    void differencePathIncludesFieldAndReason() {
        List<Difference> d = diff("{\"detail\": [{\"summa\": 5650}]}",
                "{\"detail\": [{\"summa\": 5651}]}");
        assertEquals(1, d.size());
        assertTrue(d.get(0).path().contains("detail"));
        assertTrue(d.get(0).path().contains("[0]"));
        assertTrue(d.get(0).path().contains("summa"));
    }

    @Test
    void arrayOrderIsSignificant() {
        // both positions differ when the order is swapped
        assertEquals(2, diff("[1, 2]", "[2, 1]").size());
    }

    @Test
    void duplicateElementsWithSameMultiplicityMatch() {
        assertTrue(diff("[{\"k\": \"a\"}, {\"k\": \"a\"}]", "[{\"k\": \"a\"}, {\"k\": \"a\"}]").isEmpty());
        assertEquals(1, diff("[{\"k\": \"a\"}]", "[{\"k\": \"a\"}, {\"k\": \"a\"}]").size());
    }

    @Test
    void datesAndTimesKeepTypeAndSentinelValues() {
        // null vs 0 vs 9999 vs -1 are all distinct
        assertEquals(1, diff("{\"t\": null}", "{\"t\": 0}").size());
        assertEquals(1, diff("{\"t\": 9999}", "{\"t\": -1}").size());
        assertEquals(1, diff("{\"d\": \"2024-04-02\"}", "{\"d\": \"2024-04-03\"}").size());
    }

    @Test
    void emptyArraysCompare() {
        assertTrue(diff("[]", "[]").isEmpty());
        assertEquals(1, diff("[]", "[1]").size());
    }

    @Test
    void nestedArrayIndexInPath() {
        List<Difference> d = diff("{\"detail\": [{\"summa\": 1}, {\"summa\": 2}]}",
                "{\"detail\": [{\"summa\": 1}, {\"summa\": 3}]}");
        assertEquals(1, d.size());
        assertTrue(d.get(0).path().contains("[1]"));
    }
}