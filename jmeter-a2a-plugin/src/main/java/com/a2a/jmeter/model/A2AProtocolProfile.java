package com.a2a.jmeter.model;

/**
 * Supported A2A protocol bindings and envelope profiles.
 */
public enum A2AProtocolProfile {
    JSON_RPC_2_0("A2A JSON-RPC 2.0 (message/send, tasks/get)", "message/send", "tasks/get", false),
    JSON_RPC_2_0_LEGACY("A2A JSON-RPC 2.0 Legacy (SendMessage, GetTask)", "SendMessage", "GetTask", false),
    HTTP_REST_V1("A2A HTTP+JSON REST (/v1/message:send, /v1/tasks/{id})", "v1/message:send", "v1/tasks", true);

    private final String displayName;
    private final String sendMethod;
    private final String getTaskMethod;
    private final boolean restBinding;

    A2AProtocolProfile(String displayName, String sendMethod, String getTaskMethod, boolean restBinding) {
        this.displayName = displayName;
        this.sendMethod = sendMethod;
        this.getTaskMethod = getTaskMethod;
        this.restBinding = restBinding;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getSendMethod() {
        return sendMethod;
    }

    public String getGetTaskMethod() {
        return getTaskMethod;
    }

    public boolean isRestBinding() {
        return restBinding;
    }

    public static A2AProtocolProfile fromDisplayName(String value) {
        if (value == null || value.isBlank()) {
            return JSON_RPC_2_0;
        }
        for (A2AProtocolProfile p : values()) {
            if (p.displayName.equals(value) || p.name().equalsIgnoreCase(value)) {
                return p;
            }
        }
        return JSON_RPC_2_0;
    }
}
