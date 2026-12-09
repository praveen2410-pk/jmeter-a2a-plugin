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

/**
 * Custom JMeter Listener displaying standard A2A stage names, TTFT for streaming,
 * protocol binding, poll counts, task states, N/A for skipped stages, and CSV export.
 */
public class A2AWorkflowListener extends AbstractVisualizer implements Clearable {

    static final int DEFAULT_MAX_ROWS = 5000;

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
        if (collector == null) {
            collector = new A2AWorkflowCollector();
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
            } else {
                if (sample.isSuccessful()) successCount++;
                else failureCount++;
                totalWfMs += sample.getTime();
                appendRow(new Object[]{
                        totalCount, threadUser, "N/A", sample.getSampleLabel(), "Standard", "N/A",
                        "N/A", sample.getTime() + " ms", "N/A", "N/A", "N/A",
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
            totalTtftMs = 0;
            ttftCount = 0;
            totalPolls = 0;
            updateSummary();
        });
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
