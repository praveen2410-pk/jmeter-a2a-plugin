package com.a2a.jmeter.listener;

import org.apache.jmeter.reporters.ResultCollector;
import org.apache.jmeter.samplers.SampleEvent;
import org.apache.jmeter.samplers.SampleResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;

/**
 * ResultCollector backing A2AWorkflowListener so stage metrics CSV export runs
 * in both JMeter GUI and headless non-GUI (jmeter -n) executions.
 */
public class A2AWorkflowCollector extends ResultCollector {

    private static final Logger log = LoggerFactory.getLogger(A2AWorkflowCollector.class);
    public static final String STAGE_CSV_FILE = "A2AWorkflowListener.stageCsvFile";

    public String getStageCsvFile() {
        return getPropertyAsString(STAGE_CSV_FILE, "").trim();
    }

    public void setStageCsvFile(String path) {
        setProperty(STAGE_CSV_FILE, path == null ? "" : path.trim());
    }

    @Override
    public void sampleOccurred(SampleEvent event) {
        super.sampleOccurred(event);
        String csvPath = getStageCsvFile();
        if (csvPath.isEmpty() || event == null || event.getResult() == null) {
            return;
        }
        SampleResult result = event.getResult();
        if (!isSampleWanted(result.isSuccessful())) {
            return;
        }
        try {
            A2ACsvExporter.appendSample(csvPath, result);
        } catch (IOException ex) {
            log.warn("Failed to append A2A stage metrics to {}: {}", csvPath, ex.getMessage());
        }
    }

    @Override
    public void testEnded() {
        A2ACsvExporter.close(getStageCsvFile());
        super.testEnded();
    }

    @Override
    public void testEnded(String host) {
        A2ACsvExporter.close(getStageCsvFile());
        super.testEnded(host);
    }
}
