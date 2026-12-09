package com.a2a.jmeter.listener;

import com.a2a.jmeter.sampler.A2ASampleResult;
import org.apache.jmeter.samplers.SampleResult;
import org.apache.jmeter.util.JMeterUtils;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;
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

    private static void flushEdt() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
        });
    }
}
