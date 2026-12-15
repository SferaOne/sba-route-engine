package com.sba.routeengine.search;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * TASK-008 launch identity and effective limits.
 *
 * <p>The archive records the Git HEAD, the dirty state, the full tracked diff hash and a SHA-256 of
 * the actual source files used by the benchmark. A working tree that is not committed therefore
 * still identifies the measured code exactly.
 */
final class Task008Environment {

    private static final Path ROOT = Path.of("").toAbsolutePath().normalize();
    private static final List<String> CGROUP_FILES = List.of(
            "cpu.max", "cpu.weight", "memory.max", "memory.high", "memory.current",
            "cpuset.cpus.effective");

    private Task008Environment() {
    }

    static Map<String, Object> revision() {
        Map<String, Object> revision = new LinkedHashMap<>();
        String head = git("rev-parse", "HEAD");
        String status = git("status", "--porcelain");
        revision.put("gitHead", head);
        revision.put("gitHeadSubject", git("show", "-s", "--format=%s", "HEAD"));
        revision.put("workingTreeDirty", !status.isBlank());
        revision.put("gitStatus", status.isBlank() ? List.of() : status.lines().toList());
        revision.put("gitDiffSha256", sha256(git("diff", "--binary", "HEAD")));
        revision.put("sourceTreeSha256", sourceTreeSha256());
        revision.put("sourceFiles", sourceFiles());
        return revision;
    }

    /** Compact revision block for every measured journal; the full file manifest is in the index. */
    static Map<String, Object> revisionSummary() {
        Map<String, Object> revision = new LinkedHashMap<>();
        Map<String, Object> full = revision();
        for (String key : List.of("gitHead", "gitHeadSubject", "workingTreeDirty",
                "gitDiffSha256", "sourceTreeSha256")) {
            revision.put(key, full.get(key));
        }
        return revision;
    }

    static Map<String, Object> limits() {
        Map<String, Object> limits = new LinkedHashMap<>();
        limits.put("os", System.getProperty("os.name") + " " + System.getProperty("os.version"));
        limits.put("arch", System.getProperty("os.arch"));
        limits.put("kernel", kernel());
        limits.put("cpuModel", cpuModel());
        limits.put("availableProcessors", Runtime.getRuntime().availableProcessors());
        limits.put("memoryTotalBytes", memoryTotalBytes());
        limits.put("maxHeapBytes", Runtime.getRuntime().maxMemory());
        limits.put("javaVersion", System.getProperty("java.version"));
        limits.put("javaVendor", System.getProperty("java.vendor"));
        limits.put("jvmArgs", java.lang.management.ManagementFactory.getRuntimeMXBean()
                .getInputArguments());
        limits.put("cgroupPath", cgroupPath());
        limits.put("cgroup", cgroup());
        limits.put("procStatus", procStatus());
        return limits;
    }

    static String sourceTreeSha256() {
        StringBuilder lines = new StringBuilder();
        sourceFiles().forEach((path, hash) -> lines.append(hash).append("  ").append(path)
                .append('\n'));
        return sha256(lines.toString());
    }

    static Map<String, String> sourceFiles() {
        List<Path> files = new ArrayList<>();
        add(files, ROOT.resolve("build.gradle"));
        addTree(files, ROOT.resolve("src/main/java/com/sba/routeengine/search"), null);
        addTree(files, ROOT.resolve("src/test/java/com/sba/routeengine/search"), "Task008");
        files.sort((left, right) -> relative(left).compareTo(relative(right)));
        Map<String, String> hashes = new LinkedHashMap<>();
        for (Path file : files) {
            hashes.put(relative(file), Task004Csv.sha256(file));
        }
        return Collections.unmodifiableMap(hashes);
    }

    private static void addTree(List<Path> files, Path root, String prefix) {
        if (!Files.isDirectory(root)) {
            return;
        }
        try (var walk = Files.walk(root)) {
            walk.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".java"))
                    .filter(path -> prefix == null
                            || path.getFileName().toString().startsWith(prefix))
                    .forEach(files::add);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot list " + root, e);
        }
    }

    private static void add(List<Path> files, Path path) {
        if (Files.isRegularFile(path)) {
            files.add(path);
        }
    }

    private static String relative(Path path) {
        return ROOT.relativize(path.toAbsolutePath().normalize()).toString().replace('\\', '/');
    }

    /**
     * Effective CPU and memory limits of the leaf cgroup of this process, not of the cgroup root.
     * A value of {@code max} means no limit is applied at that level.
     */
    private static Map<String, String> cgroup() {
        Path directory = cgroupDirectory();
        Map<String, String> values = new LinkedHashMap<>();
        for (String file : CGROUP_FILES) {
            values.put(file, read(directory.resolve(file)));
        }
        return values;
    }

    private static String cgroupPath() {
        String status = read(Path.of("/proc/self/cgroup"));
        for (String line : status.lines().toList()) {
            if (line.startsWith("0::")) {
                return line.substring(3);
            }
        }
        return "unavailable";
    }

    private static Path cgroupDirectory() {
        Path root = Path.of("/sys/fs/cgroup");
        String path = cgroupPath();
        if (path.startsWith("/")) {
            Path leaf = root.resolve(path.substring(1));
            if (Files.isDirectory(leaf)) {
                return leaf;
            }
        }
        return root;
    }

    private static String kernel() {
        return read(Path.of("/proc/sys/kernel/osrelease"));
    }

    private static String cpuModel() {
        String cpuInfo = read(Path.of("/proc/cpuinfo"));
        for (String line : cpuInfo.lines().toList()) {
            if (line.startsWith("model name")) {
                int separator = line.indexOf(':');
                if (separator > 0) {
                    return line.substring(separator + 1).trim();
                }
            }
        }
        return "unavailable";
    }

    private static long memoryTotalBytes() {
        String memInfo = read(Path.of("/proc/meminfo"));
        for (String line : memInfo.lines().toList()) {
            if (line.startsWith("MemTotal:")) {
                String[] parts = line.split("\\s+");
                if (parts.length >= 2) {
                    try {
                        return Long.parseLong(parts[1]) * 1024;
                    } catch (NumberFormatException e) {
                        return -1;
                    }
                }
            }
        }
        return -1;
    }

    private static Map<String, String> procStatus() {
        Map<String, String> values = new LinkedHashMap<>();
        String status = read(Path.of("/proc/self/status"));
        for (String line : status.lines().toList()) {
            int separator = line.indexOf(':');
            if (separator > 0) {
                values.put(line.substring(0, separator), line.substring(separator + 1).trim());
            }
        }
        return values;
    }

    private static String read(Path path) {
        try {
            return Files.isRegularFile(path)
                    ? Files.readString(path, StandardCharsets.UTF_8).trim() : "unavailable";
        } catch (IOException e) {
            return "unavailable: " + e.getMessage();
        }
    }

    private static String git(String... arguments) {
        List<String> command = new ArrayList<>();
        command.add("git");
        command.addAll(List.of(arguments));
        try {
            Process process = new ProcessBuilder(command)
                    .directory(ROOT.toFile())
                    .redirectErrorStream(true)
                    .start();
            String output = new String(process.getInputStream().readAllBytes(),
                    StandardCharsets.UTF_8).trim();
            return process.waitFor() == 0 ? output : "";
        } catch (Exception e) {
            return "";
        }
    }

    private static String sha256(String value) {
        return sha256(value.getBytes(StandardCharsets.UTF_8));
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }
}
