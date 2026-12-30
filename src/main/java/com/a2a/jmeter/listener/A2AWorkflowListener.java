package com.a2a.jmeter.listener;

import com.a2a.jmeter.sampler.A2ASampleResult;
import org.apache.jmeter.samplers.Clearable;
import org.apache.jmeter.samplers.SampleResult;
import org.apache.jmeter.testelement.TestElement;
import org.apache.jmeter.visualizers.gui.AbstractVisualizer;

import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.io.BufferedWriter;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;

/**
 * Custom JMeter Listener displaying standard A2A stage names, TTFT for streaming,
 * protocol binding, poll counts, task states, N/A for skipped stages, and CSV export.
 */
public class A2AWorkflowListener extends AbstractVisualizer implements Clearable {

    static final int DEFAULT_MAX_ROWS = 5000;

    private static final int COL_PROTOCOL = 4;
    private static final int COL_RESPONSE_TYPE = 5;
    private static final int COL_AC_MS = 6;
    private static final int COL_SM_MS = 7;
    private static final int COL_TTFT_MS = 8;
    private static final int COL_TT_MS = 10;
    private static final int COL_POLLS = 11;
    private static final int COL_TASK_STATE = 12;

    private static final String[] COLUMNS = {
            "#", "Thread / User", "Loop", "Sampler", "Protocol", "Response Type",
            "Agent Card (ms)", "Send Message (ms)", "TTFT (ms)", "Task Extract (ms)", "Task Polling (ms)",
            "Polls", "Task State", "Total Workflow (ms)", "Outcome"
    };

    private final DefaultTableModel tableModel = new DefaultTableModel(COLUMNS, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };

    private final JTable table = new JTable(tableModel);
    private final JLabel summaryLabel = new JLabel(
            "Samples: 0 | Success: 0 | Failure: 0 | Interrupted: 0 | Avg Workflow: 0 ms | Avg TTFT: N/A | Avg Polls: 0.0");
    private final JTextField stageCsvField = new JTextField(24);
    private final JButton exportCsvButton = new JButton("Export Table CSV...");

    private final Map<String, PendingJtlRow> pendingByThread = new HashMap<>();

    private final int maxRows;
    private int totalCount = 0;
    private int successCount = 0;
    private int failureCount = 0;
    private int interruptedCount = 0;
    private long totalWfMs = 0;
    private long totalTtftMs = 0;
    private int ttftCount = 0;
    private long totalPolls = 0;

    public A2AWorkflowListener() {
        this(DEFAULT_MAX_ROWS);
    }

    A2AWorkflowListener(int maxRows) {
        this.maxRows = Math.max(1, maxRows);
        setModel(new A2AWorkflowCollector());
        setLayout(new BorderLayout(0, 5));
        setBorder(makeBorder());
        add(makeTitlePanel(), BorderLayout.NORTH);
        add(new JScrollPane(table), BorderLayout.CENTER);

        JPanel footer = new JPanel(new BorderLayout(5, 4));
        JPanel summaryPanel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        summaryPanel.add(summaryLabel);
        footer.add(summaryPanel, BorderLayout.NORTH);

        JPanel csvPanel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        csvPanel.add(new JLabel("Stage Metrics CSV (GUI & -n CLI):"));
        csvPanel.add(stageCsvField);
        exportCsvButton.addActionListener(e -> exportTableCsv());
        csvPanel.add(exportCsvButton);
        footer.add(csvPanel, BorderLayout.SOUTH);

        add(footer, BorderLayout.SOUTH);
    }

    @Override
    public String getStaticLabel() { return "A2A Workflow Listener"; }

    @Override
    public String getLabelResource() { return null; }

    @Override
    public TestElement createTestElement() {
        if (!(collector instanceof A2AWorkflowCollector)) {
            setModel(new A2AWorkflowCollector());
        }
        modifyTestElement(collector);
        return (TestElement) collector.clone();
    }

    @Override
    public void configure(TestElement element) {
        super.configure(element);
        stageCsvField.setText(element.getPropertyAsString(A2AWorkflowCollector.STAGE_CSV_FILE, ""));
    }

