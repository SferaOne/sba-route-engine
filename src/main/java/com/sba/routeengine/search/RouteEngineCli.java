package com.sba.routeengine.search;

import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Command-line entry point of the route search over a controlled local snapshot.
 *
 * <p>Arguments select the snapshot manifest and one request. Manifest paths, SHA-256 digests and
 * logical row counts are verified before the standard joint search runs. A successful run writes
 * the UTF-8 TSV result to stdout; argument errors exit with code 2, manifest/loading/search errors
 * exit with code 1, write a diagnostic to stderr and leave stdout empty.
 */
public final class RouteEngineCli {

    private static final String HEADER = "key\tdeliveryTypes\trateIds\tplaceFrom\tplaceTo\t"
            + "dateFrom\tdateTo\toperationIds\toperationPlace";
    private static final List<String> ROLES = List.of(
            "direct", "endtoend", "car", "sea", "rail", "dropoff", "socsea", "rent");
    private static final Set<String> ARGUMENT_NAMES = Set.of(
            "--manifest", "--from", "--to", "--unit-type", "--from-ext-id");

    private RouteEngineCli() {
    }

    public static void main(String[] args) {
        PrintStream out = new PrintStream(new FileOutputStream(FileDescriptor.out), true,
                StandardCharsets.UTF_8);
        PrintStream err = new PrintStream(new FileOutputStream(FileDescriptor.err), true,
                StandardCharsets.UTF_8);
        int exit = run(args, out, err);
        out.flush();
        err.flush();
        System.exit(exit);
    }

    static int run(String[] args, PrintStream out, PrintStream err) {
        Arguments arguments;
        try {
            arguments = parse(args);
        } catch (IllegalArgumentException e) {
            err.println("argument error: " + e.getMessage());
            return 2;
        }
        String output;
        try {
            output = execute(arguments);
        } catch (RuntimeException e) {
            err.println(describe(e));
            return 1;
        }
        out.print(output);
        out.flush();
        if (out.checkError()) {
            err.println("stdout: cannot write the TSV result");
            return 1;
        }
        return 0;
    }

    static Arguments parse(String[] args) {
        String manifest = null;
        Integer from = null;
        Integer to = null;
        Integer unitType = null;
        Integer fromExtId = null;
        boolean fromExtIdSeen = false;
        for (int i = 0; i < args.length; i++) {
            String name = args[i];
            if (!ARGUMENT_NAMES.contains(name)) {
                throw new IllegalArgumentException("unknown argument " + name);
            }
            if (i + 1 >= args.length) {
                throw new IllegalArgumentException("argument " + name + ": a value is required");
            }
            String value = args[++i];
            switch (name) {
                case "--manifest" -> {
                    if (manifest != null) {
                        throw duplicate(name);
                    }
                    if (value.isBlank()) {
                        throw new IllegalArgumentException(
                                "argument --manifest: a non-empty path is required");
                    }
                    manifest = value;
                }
                case "--from" -> {
                    if (from != null) {
                        throw duplicate(name);
                    }
                    from = parseInt(name, value);
                }
                case "--to" -> {
                    if (to != null) {
                        throw duplicate(name);
                    }
                    to = parseInt(name, value);
                }
                case "--unit-type" -> {
                    if (unitType != null) {
                        throw duplicate(name);
                    }
                    unitType = parseInt(name, value);
                }
                case "--from-ext-id" -> {
                    if (fromExtIdSeen) {
                        throw duplicate(name);
                    }
                    fromExtIdSeen = true;
                    fromExtId = parseInt(name, value);
                }
                default -> throw new IllegalArgumentException("unknown argument " + name);
            }
        }
        if (manifest == null) {
            throw new IllegalArgumentException("argument --manifest is required");
        }
        if (from == null) {
            throw new IllegalArgumentException("argument --from is required");
        }
        if (to == null) {
            throw new IllegalArgumentException("argument --to is required");
        }
        if (unitType == null) {
            throw new IllegalArgumentException("argument --unit-type is required");
        }
        return new Arguments(Path.of(manifest),
                new SearchRequest(from, fromExtId, to, unitType));
    }

