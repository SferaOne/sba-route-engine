package com.sba.routeengine.search;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class Task012CliProcessTest {

    private static final Path RESOURCES = Path.of("src/test/resources/task-012").toAbsolutePath();
    private static final Path MANIFEST = RESOURCES.resolve("snapshot.properties");
    private static final Path EXPECTED = RESOURCES.resolve("expected.tsv");
    private static final String HEADER = "key\tdeliveryTypes\trateIds\tplaceFrom\tplaceTo\t"
            + "dateFrom\tdateTo\toperationIds\toperationPlace";
    private static final List<String> ROLES = List.of(
            "direct", "endtoend", "car", "sea", "rail", "dropoff", "socsea", "rent");
    private static final ObjectMapper JSON = new ObjectMapper();

    @TempDir
    Path tempDir;

    @Test
    void jarMatchesTask010ReferenceFromAnotherDirectory() throws Exception {
        Result result = run(tempDir, "--manifest", MANIFEST.toString(),
                "--from", "2", "--to", "72", "--unit-type", "8");

        assertEquals(0, result.exit(), result.stderr());
        assertEquals("", result.stderr(), "stdout must be the only result channel");
        List<String> actual = result.stdout().lines().toList();
        List<String> expected = Files.readAllLines(EXPECTED, StandardCharsets.UTF_8);
        assertEquals(HEADER, actual.get(0));
        assertEquals(HEADER, expected.get(0));
        assertEquals(331, actual.size(), "header plus 330 candidates");

        List<String> actualRows = new ArrayList<>(actual.subList(1, actual.size()));
        List<String> expectedRows = new ArrayList<>(expected.subList(1, expected.size()));
        assertEquals(330, actualRows.size());
        assertEquals(multiset(expectedRows), multiset(actualRows),
                "full TSV multiset must equal the TASK-010 reference");

        List<String[]> fields = actualRows.stream()
                .map(row -> row.split("\t", -1)).toList();
        for (String[] row : fields) {
            assertEquals(9, row.length, "column count of " + String.join("\t", row));
            assertEquals("72", row[4], "all candidates deliver to the requested place");
        }
        Set<String> keys = fields.stream().map(row -> row[0])
                .collect(Collectors.toCollection(TreeSet::new));
        assertEquals(330, keys.size(), "330 unique candidate keys");

        Map<String, Long> topology = fields.stream().collect(Collectors.groupingBy(
                row -> row[1], LinkedHashMap::new, Collectors.counting()));
        assertEquals(Map.of(
                "952", 10L,
                "519", 2L,
                "215,214", 139L,
                "995,214", 121L,
                "215,1222", 58L), topology, "topology split");

        JsonNode resultJson = JSON.readTree(
                Path.of("reference/expected-results/result.json").toFile());
        Set<String> publicKeys = new TreeSet<>();
        long publicDetails = 0;
        for (JsonNode object : resultJson) {
            JsonNode clientId = object.path("client_id");
            if (clientId.isNumber() && clientId.decimalValue().signum() == 0) {
                publicKeys.add(object.path("key_orig").asText());
                publicDetails += object.path("detail").size();
            }
        }
        assertEquals(253, publicKeys.size(), "public JSON keys");
        assertEquals(735, publicDetails, "public JSON details");
        assertTrue(keys.containsAll(publicKeys), "all 253 public keys present");

        Set<String> outside = new TreeSet<>(keys);
        outside.removeAll(publicKeys);
        assertEquals(77, outside.size(), "keys outside the public slice");
        assertTrue(outside.contains("4ba60002d85ccb7d3c63a3ad7ad51ac2"),
                "individual key stays outside the public slice but inside CLI output");
    }

    @Test
    void emptyResultPrintsOnlyHeaderAndExitsZero() throws Exception {
        Result result = run(tempDir, "--manifest", MANIFEST.toString(),
                "--from", "2147483647", "--to", "72", "--unit-type", "8");

        assertEquals(0, result.exit(), result.stderr());
        assertEquals("", result.stderr());
        assertEquals(HEADER + "\n", result.stdout());
    }

    @Test
    void argumentErrorsReturnTwoWithEmptyStdout() throws Exception {
        Result malformed = run(tempDir, "--manifest", MANIFEST.toString(),
                "--from", "abc", "--to", "72", "--unit-type", "8");
        assertEquals(2, malformed.exit());
        assertEquals("", malformed.stdout());
        assertTrue(malformed.stderr().contains("--from"), malformed.stderr());

        Result unknown = run(tempDir, "--manifest", MANIFEST.toString(),
                "--from", "2", "--to", "72", "--unit-type", "8", "--bogus", "1");
        assertEquals(2, unknown.exit());
        assertEquals("", unknown.stdout());
        assertTrue(unknown.stderr().contains("--bogus"), unknown.stderr());
    }

    @Test
    void tamperedShaReturnsOneWithEmptyStdout() throws Exception {
        Path copy = manifestCopy(properties ->
                properties.setProperty("direct.sha256", "0".repeat(64)));

        Result result = run(tempDir, "--manifest", copy.toString(),
                "--from", "2", "--to", "72", "--unit-type", "8");

        assertEquals(1, result.exit());
        assertEquals("", result.stdout());
        assertTrue(result.stderr().contains("direct"), result.stderr());
        assertTrue(result.stderr().contains("SHA-256"), result.stderr());
    }

    @Test
    void wrongRowCountReturnsOneWithEmptyStdout() throws Exception {
        Path copy = manifestCopy(properties ->
                properties.setProperty("direct.rows", "1"));

        Result result = run(tempDir, "--manifest", copy.toString(),
                "--from", "2", "--to", "72", "--unit-type", "8");

        assertEquals(1, result.exit());
        assertEquals("", result.stdout());
        assertTrue(result.stderr().contains("direct"), result.stderr());
        assertTrue(result.stderr().contains("rows"), result.stderr());
    }

    @Test
    void missingRoleReturnsOneWithEmptyStdout() throws Exception {
        Path copy = manifestCopy(properties -> {
            properties.remove("car.path");
            properties.remove("car.sha256");
            properties.remove("car.rows");
        });

        Result result = run(tempDir, "--manifest", copy.toString(),
                "--from", "2", "--to", "72", "--unit-type", "8");

        assertEquals(1, result.exit());
        assertEquals("", result.stdout());
        assertTrue(result.stderr().contains("car"), result.stderr());
        assertFalse(result.stderr().isBlank());
    }

    @Test
    void missingManifestReturnsOneWithEmptyStdout() throws Exception {
        Path absent = tempDir.resolve("absent.properties");

        Result result = run(tempDir, "--manifest", absent.toString(),
                "--from", "2", "--to", "72", "--unit-type", "8");

        assertEquals(1, result.exit());
        assertEquals("", result.stdout());
        assertTrue(result.stderr().contains("absent.properties"), result.stderr());
    }

    @Test
    void malformedPropertiesReturnsOneWithManifestContext() throws Exception {
        Path copy = manifestCopy(properties -> {
        });
        Files.writeString(copy, "bad=\\uZZZZ\n", StandardCharsets.UTF_8,
                StandardOpenOption.APPEND);

        Result result = run(tempDir, "--manifest", copy.toString(),
                "--from", "2", "--to", "72", "--unit-type", "8");

        assertEquals(1, result.exit());
        assertEquals("", result.stdout());
        assertTrue(result.stderr().contains(copy.toString()), result.stderr());
        assertTrue(result.stderr().contains("Malformed"), result.stderr());
    }

    @Test
    void absoluteRolePathReturnsOneWithPropertyName() throws Exception {
        String absoluteDirect = rolePath("direct");
        Path copy = manifestCopy(properties ->
                properties.setProperty("direct.path", absoluteDirect));

        Result result = run(tempDir, "--manifest", copy.toString(),
                "--from", "2", "--to", "72", "--unit-type", "8");

        assertEquals(1, result.exit());
        assertEquals("", result.stdout());
        assertTrue(result.stderr().contains("direct.path"), result.stderr());
        assertTrue(result.stderr().contains("relative"), result.stderr());
    }

    @Test
    void duplicateDirectAndEndtoendIdsNameManifestAndBothRoles() throws Exception {
        Path directCsv = singleRateCsv("direct-2000000000.csv");
        Path endtoendCsv = singleRateCsv("endtoend-2000000000.csv");

        Path directOnly = manifestCopy(roleSource("direct", directCsv));
        Result acceptedDirect = run(tempDir, "--manifest", directOnly.toString(),
                "--from", "2", "--to", "72", "--unit-type", "8");
        assertEquals(0, acceptedDirect.exit(), acceptedDirect.stderr());
        assertEquals("", acceptedDirect.stderr());

        Path endtoendOnly = manifestCopy(roleSource("endtoend", endtoendCsv));
        Result acceptedEndtoend = run(tempDir, "--manifest", endtoendOnly.toString(),
                "--from", "2", "--to", "72", "--unit-type", "8");
        assertEquals(0, acceptedEndtoend.exit(), acceptedEndtoend.stderr());
        assertEquals("", acceptedEndtoend.stderr());

        Path both = manifestCopy(roleSource("direct", directCsv)
                .andThen(roleSource("endtoend", endtoendCsv)));
        Result duplicate = run(tempDir, "--manifest", both.toString(),
                "--from", "2", "--to", "72", "--unit-type", "8");

        assertEquals(1, duplicate.exit());
        assertEquals("", duplicate.stdout());
        assertTrue(duplicate.stderr().contains(both.toString()), duplicate.stderr());
        assertTrue(duplicate.stderr().contains("direct"), duplicate.stderr());
        assertTrue(duplicate.stderr().contains("endtoend"), duplicate.stderr());
        assertTrue(duplicate.stderr().contains("2000000000"), duplicate.stderr());
    }

    @Test
    void buildMomentAcceptsNamedZoneWithoutOffset() throws Exception {
        Path zoned = manifestCopy(properties ->
                properties.setProperty("buildMoment",
                        "2024-04-05T00:00:00[Europe/Moscow]"));

        Result result = run(tempDir, "--manifest", zoned.toString(),
                "--from", "2", "--to", "72", "--unit-type", "8");

        assertEquals(0, result.exit(), result.stderr());
        assertEquals("", result.stderr());
        assertEquals(Files.readString(EXPECTED, StandardCharsets.UTF_8), result.stdout());

        Path bareLocal = manifestCopy(properties ->
                properties.setProperty("buildMoment", "2024-04-05T00:00:00"));
        Result rejected = run(tempDir, "--manifest", bareLocal.toString(),
                "--from", "2", "--to", "72", "--unit-type", "8");
        assertEquals(1, rejected.exit());
        assertEquals("", rejected.stdout());
        assertTrue(rejected.stderr().contains(bareLocal.toString()), rejected.stderr());
        assertTrue(rejected.stderr().contains("buildMoment"), rejected.stderr());
    }

    @Test
    void stdoutWriteFailureReturnsOneAndReportsStdout() throws Exception {
        Path full = Path.of("/dev/full");
        assumeTrue(Files.exists(full), "/dev/full is required for the stdout failure probe");

        Process process = new ProcessBuilder(javaExecutable().toString(), "-jar",
                jar().toString(), "--manifest", MANIFEST.toString(),
                "--from", "2", "--to", "72", "--unit-type", "8")
                .directory(tempDir.toFile())
                .redirectOutput(full.toFile())
                .start();
        process.getOutputStream().close();
        CompletableFuture<String> stderr = CompletableFuture.supplyAsync(
                () -> read(process.getErrorStream()));
        assertTrue(process.waitFor(180, TimeUnit.SECONDS), "CLI process timed out");
        String message = stderr.join();

        assertEquals(1, process.exitValue(), message);
        assertTrue(message.contains("stdout"), message);
    }

    private Path singleRateCsv(String name) throws IOException {
        Path file = tempDir.resolve(name);
        String header = "id;date_from;date_to;place_from;place_to;delivery_type;unit_type;"
                + "charterer_id;transporter_id;place_across;place_from_ext_id;place_to_ext_id;"
                + "is_alarm";
        String row = "2000000000;2024-01-01;2024-12-31;2;72;8;8;8332;12380;;;0;0";
        Files.writeString(file, header + "\n" + row + "\n", StandardCharsets.UTF_8);
        return file;
    }

    private Consumer<Properties> roleSource(String role, Path csv) throws IOException {
        String sha256 = Task004Csv.sha256(csv);
        return properties -> {
            properties.setProperty(role + ".path", csv.getFileName().toString());
            properties.setProperty(role + ".sha256", sha256);
            properties.setProperty(role + ".rows", "1");
        };
    }

    private Path manifestCopy(Consumer<Properties> mutation) throws IOException {
        Properties properties = originalManifest();
        Path copy = tempDir.resolve("copy-" + System.nanoTime() + ".properties");
        Path targetDirectory = copy.getParent().toAbsolutePath();
        for (String role : ROLES) {
            Path source = MANIFEST.getParent()
                    .resolve(properties.getProperty(role + ".path"))
                    .normalize().toAbsolutePath();
            properties.setProperty(role + ".path",
                    targetDirectory.relativize(source).toString());
        }
        mutation.accept(properties);
        try (Writer writer = Files.newBufferedWriter(copy, StandardCharsets.UTF_8)) {
            properties.store(writer, "TASK-012 test copy");
        }
        return copy;
    }

    private static String rolePath(String role) throws IOException {
        Properties properties = originalManifest();
        return MANIFEST.getParent().resolve(properties.getProperty(role + ".path"))
                .normalize().toAbsolutePath().toString();
    }

    private static Properties originalManifest() throws IOException {
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(MANIFEST, StandardCharsets.UTF_8)) {
            properties.load(reader);
        }
        return properties;
    }

    private static Result run(Path workingDirectory, String... arguments) throws Exception {
        List<String> command = new ArrayList<>();
        command.add(javaExecutable().toString());
        command.add("-jar");
        command.add(jar().toString());
        command.addAll(List.of(arguments));

        Process process = new ProcessBuilder(command)
                .directory(workingDirectory.toFile())
                .start();
        process.getOutputStream().close();
        CompletableFuture<String> stdout = CompletableFuture.supplyAsync(
                () -> read(process.getInputStream()));
        CompletableFuture<String> stderr = CompletableFuture.supplyAsync(
                () -> read(process.getErrorStream()));
        assertTrue(process.waitFor(180, TimeUnit.SECONDS), "CLI process timed out");
        return new Result(process.exitValue(), stdout.join(), stderr.join());
    }

    private static Path javaExecutable() {
        return Path.of(System.getProperty("java.home"), "bin", "java");
    }

    private static Path jar() {
        return Path.of(System.getProperty("task012.jar",
                Path.of("build/libs/sba-route-engine-0.0.1-SNAPSHOT-plain.jar")
                        .toAbsolutePath().toString()));
    }

    private static String read(java.io.InputStream input) {
        try (input) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Map<String, Long> multiset(List<String> lines) {
        return lines.stream().collect(Collectors.groupingBy(line -> line, Collectors.counting()));
    }

    private record Result(int exit, String stdout, String stderr) {
    }
}
