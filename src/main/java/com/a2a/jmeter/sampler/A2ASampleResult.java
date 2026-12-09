package com.a2a.jmeter.sampler;

import org.apache.jmeter.samplers.SampleResult;

/**
 * Extended SampleResult carrying A2A stage timings (in ms) and load-test diagnostics.
 * A value of -1 indicates the stage was Not Applicable (N/A) for this execution.
 */
public class A2ASampleResult extends SampleResult {

    public enum WorkflowOutcome {
        SUCCESS("Success"),
        FAILURE("Failure"),
        INTERRUPTED("Interrupted");

        private final String displayName;

        WorkflowOutcome(String displayName) {
            this.displayName = displayName;
        }

        public String getDisplayName() { return displayName; }
    }

    private long acMs = -1;
    private long smMs = -1;
    private long taMs = -1;
    private long ttMs = -1;
    private long ttftMs = -1;
    private long wfMs = 0;
    private int pollCount = 0;
    private boolean agentCardCached = false;
    private String protocolUsed = "JSON_RPC_V1_0";
    private String responseTypeLabel = "N/A";
    private WorkflowOutcome workflowOutcome = WorkflowOutcome.FAILURE;
    private String taskId;
    private String contextId;
    private String finalTaskState = "N/A";
    private int iteration = 0;

    public long getAcMs() { return acMs; }
    public void setAcMs(long acMs) { this.acMs = acMs; }

    public long getSmMs() { return smMs; }
    public void setSmMs(long smMs) { this.smMs = smMs; }

    public long getTaMs() { return taMs; }
    public void setTaMs(long taMs) { this.taMs = taMs; }

    public long getTtMs() { return ttMs; }
    public void setTtMs(long ttMs) { this.ttMs = ttMs; }

    public long getTtftMs() { return ttftMs; }
    public void setTtftMs(long ttftMs) { this.ttftMs = ttftMs; }

    public long getWfMs() { return wfMs; }
    public void setWfMs(long wfMs) { this.wfMs = wfMs; }

    public int getPollCount() { return pollCount; }
    public void setPollCount(int pollCount) { this.pollCount = pollCount; }

    public boolean isAgentCardCached() { return agentCardCached; }
    public void setAgentCardCached(boolean agentCardCached) { this.agentCardCached = agentCardCached; }

    public String getProtocolUsed() { return protocolUsed; }
    public void setProtocolUsed(String protocolUsed) { this.protocolUsed = protocolUsed; }

    public String getResponseTypeLabel() { return responseTypeLabel; }
    public void setResponseTypeLabel(String responseTypeLabel) { this.responseTypeLabel = responseTypeLabel; }

    public WorkflowOutcome getWorkflowOutcome() { return workflowOutcome; }
    public void setWorkflowOutcome(WorkflowOutcome workflowOutcome) { this.workflowOutcome = workflowOutcome; }

    public String getTaskId() { return taskId; }
    public void setTaskId(String taskId) { this.taskId = taskId; }

    public String getContextId() { return contextId; }
    public void setContextId(String contextId) { this.contextId = contextId; }

    public String getFinalTaskState() { return finalTaskState; }
    public void setFinalTaskState(String finalTaskState) { this.finalTaskState = finalTaskState; }

    public int getIteration() { return iteration; }
    public void setIteration(int iteration) { this.iteration = iteration; }

    public static String formatStageMs(long ms) {
        return ms < 0 ? "N/A" : ms + " ms";
    }
}