    @Override
    public void modifyTestElement(TestElement element) {
        super.modifyTestElement(element);
        element.setProperty(A2AWorkflowCollector.STAGE_CSV_FILE, stageCsvField.getText().trim());
    }

    @Override
    public void clearGui() {
        super.clearGui();
        stageCsvField.setText("");
    }

    @Override
    public void add(SampleResult sample) {
        if (sample == null) return;
        SwingUtilities.invokeLater(() -> {
            String threadUser = formatThreadName(sample.getThreadName());
            if (sample instanceof A2ASampleResult a2a) {
                pendingByThread.remove(threadUser);
                totalCount++;
                switch (a2a.getWorkflowOutcome()) {
                    case SUCCESS -> successCount++;
                    case INTERRUPTED -> interruptedCount++;
                    case FAILURE -> failureCount++;
                }
                totalWfMs += a2a.getWfMs();
                totalPolls += a2a.getPollCount();
                if (a2a.getTtftMs() >= 0) {
                    totalTtftMs += a2a.getTtftMs();
                    ttftCount++;
                }

                appendRow(new Object[]{
                        totalCount,
                        threadUser,
                        formatIteration(a2a.getIteration()),
                        a2a.getSampleLabel(),
                        a2a.getProtocolUsed(),
                        a2a.getResponseTypeLabel(),
                        a2a.isAgentCardCached() ? "0 ms (Cached)" : A2ASampleResult.formatStageMs(a2a.getAcMs()),
                        A2ASampleResult.formatStageMs(a2a.getSmMs()),
                        A2ASampleResult.formatStageMs(a2a.getTtftMs()),
                        A2ASampleResult.formatStageMs(a2a.getTaMs()),
                        A2ASampleResult.formatStageMs(a2a.getTtMs()),
                        a2a.getTtMs() < 0 ? "N/A" : a2a.getPollCount(),
                        a2a.getFinalTaskState(),
                        A2ASampleResult.formatStageMs(a2a.getWfMs()),
                        a2a.getWorkflowOutcome().getDisplayName()
                });
                updateSummary();
                return;
            }

            if (isA2ASubResultLabel(sample.getSampleLabel())) {
                PendingJtlRow pending = pendingByThread.get(threadUser);
                if (pending != null && pending.rowIndex >= 0 && pending.rowIndex < tableModel.getRowCount()) {
                    mergeSubResult(pending, sample);
                    updateSummary();
                }
                return;
            }

            addStandardOrJtlParentRow(threadUser, sample);
            updateSummary();
        });
    }

    @Override
    public void clearData() {
        SwingUtilities.invokeLater(() -> {
            tableModel.setRowCount(0);
            pendingByThread.clear();
            totalCount = 0;
            successCount = 0;
            failureCount = 0;
            interruptedCount = 0;
            totalWfMs = 0;
            totalTtftMs = 0;
            ttftCount = 0;
            totalPolls = 0;
            updateSummary();
        });
    }

    private void addStandardOrJtlParentRow(String threadUser, SampleResult sample) {
        totalCount++;
        PendingJtlRow pending = createPendingJtlRow(sample);
        if (pending.outcome == A2ASampleResult.WorkflowOutcome.SUCCESS) {
            successCount++;
        } else if (pending.outcome == A2ASampleResult.WorkflowOutcome.INTERRUPTED) {
            interruptedCount++;
        } else {
            failureCount++;
        }
        totalWfMs += pending.wfMs;

        String ttftDisplay = "N/A";
        if (pending.a2aDetected && "SSE Stream".equals(pending.responseTypeLabel)
                && pending.latencyMs >= 0 && (pending.success || pending.latencyMs > 0)) {
            pending.ttftRecorded = true;
            totalTtftMs += pending.latencyMs;
            ttftCount++;
            ttftDisplay = pending.latencyMs + " ms";
        }

        String smDisplay = pending.a2aDetected ? "N/A" : (pending.wfMs + " ms");
        appendRow(new Object[]{
                totalCount,
                threadUser,
                "N/A",
                sample.getSampleLabel(),
                pending.protocolLabel,
                pending.responseTypeLabel,
                "N/A",
                smDisplay,
                ttftDisplay,
                "N/A",
                "N/A",
                "N/A",
                pending.taskStateLabel,
                pending.wfMs + " ms",
                pending.outcome.getDisplayName()
        });
        pending.rowIndex = tableModel.getRowCount() - 1;
        pendingByThread.put(threadUser, pending);

        SampleResult[] subResults = sample.getSubResults();
        if (subResults != null) {
            for (SampleResult sub : subResults) {
                if (sub != null && isA2ASubResultLabel(sub.getSampleLabel())) {
                    mergeSubResult(pending, sub);
                }
            }
        }
    }

