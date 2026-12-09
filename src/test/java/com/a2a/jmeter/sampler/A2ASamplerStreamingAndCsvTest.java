package com.a2a.jmeter.sampler;

import com.a2a.jmeter.listener.A2ACsvExporter;
import com.a2a.jmeter.listener.A2AWorkflowCollector;
import com.a2a.jmeter.model.A2AProtocolProfile;
import com.a2a.jmeter.model.A2ATaskState;
import org.apache.jmeter.samplers.SampleEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class A2ASamplerStreamingAndCsvTest {

    @Test
    void parsesSseStreamAndRecordsTtftAndContextId() throws Exception {
        String sse = """
                data: {"jsonrpc":"2.0","id":"1","result":{"statusUpdate":{"taskId":"task-7","contextId":"ctx-7","status":{"state":"TASK_STATE_WORKING"},"final":false}}}

                data: {"jsonrpc":"2.0","id":"1","result":{"artifactUpdate":{"taskId":"task-7","contextId":"ctx-7","artifact":{"parts":[{"text":"Paris "}]}}}}

                data: {"jsonrpc":"2.0","id":"1","result":{"artifactUpdate":{"taskId":"task-7","contextId":"ctx-7","artifact":{"parts":[{"text":"hotels ready."}]}}}}

                data: {"jsonrpc":"2.0","id":"1","result":{"task":{"id":"task-7","contextId":"ctx-7","status":{"state":"TASK_STATE_COMPLETED"}}}}

                """;

        A2ASampleResult result = new A2ASampleResult();
        A2ASampler.StreamOutcome outcome = A2ASampler.processSseStream(
                new ByteArrayInputStream(sse.getBytes(StandardCharsets.UTF_8)),
                System.nanoTime(),
                result);

        assertNull(outcome.errorMessage());
        assertEquals(4, outcome.eventCount());
        assertEquals("task-7", result.getTaskId());
        assertEquals("ctx-7", result.getContextId());
        assertEquals(A2ATaskState.COMPLETED, outcome.finalState());
        assertEquals("Paris hotels ready.", outcome.text());
        assertTrue(result.getTtftMs() >= 0L);
    }

    @Test
    void buildsStreamingPayloadWithContextIdAndTaskId() throws Exception {
        String json = A2ASampler.buildSendMessagePayload(
                A2AProtocolProfile.JSON_RPC_V1_0,
                A2AProtocolProfile.JSON_RPC_V1_0.getStreamMethod(),
                "Follow up question",
                "ctx-123",
                "task-456",
                false);
        assertTrue(json.contains("\"SendStreamingMessage\""));
        assertTrue(json.contains("\"contextId\" : \"ctx-123\""));
        assertTrue(json.contains("\"taskId\" : \"task-456\""));
    }

    @Test
    void collectorExportsStageMetricsCsvInNonGuiRuns(@TempDir Path tempDir) throws Exception {
        Path csvPath = tempDir.resolve("a2a-stages.csv");
        A2AWorkflowCollector collector = new A2AWorkflowCollector();
        collector.setStageCsvFile(csvPath.toString());

        A2ASampleResult sample = new A2ASampleResult();
        sample.setSampleLabel("A2A Stream Sampler");
        sample.setThreadName("Thread Group 1-1");
        sample.setIteration(2);
        sample.setProtocolUsed("JSON_RPC_V1_0");
        sample.setResponseTypeLabel("SSE Stream");
        sample.setAcMs(0);
        sample.setSmMs(250);
        sample.setTtftMs(40);
        sample.setWfMs(250);
        sample.setFinalTaskState("COMPLETED");
        sample.setContextId("ctx-7");
        sample.setTaskId("task-7");
        sample.setWorkflowOutcome(A2ASampleResult.WorkflowOutcome.SUCCESS);
        sample.setSuccessful(true);

        collector.sampleOccurred(new SampleEvent(sample, "Thread Group 1-1"));
        collector.testEnded();

        List<String> lines = Files.readAllLines(csvPath, StandardCharsets.UTF_8);
        assertEquals(2, lines.size());
        assertEquals(A2ACsvExporter.CSV_HEADER, lines.get(0));
        assertTrue(lines.get(1).contains("Thread Group 1-1,2,A2A Stream Sampler,JSON_RPC_V1_0,SSE Stream,0,250,N/A,N/A,40,N/A,COMPLETED,250,Success,ctx-7,task-7"));
    }
}
