package com.sba.routeengine.verification;

import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Entry contract of the saved TASK-001 request: {@code on_date} as an ISO date, integer
 * {@code place_to}, {@code unit_code} and {@code client_id}, string {@code place_from} and string
 * {@code token} (empty is valid). {@code v_lang} is scenario metadata and is not part of the file.
 */
class RequestContractTest {

    /** The saved request form, transcribed by hand from reference/requests/request.json. */
    private static final String REFERENCE_FORM = """
            {"on_date":"2024-04-03","place_to":72,"place_from":"2","unit_code":8,"client_id":112,"token":""}""";

    private static void validate(String json) {
        RequestContract.validate(JsonUtil.parse(json));
    }

    @Test
    void acceptsSavedRequestFormIncludingEmptyToken() {
        assertDoesNotThrow(() -> validate(REFERENCE_FORM));
    }

    @Test
    void rejectsRequestThatIsNotAnObject() {
        assertThrows(JsonException.class, () -> validate("[]"));
    }

    @Test
    void rejectsEachMissingRequiredFieldByName() {
        for (String field : new String[] {"on_date", "place_to", "place_from", "unit_code", "client_id", "token"}) {
            ObjectNode withoutField = (ObjectNode) JsonUtil.parse(REFERENCE_FORM);
            withoutField.remove(field);
            JsonException e = assertThrows(JsonException.class, () -> validate(withoutField.toString()),
                    field + " must be required");
            assertTrue(e.getMessage().contains(field), "error must name the missing field: " + e.getMessage());
        }
    }

    @Test
    void rejectsNullInRequiredField() {
        JsonException e = assertThrows(JsonException.class,
                () -> validate(REFERENCE_FORM.replace("\"token\":\"\"", "\"token\":null")));
        assertTrue(e.getMessage().contains("token"), e.getMessage());
    }

    @Test
    void rejectsIntegerParameterPassedAsText() {
        JsonException e = assertThrows(JsonException.class,
                () -> validate(REFERENCE_FORM.replace("\"place_to\":72", "\"place_to\":\"72\"")));
        assertTrue(e.getMessage().contains("place_to"), e.getMessage());
    }

    @Test
    void rejectsFractionalIntegerParameter() {
        JsonException e = assertThrows(JsonException.class,
                () -> validate(REFERENCE_FORM.replace("\"client_id\":112", "\"client_id\":112.5")));
        assertTrue(e.getMessage().contains("client_id"), e.getMessage());
    }

    @Test
    void rejectsPlaceFromPassedAsInteger() {
        JsonException e = assertThrows(JsonException.class,
                () -> validate(REFERENCE_FORM.replace("\"place_from\":\"2\"", "\"place_from\":2")));
        assertTrue(e.getMessage().contains("place_from"), e.getMessage());
    }

    @Test
    void rejectsNonIsoOnDate() {
        for (String bad : new String[] {"03.04.2024", "2024-4-3", "2024-04-32", "tomorrow"}) {
            String json = REFERENCE_FORM.replace("\"on_date\":\"2024-04-03\"", "\"on_date\":\"" + bad + "\"");
            JsonException e = assertThrows(JsonException.class, () -> validate(json), bad + " is not an ISO date");
            assertTrue(e.getMessage().contains("on_date"), e.getMessage());
        }
    }
}
