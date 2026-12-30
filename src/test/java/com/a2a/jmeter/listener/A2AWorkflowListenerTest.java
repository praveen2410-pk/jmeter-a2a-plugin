package com.a2a.jmeter.listener;

import com.a2a.jmeter.sampler.A2ASampleResult;
import org.apache.jmeter.samplers.SampleResult;
import org.apache.jmeter.util.JMeterUtils;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;
import java.net.URI;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class A2AWorkflowListenerTest {

    @BeforeAll
    static void initJMeterLocale() {
        JMeterUtils.setLocale(Locale.ENGLISH);
    }

    @Test
    void displaysThreadUserAndLoopForMultiUserRuns() throws Exception {
        A2AWorkflowListener listener = new A2AWorkflowListener();

        A2ASampleResult user1Loop1 = new A2ASampleResult();
        user1Loop1.setSampleLabel("A2A Protocol Sampler");
        user1Loop1.setThreadName("Thread Group 1-1");
        user1Loop1.setIteration(1);
        user1Loop1.setProtocolUsed("JSON_RPC_V1_0");
        user1Loop1.setResponseTypeLabel("Async Task");
        user1Loop1.setAcMs(120);
        user1Loop1.setSmMs(45);
        user1Loop1.setTaMs(2);
        user1Loop1.setTtMs(500);
        user1Loop1.setPollCount(2);
        user1Loop1.setFinalTaskState("COMPLETED");
        user1Loop1.setWfMs(667);
        user1Loop1.setWorkflowOutcome(A2ASampleResult.WorkflowOutcome.SUCCESS);

        A2ASampleResult user2Loop1 = new A2ASampleResult();
        user2Loop1.setSampleLabel("A2A Protocol Sampler");
        user2Loop1.setThreadName("Thread Group 1-2");
        user2Loop1.setIteration(2);
        user2Loop1.setProtocolUsed("JSON_RPC_V1_0");
        user2Loop1.setResponseTypeLabel("SSE Stream");
        user2Loop1.setAgentCardCached(true);
        user2Loop1.setSmMs(320);
        user2Loop1.setTtftMs(85);
        user2Loop1.setWfMs(320);
        user2Loop1.setWorkflowOutcome(A2ASampleResult.WorkflowOutcome.SUCCESS);

        listener.add(user1Loop1);
        listener.add(user2Loop1);
        flushEdt();

        DefaultTableModel model = listener.getTableModel();
        assertEquals(2, model.getRowCount());
        assertEquals("Thread / User", model.getColumnName(1));
        assertEquals("Loop", model.getColumnName(2));
        assertEquals("TTFT (ms)", model.getColumnName(8));

        assertEquals(1, model.getValueAt(0, 0));
        assertEquals("Thread Group 1-1", model.getValueAt(0, 1));
        assertEquals(1, model.getValueAt(0, 2));
        assertEquals("A2A Protocol Sampler", model.getValueAt(0, 3));
        assertEquals("N/A", model.getValueAt(0, 8));

        assertEquals(2, model.getValueAt(1, 0));
        assertEquals("Thread Group 1-2", model.getValueAt(1, 1));
        assertEquals(2, model.getValueAt(1, 2));
        assertEquals("0 ms (Cached)", model.getValueAt(1, 6));
        assertEquals("85 ms", model.getValueAt(1, 8));
        assertTrue(listener.getSummaryText().contains("Avg TTFT: 85 ms"));
    }

    @Test
    void handlesStandardSampleResultAndBlankThreadFallback() throws Exception {
        A2AWorkflowListener listener = new A2AWorkflowListener();

        SampleResult standard = new SampleResult();
        standard.setSampleLabel("HTTP Request");
        standard.setThreadName("Thread Group 1-3");
        standard.setStampAndTime(1000L, 25L);
        standard.setSuccessful(true);

        A2ASampleResult missingThread = new A2ASampleResult();
        missingThread.setSampleLabel("A2A Protocol Sampler");
        missingThread.setThreadName("   ");
        missingThread.setIteration(0);
        missingThread.setWorkflowOutcome(A2ASampleResult.WorkflowOutcome.FAILURE);

        listener.add(standard);
        listener.add(missingThread);
        flushEdt();

        DefaultTableModel model = listener.getTableModel();
        assertEquals(2, model.getRowCount());

        assertEquals("Thread Group 1-3", model.getValueAt(0, 1));
        assertEquals("N/A", model.getValueAt(0, 2));
        assertEquals("HTTP Request", model.getValueAt(0, 3));
        assertEquals("Standard", model.getValueAt(0, 4));

        assertEquals("N/A", model.getValueAt(1, 1));
        assertEquals("N/A", model.getValueAt(1, 2));

        listener.clearData();
        flushEdt();
        assertEquals(0, model.getRowCount());
    }

    @Test
    void enforcesMaxRowCapWhileKeepingSummaryAccurate() throws Exception {
        A2AWorkflowListener listener = new A2AWorkflowListener(2);

        for (int i = 1; i <= 3; i++) {
            A2ASampleResult sample = new A2ASampleResult();
            sample.setSampleLabel("Sampler-" + i);
            sample.setThreadName("Thread Group 1-" + i);
            sample.setIteration(1);
            sample.setWfMs(100);
            sample.setWorkflowOutcome(A2ASampleResult.WorkflowOutcome.SUCCESS);
            listener.add(sample);
        }
        flushEdt();

        DefaultTableModel model = listener.getTableModel();
        assertEquals(2, model.getRowCount());
        assertEquals(2, model.getValueAt(0, 0));
        assertEquals("Thread Group 1-2", model.getValueAt(0, 1));
        assertEquals(3, model.getValueAt(1, 0));
        assertEquals("Thread Group 1-3", model.getValueAt(1, 1));
        assertTrue(listener.getSummaryText().startsWith("Samples: 3 | Success: 3"));
    }

    @Test
    void mergesFlattenedJtlSubResultsIntoSingleRowAndRestoresStageMetrics() throws Exception {
        A2AWorkflowListener listener = new A2AWorkflowListener();

        // 1. Streaming workflow reloaded from CSV .jtl (parent followed by AC and SM rows)
        SampleResult ssmParent = new SampleResult();
        ssmParent.setSampleLabel("SSM");
        ssmParent.setThreadName("Thread Group 1-1");
        ssmParent.setStampAndTime(1000L, 335L);
        ssmParent.setLatency(85L);
        ssmParent.setResponseCode("200");
        ssmParent.setResponseMessage("SSE Stream completed (4 events)");
        ssmParent.setSuccessful(true);

        SampleResult ssmAc = new SampleResult();
        ssmAc.setSampleLabel("AC - Agent Card Discovery");
        ssmAc.setThreadName("Thread Group 1-1");
        ssmAc.setStampAndTime(1000L, 15L);
        ssmAc.setURL(URI.create("http://127.0.0.1:8080/.well-known/agent-card.json").toURL());
        ssmAc.setSuccessful(true);

        SampleResult ssmSm = new SampleResult();
        ssmSm.setSampleLabel("SM - SendStreamingMessage (SSE)");
        ssmSm.setThreadName("Thread Group 1-1");
        ssmSm.setStampAndTime(1015L, 320L);
        ssmSm.setURL(URI.create("http://127.0.0.1:8080/v1/message:stream").toURL());
        ssmSm.setSuccessful(true);

        // 2. Async polling workflow reloaded from CSV .jtl (cached AC + SM + 2 GetTask polls)
        SampleResult asyncParent = new SampleResult();
        asyncParent.setSampleLabel("PollSampler");
        asyncParent.setThreadName("Thread Group 1-2");
        asyncParent.setStampAndTime(2000L, 600L);
        asyncParent.setResponseCode("200");
        asyncParent.setResponseMessage("Async Task completed");
        asyncParent.setSuccessful(true);

        SampleResult asyncAc = new SampleResult();
        asyncAc.setSampleLabel("AC - Agent Card (Cached)");
        asyncAc.setThreadName("Thread Group 1-2");
        asyncAc.setStampAndTime(2000L, 0L);
        asyncAc.setURL(URI.create("http://127.0.0.1:8080").toURL());
        asyncAc.setSuccessful(true);

        SampleResult asyncSm = new SampleResult();
        asyncSm.setSampleLabel("SM - SendMessage");
        asyncSm.setThreadName("Thread Group 1-2");
        asyncSm.setStampAndTime(2000L, 40L);
        asyncSm.setURL(URI.create("http://127.0.0.1:8080").toURL());
        asyncSm.setSuccessful(true);

        SampleResult poll1 = new SampleResult();
        poll1.setSampleLabel("TT - GetTask Poll #1");
        poll1.setThreadName("Thread Group 1-2");
        poll1.setStampAndTime(2200L, 10L);
        poll1.setSuccessful(true);

        SampleResult poll2 = new SampleResult();
        poll2.setSampleLabel("TT - GetTask Poll #2");
        poll2.setThreadName("Thread Group 1-2");
        poll2.setStampAndTime(2500L, 12L);
        poll2.setSuccessful(true);

        listener.add(ssmParent);
        listener.add(ssmAc);
        listener.add(ssmSm);
        listener.add(asyncParent);
        listener.add(asyncAc);
        listener.add(asyncSm);
        listener.add(poll1);
        listener.add(poll2);
        flushEdt();

        DefaultTableModel model = listener.getTableModel();
        assertEquals(2, model.getRowCount());

        // Row 0: SSM collapsed to 1 row with REST/SSE metrics restored
        assertEquals("Thread Group 1-1", model.getValueAt(0, 1));
        assertEquals("SSM", model.getValueAt(0, 3));
        assertEquals("HTTP_REST_V1", model.getValueAt(0, 4));
        assertEquals("SSE Stream", model.getValueAt(0, 5));
        assertEquals("15 ms", model.getValueAt(0, 6));
        assertEquals("320 ms", model.getValueAt(0, 7));
        assertEquals("85 ms", model.getValueAt(0, 8));
        assertEquals("N/A", model.getValueAt(0, 11));
        assertEquals("335 ms", model.getValueAt(0, 13));
        assertEquals("Success", model.getValueAt(0, 14));

        // Row 1: Async polling collapsed to 1 row with cached AC and 2 polls restored
        assertEquals("Thread Group 1-2", model.getValueAt(1, 1));
        assertEquals("PollSampler", model.getValueAt(1, 3));
        assertEquals("A2A (JTL)", model.getValueAt(1, 4));
        assertEquals("Async Task", model.getValueAt(1, 5));
        assertEquals("0 ms (Cached)", model.getValueAt(1, 6));
        assertEquals("40 ms", model.getValueAt(1, 7));
        assertEquals("560 ms", model.getValueAt(1, 10));
        assertEquals(2, model.getValueAt(1, 11));
        assertEquals("COMPLETED", model.getValueAt(1, 12));
        assertEquals("600 ms", model.getValueAt(1, 13));

        assertTrue(listener.getSummaryText().contains("Samples: 2 | Success: 2"));
        assertTrue(listener.getSummaryText().contains("Avg TTFT: 85 ms"));
        assertTrue(listener.getSummaryText().contains("Avg Polls: 1.0"));
    }

    @Test
    void ignoresOrphanSubResultsAndHandlesInterruptedJtlRow() throws Exception {
        A2AWorkflowListener listener = new A2AWorkflowListener();

        SampleResult orphan = new SampleResult();
        orphan.setSampleLabel("AC - Agent Card Discovery");
        orphan.setThreadName("Thread Group 1-9");
        orphan.setStampAndTime(1000L, 12L);
        orphan.setSuccessful(true);

        SampleResult interrupted = new SampleResult();
        interrupted.setSampleLabel("Turn1");
        interrupted.setThreadName("Thread Group 1-1");
        interrupted.setStampAndTime(1000L, 90L);
        interrupted.setResponseCode("409");
        interrupted.setResponseMessage("Task interrupted with state: INPUT_REQUIRED");
        interrupted.setSuccessful(false);

        SampleResult ac = new SampleResult();
        ac.setSampleLabel("AC - Agent Card Discovery");
        ac.setThreadName("Thread Group 1-1");
        ac.setStampAndTime(1000L, 10L);
        ac.setURL(URI.create("http://127.0.0.1:8080/.well-known/agent.json").toURL());
        ac.setSuccessful(true);

        listener.add(orphan);
        listener.add(interrupted);
        listener.add(ac);
        flushEdt();

        DefaultTableModel model = listener.getTableModel();
        assertEquals(1, model.getRowCount());
        assertEquals("Turn1", model.getValueAt(0, 3));
        assertEquals("JSON_RPC_V0_3", model.getValueAt(0, 4));
        assertEquals("Task", model.getValueAt(0, 5));
        assertEquals("10 ms", model.getValueAt(0, 6));
        assertEquals("N/A", model.getValueAt(0, 7));
        assertEquals("INPUT_REQUIRED", model.getValueAt(0, 12));
        assertEquals("Interrupted", model.getValueAt(0, 14));
        assertTrue(listener.getSummaryText().contains("Samples: 1 | Success: 0 | Failure: 0 | Interrupted: 1"));
    }

    @Test
    void createsA2AWorkflowCollectorTestElement() {
        A2AWorkflowListener listener = new A2AWorkflowListener();
        assertTrue(listener.createTestElement() instanceof A2AWorkflowCollector);
    }

    private static void flushEdt() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
        });
    }
}
