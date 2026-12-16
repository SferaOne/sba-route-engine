package com.sba.routeengine.search;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;

class Task012ManifestTest {

    private static final Path RESOURCES = Path.of("src/test/resources/task-012");
    private static final Path MANIFEST = RESOURCES.resolve("snapshot.properties");
    private static final Path EXPECTED = RESOURCES.resolve("expected.tsv");
    private static final Path REFERENCE = RESOURCES.resolve("reference.properties");
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final List<String> ROLES = List.of(
            "direct", "endtoend", "car", "sea", "rail", "dropoff", "socsea", "rent");
    private static final String HEADER = "key\tdeliveryTypes\trateIds\tplaceFrom\tplaceTo\t"
            + "dateFrom\tdateTo\toperationIds\toperationPlace";

    @Test
    void manifestMatchesTask004SourcesAndParameters() throws IOException {
        Properties manifest = load(MANIFEST);
        JsonNode baseline = JSON.readTree(
                Path.of("src/test/resources/task-004/sources.json").toFile());

        assertEquals(8, baseline.path("sources").size());
        for (JsonNode source : baseline.path("sources")) {
            String role = source.path("key").asText();
            Path path = MANIFEST.getParent().resolve(manifest.getProperty(role + ".path"))
                    .normalize();
            assertEquals(source.path("sha256").asText(),
                    manifest.getProperty(role + ".sha256"), role + " sha256");
            assertEquals(source.path("sha256").asText(), Task004Csv.sha256(path),
                    role + " independent sha256");
            assertEquals(source.path("rows").asInt(),
                    Integer.parseInt(manifest.getProperty(role + ".rows")), role + " rows");
            assertEquals(source.path("rows").asInt(), Task004Csv.count(path),
                    role + " independent logical rows");
        }
        assertEquals(baseline.path("buildMoment").asText(),
                manifest.getProperty("buildMoment"));
        JsonNode parameters = baseline.path("parameters");
        assertEquals(parameters.path("dropOffDeliveryType").asInt(),
                Integer.parseInt(manifest.getProperty("dropOffDeliveryType")));
        assertEquals(parameters.path("agentChartererId").asInt(),
                Integer.parseInt(manifest.getProperty("agentChartererId")));
        assertEquals("", manifest.getProperty("fullNakCharterers"));
        JsonNode missing = baseline.path("controlledMissingValues");
        assertEquals(missing.path("clientId").asInt(),
                Integer.parseInt(manifest.getProperty("missingColumns.clientId")));
        assertEquals(missing.path("isAgent").asBoolean(),
                Boolean.parseBoolean(manifest.getProperty("missingColumns.isAgent")));
        assertEquals(missing.path("conditionId").asInt(),
                Integer.parseInt(manifest.getProperty("missingColumns.conditionId")));
        assertEquals("true", manifest.getProperty("referenceDirectories.complete"));
    }

    @Test
    void referenceArtifactMatchesRecordedSourceRowsAndDigest() throws IOException {
        Properties reference = load(REFERENCE);
        assertEquals("ed76e66213e9932c26a73b3ae1e233d4c7ee8f09",
                reference.getProperty("source.commit"));
        assertEquals("330", reference.getProperty("rows"));
        assertEquals(reference.getProperty("sha256"), Task004Csv.sha256(EXPECTED));

        List<String> lines = Files.readAllLines(EXPECTED, StandardCharsets.UTF_8);
        assertEquals(331, lines.size());
        assertEquals(HEADER, lines.get(0));
        assertEquals(330, lines.stream().skip(1).filter(line -> !line.isEmpty()).count());
    }

    private static Properties load(Path path) throws IOException {
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            properties.load(reader);
        }
        return properties;
    }
}