    private void mergeSubResult(PendingJtlRow pending, SampleResult sub) {
        int row = pending.rowIndex;
        if (!pending.a2aDetected) {
            pending.a2aDetected = true;
            if ("Standard".equals(pending.protocolLabel)) {
                pending.protocolLabel = "A2A (JTL)";
                tableModel.setValueAt(pending.protocolLabel, row, COL_PROTOCOL);
            }
            if (!pending.smSeen) {
                tableModel.setValueAt("N/A", row, COL_SM_MS);
            }
        }

        String subLabel = sub.getSampleLabel();
        String inferredProto = inferProtocolFromUrl(subLabel, sub.getUrlAsString(), pending.protocolLabel);
        if (!inferredProto.equals(pending.protocolLabel)) {
            pending.protocolLabel = inferredProto;
            tableModel.setValueAt(pending.protocolLabel, row, COL_PROTOCOL);
        }

        if ("AC - Agent Card (Cached)".equals(subLabel)) {
            pending.acMs = 0L;
            tableModel.setValueAt("0 ms (Cached)", row, COL_AC_MS);
            return;
        }
        if ("AC - Agent Card Discovery".equals(subLabel)) {
            pending.acMs = sub.getTime();
            tableModel.setValueAt(pending.acMs + " ms", row, COL_AC_MS);
            return;
        }
        if (subLabel.startsWith("SM - ")) {
            pending.smSeen = true;
            pending.smMs = sub.getTime();
            tableModel.setValueAt(pending.smMs + " ms", row, COL_SM_MS);
            if ("SM - SendStreamingMessage (SSE)".equals(subLabel)) {
                if ("N/A".equals(pending.responseTypeLabel)) {
                    pending.responseTypeLabel = "SSE Stream";
                    tableModel.setValueAt("SSE Stream", row, COL_RESPONSE_TYPE);
                }
                if (!pending.ttftRecorded && pending.latencyMs >= 0 && (pending.success || pending.latencyMs > 0)) {
                    pending.ttftRecorded = true;
                    totalTtftMs += pending.latencyMs;
                    ttftCount++;
                    tableModel.setValueAt(pending.latencyMs + " ms", row, COL_TTFT_MS);
                }
            }
            return;
        }
        if (subLabel.startsWith("TT - GetTask Poll #")) {
            pending.pollCount++;
            totalPolls++;
            pending.pollHttpSumMs += sub.getTime();
            tableModel.setValueAt(pending.pollCount, row, COL_POLLS);
            long ttMs = pending.smSeen
                    ? Math.max(pending.pollHttpSumMs, pending.wfMs - Math.max(0L, pending.acMs) - pending.smMs)
                    : pending.pollHttpSumMs;
            tableModel.setValueAt(Math.max(0L, ttMs) + " ms", row, COL_TT_MS);
            if ("N/A".equals(pending.responseTypeLabel) || "Task".equals(pending.responseTypeLabel)) {
                pending.responseTypeLabel = "Async Task";
                tableModel.setValueAt("Async Task", row, COL_RESPONSE_TYPE);
            }
        }
    }

    static boolean isA2ASubResultLabel(String label) {
        if (label == null) {
            return false;
        }
        return label.equals("AC - Agent Card Discovery")
                || label.equals("AC - Agent Card (Cached)")
                || label.equals("SM - SendMessage")
                || label.equals("SM - SendStreamingMessage (SSE)")
                || label.equals("SM - SendStreamingMessage (JSON)")
                || label.startsWith("TT - GetTask Poll #");
    }

