package com.a2a.jmeter.model;

/**
 * Supported A2A protocol versions and transport bindings.
 */
public enum A2AProtocolProfile {
    JSON_RPC_V1_0("A2A v1.0 JSON-RPC 2.0 (SendMessage, GetTask)", "SendMessage", "SendStreamingMessage", "GetTask", false, true),
    JSON_RPC_V0_3("A2A v0.3 JSON-RPC 2.0 (message/send, tasks/get)", "message/send", "message/stream", "tasks/get", false, false),
    HTTP_REST_V1("A2A v1.0 HTTP+JSON REST (/v1/message:send, /v1/tasks/{id})", "v1/message:send", "v1/message:stream", "v1/tasks", true, true);

    private final String displayName;
    private final String sendMethod;
    private final String streamMethod;
    private final String getTaskMethod;
    private final boolean restBinding;
    private final boolean v1Protocol;

    A2AProtocolProfile(String displayName, String sendMethod, String streamMethod, String getTaskMethod,
                       boolean restBinding, boolean v1Protocol) {
        this.displayName = displayName;
        this.sendMethod = sendMethod;
        this.streamMethod = streamMethod;
        this.getTaskMethod = getTaskMethod;
        this.restBinding = restBinding;
        this.v1Protocol = v1Protocol;
    }

    public String getDisplayName() { return displayName; }
    public String getSendMethod() { return sendMethod; }
    public String getStreamMethod() { return streamMethod; }
    public String getGetTaskMethod() { return getTaskMethod; }
    public boolean isRestBinding() { return restBinding; }
    public boolean isV1Protocol() { return v1Protocol; }

    public static A2AProtocolProfile fromDisplayName(String value) {
        if (value == null || value.isBlank()) {
            return JSON_RPC_V1_0;
        }
        for (A2AProtocolProfile p : values()) {
            if (p.displayName.equals(value) || p.name().equalsIgnoreCase(value)) {
                return p;
            }
        }
        return JSON_RPC_V1_0;
    }
}
