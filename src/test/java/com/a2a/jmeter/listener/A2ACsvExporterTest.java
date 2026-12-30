package com.a2a.jmeter.listener;

import com.a2a.jmeter.sampler.A2ASampleResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class A2ACsvExporterTest {

    @Test
    void escapesCsvDelimitersAndNeutralizesFormulaInjection() {
        assertEquals("", A2ACsvExporter.csvEscape(null));
        assertEquals("plain", A2ACsvExporter.csvEscape("plain"));
        assertEquals("\"a,b\"", A2ACsvExporter.csvEscape("a,b"));
        assertEquals("\"a\"\"b\"", A2ACsvExporter.csvEscape("a\"b"));
        assertEquals("'=1+1", A2ACsvExporter.csvEscape("=1+1"));
        assertEquals("'+cmd", A2ACsvExporter.csvEscape("+cmd"));
        assertEquals("'-cmd", A2ACsvExporter.csvEscape("-cmd"));
        assertEquals("'@SUM(A1)", A2ACsvExporter.csvEscape("@SUM(A1)"));
        assertEquals("\"'=a,b\"", A2ACsvExporter.csvEscape("=a,b"));
    }

    @Test
    void appendsConcurrentlyWithoutCorruptingRowsAndClosesCleanly(@TempDir Path tempDir) throws Exception {
        Path csvFileA = tempDir.resolve("a.csv");
        Path csvFileB = tempDir.resolve("b.csv");

        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            List<Callable<Void>> tasks = new ArrayList<>();
            for (int i = 0; i < 40; i++) {
                final int idx = i;
                final Path target = (i % 2 == 0) ? csvFileA : csvFileB;
                tasks.add(() -> {
                    A2ASampleResult r = new A2ASampleResult();
                    r.setSampleLabel("Sampler-" + idx);
                    r.setThreadName("Thread-" + (idx % 4));
                    r.setIteration(idx + 1);
                    r.setProtocolUsed("JSON_RPC_V1_0");
                    r.setResponseTypeLabel("Direct Message");
                    r.setWfMs(10 + idx);
                    r.setWorkflowOutcome(A2ASampleResult.WorkflowOutcome.SUCCESS);
                    r.setContextId("ctx-" + idx);
                    r.setTaskId("task-" + idx);
                    A2ACsvExporter.appendSample(target.toString(), r);
                    return null;
                });
            }
            for (Future<Void> f : pool.invokeAll(tasks)) {
                f.get();
            }
        } finally {
            pool.shutdownNow();
            A2ACsvExporter.closeAll();
        }

        List<String> linesA = Files.readAllLines(csvFileA, StandardCharsets.UTF_8);
        List<String> linesB = Files.readAllLines(csvFileB, StandardCharsets.UTF_8);
        assertEquals(21, linesA.size());
        assertEquals(21, linesB.size());
        assertEquals(A2ACsvExporter.CSV_HEADER, linesA.get(0));
        assertEquals(A2ACsvExporter.CSV_HEADER, linesB.get(0));
        assertTrue(linesA.stream().skip(1).allMatch(line -> line.split(",", -1).length == 17));
        assertTrue(linesB.stream().skip(1).allMatch(line -> line.split(",", -1).length == 17));
    }
}