    static String execute(Arguments arguments) {
        Manifest manifest = loadManifest(arguments.manifest());
        Map<String, RateSet> sources = loadSources(manifest);
        SearchParameters parameters = new SearchParameters(
                manifest.buildMoment(),
                manifest.dropOffDeliveryType(),
                manifest.agentChartererId(),
                manifest.fullNakCharterers(),
                ReferenceDirectories.assumeComplete());

        RateSet directAndEndtoend;
        try {
            directAndEndtoend = RateSet.of(concat(sources.get("direct").rates(),
                    sources.get("endtoend").rates()));
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("manifest " + manifest.path()
                    + ": roles direct, endtoend: " + describe(e), e);
        }

        DropOffUnit dropOff = new DropOffUnit(sources.get("dropoff"));
        RateSet sea = sources.get("sea");
        RateSet rail = sources.get("rail");
        JointSearchOrchestrator joint = new JointSearchOrchestrator(
                new SearchOrchestrator(new SeaUnit(sea), new RailUnit(rail), dropOff),
                new SocSearchOrchestrator(new SeaUnit(sources.get("socsea")),
                        new RailUnit(rail), new RentUnit(sources.get("rent"))),
                new SeaUnit(sea),
                new SingleRateUnit(directAndEndtoend),
                new RoadUnit(sources.get("car"), dropOff));

        List<RouteCandidate> candidates;
        try {
            candidates = joint.search(arguments.request(), parameters);
        } catch (RuntimeException e) {
            throw new IllegalStateException("search failed: " + describe(e), e);
        }
        return tsv(candidates);
    }

    static String tsv(List<RouteCandidate> candidates) {
        StringBuilder out = new StringBuilder(HEADER).append('\n');
        for (RouteCandidate candidate : candidates) {
            out.append(candidate.key()).append('\t')
                    .append(join(candidate.deliveryTypes())).append('\t')
                    .append(join(candidate.rateIds())).append('\t')
                    .append(candidate.placeFrom()).append('\t')
                    .append(candidate.placeTo()).append('\t')
                    .append(candidate.dateFrom() == null ? "" : candidate.dateFrom()).append('\t')
                    .append(candidate.dateTo()).append('\t')
                    .append(candidate.operationIds().stream().sorted()
                            .map(String::valueOf).collect(Collectors.joining(","))).append('\t')
                    .append(candidate.operationPlace() == null ? "" : candidate.operationPlace())
                    .append('\n');
        }
        return out.toString();
    }

    private static Manifest loadManifest(Path manifestArgument) {
        Path manifestPath = manifestArgument.toAbsolutePath().normalize();
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(manifestPath, StandardCharsets.UTF_8)) {
            properties.load(reader);
        } catch (IOException e) {
            throw new IllegalStateException(
                    "manifest " + manifestPath + ": cannot read: " + e.getMessage(), e);
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException(
                    "manifest " + manifestPath + ": cannot parse: " + e.getMessage(), e);
        }

        ZonedDateTime buildMoment = parseBuildMoment(manifestPath,
                required(manifestPath, properties, "buildMoment"));
        int dropOffDeliveryType = requiredInt(manifestPath, properties, "dropOffDeliveryType");
        int agentChartererId = requiredInt(manifestPath, properties, "agentChartererId");
        Set<Integer> fullNakCharterers = parseList(manifestPath, properties,
                "fullNakCharterers");
        MissingColumns missingColumns = new MissingColumns(
                requiredInt(manifestPath, properties, "missingColumns.clientId"),
                requiredBoolean(manifestPath, properties, "missingColumns.isAgent"),
                requiredInt(manifestPath, properties, "missingColumns.conditionId"));
        boolean completeDirectories = requiredBoolean(manifestPath, properties,
                "referenceDirectories.complete");
        if (!completeDirectories) {
            throw new IllegalStateException("manifest " + manifestPath
                    + ": referenceDirectories.complete=false is not supported: "
                    + "this controlled snapshot has no reference tables");
        }