    private static PendingJtlRow createPendingJtlRow(SampleResult sample) {
        String code = sample.getResponseCode() == null ? "" : sample.getResponseCode().trim();
        String msg = sample.getResponseMessage() == null ? "" : sample.getResponseMessage().trim();
        String msgLower = msg.toLowerCase(Locale.ROOT);

        A2ASampleResult.WorkflowOutcome outcome;
        if (sample.isSuccessful()) {
            outcome = A2ASampleResult.WorkflowOutcome.SUCCESS;
        } else if ("409".equals(code) || msgLower.contains("interrupted")) {
            outcome = A2ASampleResult.WorkflowOutcome.INTERRUPTED;
        } else {
            outcome = A2ASampleResult.WorkflowOutcome.FAILURE;
        }

        boolean a2aDetected = false;
        String responseType = "N/A";
        String taskState = "N/A";

        if (msg.startsWith("SSE Stream completed")) {
            a2aDetected = true;
            responseType = "SSE Stream";
        } else if (msg.startsWith("Streaming task interrupted with state:")
                || msg.startsWith("Streaming task ended with state:")) {
            a2aDetected = true;
            responseType = "SSE Stream";
            taskState = extractStateAfterColon(msg);
        } else if ("Direct Message validated".equals(msg)) {
            a2aDetected = true;
            responseType = "Direct Message";
        } else if ("Task completed in SendMessage".equals(msg)) {
            a2aDetected = true;
            responseType = "Blocking Task";
            taskState = "COMPLETED";
        } else if ("Async Task completed".equals(msg) || "Async Task resolved with Message".equals(msg)) {
            a2aDetected = true;
            responseType = "Async Task";
            taskState = "COMPLETED";
        } else if (msg.startsWith("Task polling timed out")) {
            a2aDetected = true;
            responseType = "Async Task";
            taskState = extractLastState(msg);
        } else if (msg.startsWith("Task interrupted during polling:")) {
            a2aDetected = true;
            responseType = "Async Task";
            taskState = extractStateAfterColon(msg);
        } else if (msg.startsWith("Task interrupted with state:")
                || msg.startsWith("Task ended with state:")) {
            a2aDetected = true;
            responseType = "Task";
            taskState = extractStateAfterColon(msg);
        } else if (msg.startsWith("Agent Card failed")
                || msg.startsWith("SendMessage failed")
                || msg.startsWith("SendStreamingMessage failed")
                || msg.startsWith("GetTask failed")
                || msg.startsWith("Non-terminal task missing")
                || msg.startsWith("Validation failed: expected text")
                || msg.startsWith("A2A error:")
                || msg.startsWith("Sampler interrupted:")) {
            a2aDetected = true;
        }

        String protocol = a2aDetected ? "A2A (JTL)" : "Standard";
        return new PendingJtlRow(sample.getTime(), sample.getLatency(), sample.isSuccessful(),
                a2aDetected, outcome, protocol, responseType, taskState);
    }

    private static String inferProtocolFromUrl(String subLabel, String url, String currentProtocol) {
        if (url == null || url.isBlank()) {
            return currentProtocol;
        }
        String lower = url.toLowerCase(Locale.ROOT);
        if (lower.contains("/v1/message:send") || lower.contains("/v1/message:stream") || lower.contains("/v1/tasks")
                || lower.contains("/message:send") || lower.contains("/message:stream") || lower.contains("/tasks/")) {
            return "HTTP_REST_V1";
        }
        if (!"HTTP_REST_V1".equals(currentProtocol) && subLabel.startsWith("AC - ")) {
            if (lower.contains("agent-card.json")) {
                return "JSON_RPC_V1_0";
            }
            if (lower.contains("/agent.json")) {
                return "JSON_RPC_V0_3";
            }
        }
        return currentProtocol;
    }

