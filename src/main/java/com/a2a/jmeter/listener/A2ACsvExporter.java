package com.a2a.jmeter.listener;

import com.a2a.jmeter.sampler.A2ASampleResult;
import org.apache.jmeter.samplers.SampleResult;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe CSV exporter for A2A stage timings (used in both GUI export and headless CLI runs).
 */
public final class A2ACsvExporter {

    public static final String CSV_HEADER =
            "timestamp,threadUser,loop,sampler,protocol,responseType,acMs,smMs,taMs,ttMs,ttftMs,polls,taskState,wfMs,outcome,contextId,taskId";

    private static final Map<Path, BufferedWriter> WRITERS = new ConcurrentHashMap<>();
    private static final Map<Path, Object> FILE_LOCKS = new ConcurrentHashMap<>();

    private A2ACsvExporter() {
    }

    public static void appendSample(String filePath, SampleResult sample) throws IOException {
        if (filePath == null || filePath.isBlank() || sample == null) {
            return;
        }
        Path path = Path.of(filePath.trim()).toAbsolutePath().normalize();
        String line = formatRow(sample);
        Object lock = FILE_LOCKS.computeIfAbsent(path, k -> new Object());
        synchronized (lock) {
            BufferedWriter writer = WRITERS.get(path);
            if (writer == null) {
                Path parent = path.getParent();
                if (parent != null) {
                    Files.createDirectories(parent);
                }
                boolean writeHeader = !Files.exists(path) || Files.size(path) == 0L;
                writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE, StandardOpenOption.APPEND);
                if (writeHeader) {
                    writer.write(CSV_HEADER);
                    writer.newLine();
                }
                WRITERS.put(path, writer);
            }
            writer.write(line);
            writer.newLine();
            writer.flush();
        }
    }

    public static void close(String filePath) {
        if (filePath == null || filePath.isBlank()) {
            return;
        }
        Path path = Path.of(filePath.trim()).toAbsolutePath().normalize();
        Object lock = FILE_LOCKS.get(path);
        if (lock == null) {
            return;
        }
        synchronized (lock) {
            BufferedWriter writer = WRITERS.remove(path);
            if (writer != null) {
                try {
                    writer.flush();
                    writer.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    public static void closeAll() {
        for (Path path : WRITERS.keySet().toArray(Path[]::new)) {
            close(path.toString());
        }
        FILE_LOCKS.clear();
    }

    public static String formatRow(SampleResult sample) {
        String threadUser = (sample.getThreadName() == null || sample.getThreadName().isBlank())
                ? "N/A"
                : sample.getThreadName().trim();
        if (sample instanceof A2ASampleResult a2a) {
            return String.join(",",
                    String.valueOf(a2a.getTimeStamp()),
                    csvEscape(threadUser),
                    a2a.getIteration() > 0 ? String.valueOf(a2a.getIteration()) : "N/A",
                    csvEscape(a2a.getSampleLabel()),
                    csvEscape(a2a.getProtocolUsed()),
                    csvEscape(a2a.getResponseTypeLabel()),
                    formatNumOrNa(a2a.getAcMs()),
                    formatNumOrNa(a2a.getSmMs()),
                    formatNumOrNa(a2a.getTaMs()),
                    formatNumOrNa(a2a.getTtMs()),
                    formatNumOrNa(a2a.getTtftMs()),
                    a2a.getTtMs() < 0 ? "N/A" : String.valueOf(a2a.getPollCount()),
                    csvEscape(a2a.getFinalTaskState()),
                    String.valueOf(a2a.getWfMs()),
                    csvEscape(a2a.getWorkflowOutcome().getDisplayName()),
                    csvEscape(a2a.getContextId() == null ? "" : a2a.getContextId()),
                    csvEscape(a2a.getTaskId() == null ? "" : a2a.getTaskId())
            );
        }
        return String.join(",",
                String.valueOf(sample.getTimeStamp()),
                csvEscape(threadUser),
                "N/A",
                csvEscape(sample.getSampleLabel()),
                "Standard",
                "N/A",
                "N/A",
                String.valueOf(sample.getTime()),
                "N/A",
                "N/A",
                "N/A",
                "N/A",
                "N/A",
                String.valueOf(sample.getTime()),
                sample.isSuccessful() ? "Success" : "Failure",
                "",
                ""
        );
    }

    private static String formatNumOrNa(long val) {
        return val < 0 ? "N/A" : String.valueOf(val);
    }

    public static String csvEscape(String value) {
        if (value == null) return "";
        String safe = value;
        if (!safe.isEmpty()) {
            char first = safe.charAt(0);
            if (first == '=' || first == '+' || first == '-' || first == '@') {
                safe = "'" + safe;
            }
        }
        if (safe.contains(",") || safe.contains("\"") || safe.contains("\n") || safe.contains("\r")) {
            return "\"" + safe.replace("\"", "\"\"") + "\"";
        }
        return safe;
    }
}
