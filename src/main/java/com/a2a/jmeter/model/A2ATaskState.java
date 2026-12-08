package com.a2a.jmeter.model;

import java.util.Locale;

/**
 * Normalized A2A Task lifecycle states (supports both v0.3 and v1.0 TASK_STATE_* wire names).
 */
public enum A2ATaskState {
    SUBMITTED(false, false, false),
    WORKING(false, false, false),
    COMPLETED(true, true, false),
    FAILED(true, false, false),
    CANCELED(true, false, false),
    REJECTED(true, false, false),
    INPUT_REQUIRED(true, false, true),
    AUTH_REQUIRED(true, false, true),
    UNKNOWN(true, false, false);

    private final boolean terminalForPolling;
    private final boolean success;
    private final boolean interrupted;

    A2ATaskState(boolean terminalForPolling, boolean success, boolean interrupted) {
        this.terminalForPolling = terminalForPolling;
        this.success = success;
        this.interrupted = interrupted;
    }

    public boolean isTerminalForPolling() { return terminalForPolling; }
    public boolean isSuccess() { return success; }
    public boolean isInterrupted() { return interrupted; }

    public static A2ATaskState fromString(String raw) {
        if (raw == null || raw.isBlank()) {
            return UNKNOWN;
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT).replace('-', '_');
        if (normalized.startsWith("TASK_STATE_")) {
            normalized = normalized.substring("TASK_STATE_".length());
        }
        if ("CANCELLED".equals(normalized)) {
            return CANCELED;
        }
        try {
            return A2ATaskState.valueOf(normalized);
        } catch (IllegalArgumentException ex) {
            return UNKNOWN;
        }
    }
}