    private static String extractStateAfterColon(String msg) {
        int idx = msg.lastIndexOf(':');
        if (idx >= 0 && idx + 1 < msg.length()) {
            String val = msg.substring(idx + 1).trim();
            if (!val.isEmpty()) {
                return val;
            }
        }
        return "N/A";
    }

    private static String extractLastState(String msg) {
        String marker = "last state:";
        int idx = msg.indexOf(marker);
        if (idx >= 0) {
            int start = idx + marker.length();
            int end = msg.indexOf(')', start);
            String val = (end > start ? msg.substring(start, end) : msg.substring(start)).trim();
            if (!val.isEmpty()) {
                return val;
            }
        }
        return "N/A";
    }

    private static final class PendingJtlRow {
        int rowIndex = -1;
        final long wfMs;
        final long latencyMs;
        final boolean success;
        boolean a2aDetected;
        final A2ASampleResult.WorkflowOutcome outcome;
        boolean smSeen;
        boolean ttftRecorded;
        long acMs = -1;
        long smMs = -1;
        int pollCount = 0;
        long pollHttpSumMs = 0;
        String protocolLabel;
        String responseTypeLabel;
        final String taskStateLabel;

        private PendingJtlRow(long wfMs, long latencyMs, boolean success, boolean a2aDetected,
                              A2ASampleResult.WorkflowOutcome outcome, String protocolLabel,
                              String responseTypeLabel, String taskStateLabel) {
            this.wfMs = wfMs;
            this.latencyMs = latencyMs;
            this.success = success;
            this.a2aDetected = a2aDetected;
            this.outcome = outcome;
            this.protocolLabel = protocolLabel;
            this.responseTypeLabel = responseTypeLabel;
            this.taskStateLabel = taskStateLabel;
        }
    }

    private void updateSummary() {
        long avgWf = totalCount > 0 ? totalWfMs / totalCount : 0;
        String avgTtft = ttftCount > 0 ? (totalTtftMs / ttftCount) + " ms" : "N/A";
        double avgPolls = totalCount > 0 ? (double) totalPolls / totalCount : 0.0;
        summaryLabel.setText(String.format(
                "Samples: %d | Success: %d | Failure: %d | Interrupted: %d | Avg Workflow: %d ms | Avg TTFT: %s | Avg Polls: %.1f",
                totalCount, successCount, failureCount, interruptedCount, avgWf, avgTtft, avgPolls));
    }

    private void exportTableCsv() {
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new File("a2a-workflow-results.csv"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File target = chooser.getSelectedFile();
        try (BufferedWriter writer = Files.newBufferedWriter(target.toPath(), StandardCharsets.UTF_8)) {
            for (int c = 0; c < COLUMNS.length; c++) {
                if (c > 0) writer.write(',');
                writer.write(A2ACsvExporter.csvEscape(COLUMNS[c]));
            }
            writer.newLine();
            for (int r = 0; r < tableModel.getRowCount(); r++) {
                for (int c = 0; c < tableModel.getColumnCount(); c++) {
                    if (c > 0) writer.write(',');
                    Object val = tableModel.getValueAt(r, c);
                    writer.write(A2ACsvExporter.csvEscape(val == null ? "" : String.valueOf(val)));
                }
                writer.newLine();
            }
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Failed to export CSV: " + ex.getMessage(),
                    "Export Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void appendRow(Object[] row) {
        while (tableModel.getRowCount() >= maxRows) {
            tableModel.removeRow(0);
            Iterator<PendingJtlRow> it = pendingByThread.values().iterator();
            while (it.hasNext()) {
                PendingJtlRow pending = it.next();
                pending.rowIndex--;
                if (pending.rowIndex < 0) {
                    it.remove();
                }
            }
        }
        tableModel.addRow(row);
    }

    private static String formatThreadName(String threadName) {
        return (threadName == null || threadName.isBlank()) ? "N/A" : threadName.trim();
    }

    private static Object formatIteration(int iteration) {
        return iteration > 0 ? iteration : "N/A";
    }

    DefaultTableModel getTableModel() {
        return tableModel;
    }

    String getSummaryText() {
        return summaryLabel.getText();
    }
}