        Map<String, Source> sources = new LinkedHashMap<>();
        Path directory = manifestPath.getParent();
        for (String role : ROLES) {
            String pathText = required(manifestPath, properties, role + ".path");
            Path relativePath;
            try {
                relativePath = Path.of(pathText);
            } catch (InvalidPathException e) {
                throw new IllegalStateException("manifest " + manifestPath + ": property "
                        + role + ".path: invalid path '" + pathText + "'", e);
            }
            if (relativePath.isAbsolute()) {
                throw new IllegalStateException("manifest " + manifestPath + ": property "
                        + role + ".path: expected a path relative to the manifest directory, got '"
                        + pathText + "'");
            }
            Path path = directory.resolve(relativePath).normalize();
            String sha256 = required(manifestPath, properties, role + ".sha256");
            int rows = requiredInt(manifestPath, properties, role + ".rows");
            if (rows < 0) {
                throw new IllegalStateException("manifest " + manifestPath + ": property "
                        + role + ".rows: expected a non-negative integer, got " + rows);
            }
            sources.put(role, new Source(role, path, sha256, rows));
        }
        return new Manifest(manifestPath, buildMoment, dropOffDeliveryType, agentChartererId,
                fullNakCharterers, missingColumns, sources);
    }

    private static ZonedDateTime parseBuildMoment(Path manifest, String text) {
        try {
            return ZonedDateTime.parse(text);
        } catch (DateTimeParseException offsetMissing) {
            int bracket = text.indexOf('[');
            if (bracket > 0 && text.endsWith("]")) {
                try {
                    LocalDateTime local = LocalDateTime.parse(text.substring(0, bracket));
                    ZoneId zone = ZoneId.of(text.substring(bracket + 1, text.length() - 1));
                    return local.atZone(zone);
                } catch (DateTimeException ignored) {
                    // fall through to the common diagnostic
                }
            }
            throw new IllegalStateException("manifest " + manifest
                    + ": property buildMoment: invalid zoned date-time", offsetMissing);
        }
    }

    private static Map<String, RateSet> loadSources(Manifest manifest) {
        Map<String, RateSet> sources = new LinkedHashMap<>();
        for (Source source : manifest.sources().values()) {
            RateSet set;
            try {
                set = RateCsvLoader.load(source.path(), source.sha256(),
                        manifest.missingColumns());
            } catch (RuntimeException e) {
                throw new IllegalStateException("manifest " + manifest.path() + ": role "
                        + source.role() + ": " + describe(e), e);
            }
            if (set.rates().size() != source.rows()) {
                throw new IllegalStateException("manifest " + manifest.path() + ": role "
                        + source.role() + ": rows expected " + source.rows()
                        + ", got " + set.rates().size());
            }
            sources.put(source.role(), set);
        }
        return sources;
    }

    private static String required(Path manifest, Properties properties, String key) {
        String value = properties.getProperty(key);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(
                    "manifest " + manifest + ": missing required property " + key);
        }
        return value.trim();
    }

    private static int requiredInt(Path manifest, Properties properties, String key) {
        String value = required(manifest, properties, key);
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            throw new IllegalStateException("manifest " + manifest + ": property " + key
                    + ": expected an integer, got '" + value + "'", e);
        }
    }

    private static boolean requiredBoolean(Path manifest, Properties properties, String key) {
        String value = required(manifest, properties, key);
        if ("true".equalsIgnoreCase(value)) {
            return true;
        }
        if ("false".equalsIgnoreCase(value)) {
            return false;
        }
        throw new IllegalStateException("manifest " + manifest + ": property " + key
                + ": expected true or false, got '" + value + "'");
    }

    private static Set<Integer> parseList(Path manifest, Properties properties, String key) {
        String value = properties.getProperty(key);
        if (value == null) {
            throw new IllegalStateException(
                    "manifest " + manifest + ": missing required property " + key);
        }
        Set<Integer> result = new TreeSet<>();
        if (value.isBlank()) {
            return result;
        }
        for (String item : value.split(",", -1)) {
            String trimmed = item.trim();
            if (trimmed.isEmpty()) {
                throw new IllegalStateException("manifest " + manifest + ": property " + key
                        + ": empty list item in '" + value + "'");
            }
            try {
                result.add(Integer.parseInt(trimmed));
            } catch (NumberFormatException e) {
                throw new IllegalStateException("manifest " + manifest + ": property " + key
                        + ": expected an integer, got '" + trimmed + "'", e);
            }
        }
        return result;
    }

    private static int parseInt(String name, String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(
                    "argument " + name + ": expected an integer, got '" + value + "'");
        }
    }

    private static IllegalArgumentException duplicate(String name) {
        return new IllegalArgumentException("argument " + name + " specified more than once");
    }

    private static String describe(RuntimeException e) {
        String message = e.getMessage();
        return message == null || message.isBlank() ? e.getClass().getSimpleName() : message;
    }

    private static String join(List<Integer> values) {
        return values.stream().map(String::valueOf).collect(Collectors.joining(","));
    }

    private static List<Rate> concat(List<Rate> first, List<Rate> second) {
        List<Rate> result = new ArrayList<>(first);
        result.addAll(second);
        return result;
    }

    record Arguments(Path manifest, SearchRequest request) {
    }

    private record Source(String role, Path path, String sha256, int rows) {
    }

    private record Manifest(Path path, ZonedDateTime buildMoment, int dropOffDeliveryType,
            int agentChartererId, Set<Integer> fullNakCharterers,
            MissingColumns missingColumns, Map<String, Source> sources) {
    }
}
