package com.a2a.jmeter.listener;

import com.a2a.jmeter.sampler.A2ASampleResult;
import org.apache.jmeter.samplers.Clearable;
import org.apache.jmeter.samplers.SampleResult;
import org.apache.jmeter.visualizers.gui.AbstractVisualizer;

import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;

/**
 * Custom JMeter Listener displaying standard A2A stage names, protocol binding,
 * poll counts, task states, and N/A for skipped conditional stages.
 */
public class A2AWorkflowListener extends AbstractVisualizer implements Clearable {

    static final int DEFAULT_MAX_ROWS = 5000;

    private static final String[] COLUMNS = {
            "#", "Thread / User", "Loop", "Sampler", "Protocol", "Response Type",
            "Agent Card (ms)", "Send Message (ms)", "Task Extract (ms)", "Task Polling (ms)",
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
            "Samples: 0 | Success: 0 | Failure: 0 | Interrupted: 0 | Avg Workflow: 0 ms | Avg Polls: 0.0");

    private final int maxRows;
    private int totalCount = 0;
    private int successCount = 0;
    private int failureCount = 0;
    private int interruptedCount = 0;
    private long totalWfMs = 0;
    private long totalPolls = 0;

    public A2AWorkflowListener() {
        this(DEFAULT_MAX_ROWS);
    }

    A2AWorkflowListener(int maxRows) {
        this.maxRows = Math.max(1, maxRows);
        setLayout(new BorderLayout(0, 5));
        setBorder(makeBorder());
        add(makeTitlePanel(), BorderLayout.NORTH);
        add(new JScrollPane(table), BorderLayout.CENTER);

        JPanel footer = new JPanel(new FlowLayout(FlowLayout.LEFT));
        footer.add(summaryLabel);
        add(footer, BorderLayout.SOUTH);
    }

    @Override
    public String getStaticLabel() { return "A2A Workflow Listener"; }

    @Override
    public String getLabelResource() { return null; }

    @Override
    public void add(SampleResult sample) {
        if (sample == null) return;
        SwingUtilities.invokeLater(() -> {
            totalCount++;
            String threadUser = formatThreadName(sample.getThreadName());
            if (sample instanceof A2ASampleResult a2a) {
                switch (a2a.getWorkflowOutcome()) {
                    case SUCCESS -> successCount++;
                    case INTERRUPTED -> interruptedCount++;
                    case FAILURE -> failureCount++;
                }
                totalWfMs += a2a.getWfMs();
                totalPolls += a2a.getPollCount();

                appendRow(new Object[]{
                        totalCount,
                        threadUser,
                        formatIteration(a2a.getIteration()),
                        a2a.getSampleLabel(),
                        a2a.getProtocolUsed(),
                        a2a.getResponseTypeLabel(),
                        a2a.isAgentCardCached() ? "0 ms (Cached)" : A2ASampleResult.formatStageMs(a2a.getAcMs()),
                        A2ASampleResult.formatStageMs(a2a.getSmMs()),
                        A2ASampleResult.formatStageMs(a2a.getTaMs()),
                        A2ASampleResult.formatStageMs(a2a.getTtMs()),
                        a2a.getTtMs() < 0 ? "N/A" : a2a.getPollCount(),
                        a2a.getFinalTaskState(),
                        A2ASampleResult.formatStageMs(a2a.getWfMs()),
                        a2a.getWorkflowOutcome().getDisplayName()
                });
            } else {
                if (sample.isSuccessful()) successCount++;
                else failureCount++;
                totalWfMs += sample.getTime();
                appendRow(new Object[]{
                        totalCount, threadUser, "N/A", sample.getSampleLabel(), "Standard", "N/A",
                        "N/A", sample.getTime() + " ms", "N/A", "N/A",
                        "N/A", "N/A", sample.getTime() + " ms",
                        sample.isSuccessful() ? "Success" : "Failure"
                });
            }
            updateSummary();
        });
    }

    @Override
    public void clearData() {
        SwingUtilities.invokeLater(() -> {
            tableModel.setRowCount(0);
            totalCount = 0;
            successCount = 0;
            failureCount = 0;
            interruptedCount = 0;
            totalWfMs = 0;
            totalPolls = 0;
            updateSummary();
        });
    }

    private void updateSummary() {
        long avgWf = totalCount > 0 ? totalWfMs / totalCount : 0;
        double avgPolls = totalCount > 0 ? (double) totalPolls / totalCount : 0.0;
        summaryLabel.setText(String.format(
                "Samples: %d | Success: %d | Failure: %d | Interrupted: %d | Avg Workflow: %d ms | Avg Polls: %.1f",
                totalCount, successCount, failureCount, interruptedCount, avgWf, avgPolls));
    }

    private void appendRow(Object[] row) {
        while (tableModel.getRowCount() >= maxRows) {
            tableModel.removeRow(0);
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
