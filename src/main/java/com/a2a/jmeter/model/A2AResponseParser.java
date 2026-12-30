package com.a2a.jmeter.model;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Parses A2A JSON-RPC 2.0 and HTTP+JSON REST responses into Message, Task, or Error.
 */
public class A2AResponseParser {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private A2AResponseParser() {
    }

    public static final class StreamEvent {
        public enum EventKind {
            MESSAGE,
            TASK,
            STATUS_UPDATE,
            ARTIFACT_UPDATE,
            ERROR
        }

        private final EventKind eventKind;
        private final String taskId;
        private final String contextId;
        private final A2ATaskState taskState;
        private final String textChunk;
        private final boolean append;
        private final boolean finalEvent;
        private final String errorMessage;

        public StreamEvent(EventKind eventKind, String taskId, String contextId, A2ATaskState taskState,
                           String textChunk, boolean append, boolean finalEvent, String errorMessage) {
            this.eventKind = eventKind;
            this.taskId = taskId;
            this.contextId = contextId;
            this.taskState = taskState;
            this.textChunk = textChunk;
            this.append = append;
            this.finalEvent = finalEvent;
            this.errorMessage = errorMessage;
        }

        public EventKind getEventKind() { return eventKind; }
        public String getTaskId() { return taskId; }
        public String getContextId() { return contextId; }
        public A2ATaskState getTaskState() { return taskState; }
        public String getTextChunk() { return textChunk; }
        public boolean isAppend() { return append; }
        public boolean isFinalEvent() { return finalEvent; }
        public String getErrorMessage() { return errorMessage; }
    }

    public static A2AResponse parse(String jsonBody) {
        if (jsonBody == null || jsonBody.isBlank()) {
            return new A2AResponse(A2AResponse.ResponseType.ERROR, null, null, A2ATaskState.UNKNOWN,
                    null, "Empty response body");
        }

        try {
            JsonNode root = MAPPER.readTree(jsonBody);

            if (root.has("error") && !root.get("error").isNull()) {
                JsonNode err = root.get("error");
                String msg = err.has("message") ? err.get("message").asText() : err.toString();
                return new A2AResponse(A2AResponse.ResponseType.ERROR, null, null, A2ATaskState.UNKNOWN,
                        null, "JSON-RPC error: " + msg);
            }

            JsonNode result = root.has("result") ? root.get("result") : root;
            if (result == null || result.isNull()) {
                return new A2AResponse(A2AResponse.ResponseType.ERROR, null, null, A2ATaskState.UNKNOWN,
                        null, "Missing 'result' object in A2A response");
            }

            // Case A: Direct Message (result.message or direct Message object)
            if (result.has("message") && result.get("message").isObject()) {
                JsonNode msgNode = result.get("message");
                String contextId = optionalText(msgNode, "contextId", optionalText(result, "contextId", null));
                String text = extractTextFromParts(msgNode.get("parts"));
                return new A2AResponse(A2AResponse.ResponseType.MESSAGE, null, contextId, null, text, null);
            }
            if (result.has("parts") && result.has("role") && !result.has("status")) {
                String contextId = optionalText(result, "contextId", null);
                String text = extractTextFromParts(result.get("parts"));
                return new A2AResponse(A2AResponse.ResponseType.MESSAGE, null, contextId, null, text, null);
            }

            // Case B: Task (result.task or direct Task object with id & status)
            JsonNode taskNode = result.has("task") && result.get("task").isObject()
                    ? result.get("task")
                    : result;

            if (taskNode.has("id") && taskNode.has("status")) {
                String taskId = optionalText(taskNode, "id", null);
                String contextId = optionalText(taskNode, "contextId", optionalText(result, "contextId", null));
                JsonNode statusNode = taskNode.get("status");
                String stateRaw = optionalText(statusNode, "state", "");
                A2ATaskState state = A2ATaskState.fromString(stateRaw);
                String text = extractTaskText(taskNode, statusNode);
                return new A2AResponse(A2AResponse.ResponseType.TASK, taskId, contextId, state, text, null);
            }

            return new A2AResponse(A2AResponse.ResponseType.ERROR, null, null, A2ATaskState.UNKNOWN,
                    null, "Unrecognized A2A result payload (neither Message nor Task)");
        } catch (Exception e) {
            return new A2AResponse(A2AResponse.ResponseType.ERROR, null, null, A2ATaskState.UNKNOWN,
                    null, "Failed to parse A2A JSON response: " + e.getMessage());
        }
    }

    public static StreamEvent parseStreamEvent(String jsonBody) {
        if (jsonBody == null || jsonBody.isBlank()) {
            return new StreamEvent(StreamEvent.EventKind.ERROR, null, null, A2ATaskState.UNKNOWN,
                    "", false, true, "Empty SSE event payload");
        }
        try {
            JsonNode root = MAPPER.readTree(jsonBody);
            if (root.has("error") && !root.get("error").isNull()) {
                JsonNode err = root.get("error");
                String msg = err.has("message") ? err.get("message").asText() : err.toString();
                return new StreamEvent(StreamEvent.EventKind.ERROR, null, null, A2ATaskState.UNKNOWN,
                        "", false, true, "JSON-RPC error: " + msg);
            }

            JsonNode result = root.has("result") ? root.get("result") : root;
            if (result == null || result.isNull()) {
                return new StreamEvent(StreamEvent.EventKind.ERROR, null, null, A2ATaskState.UNKNOWN,
                        "", false, true, "Missing 'result' in SSE event");
            }

            String kind = optionalText(result, "kind", "");
            if ((result.has("statusUpdate") && result.get("statusUpdate").isObject())
                    || "status-update".equalsIgnoreCase(kind)) {
                JsonNode su = result.has("statusUpdate") ? result.get("statusUpdate") : result;
                String taskId = optionalText(su, "taskId", null);
                String contextId = optionalText(su, "contextId", null);
                JsonNode statusNode = su.get("status");
                A2ATaskState state = statusNode != null && statusNode.has("state")
                        ? A2ATaskState.fromString(statusNode.get("state").asText())
                        : A2ATaskState.UNKNOWN;
                String text = statusNode != null && statusNode.has("message")
                        ? extractTextFromParts(statusNode.get("message").get("parts"))
                        : "";
                boolean isFinal = su.has("final") && su.get("final").asBoolean(false);
                return new StreamEvent(StreamEvent.EventKind.STATUS_UPDATE, taskId, contextId,
                        state, text, true, isFinal, null);
            }

            if ((result.has("artifactUpdate") && result.get("artifactUpdate").isObject())
                    || "artifact-update".equalsIgnoreCase(kind)) {
                JsonNode au = result.has("artifactUpdate") ? result.get("artifactUpdate") : result;
                String taskId = optionalText(au, "taskId", null);
                String contextId = optionalText(au, "contextId", null);
                JsonNode artifact = au.get("artifact");
                String text = artifact != null ? extractTextFromParts(artifact.get("parts")) : "";
                boolean append = !au.has("append") || au.get("append").asBoolean(true);
                boolean isFinal = au.has("lastChunk") && au.get("lastChunk").asBoolean(false);
                return new StreamEvent(StreamEvent.EventKind.ARTIFACT_UPDATE, taskId, contextId,
                        null, text, append, isFinal, null);
            }

            A2AResponse standard = parse(jsonBody);
            if (standard.getResponseType() == A2AResponse.ResponseType.MESSAGE) {
                return new StreamEvent(StreamEvent.EventKind.MESSAGE, null, standard.getContextId(),
                        null, standard.getTextContent(), false, true, null);
            }
            if (standard.getResponseType() == A2AResponse.ResponseType.TASK) {
                A2ATaskState state = standard.getTaskState() != null ? standard.getTaskState() : A2ATaskState.UNKNOWN;
                return new StreamEvent(StreamEvent.EventKind.TASK, standard.getTaskId(), standard.getContextId(),
                        state, standard.getTextContent(), false, state.isTerminalForPolling(), null);
            }
            return new StreamEvent(StreamEvent.EventKind.ERROR, null, null, A2ATaskState.UNKNOWN,
                    "", false, true, standard.getErrorMessage());
        } catch (Exception e) {
            return new StreamEvent(StreamEvent.EventKind.ERROR, null, null, A2ATaskState.UNKNOWN,
                    "", false, true, "Failed to parse SSE event: " + e.getMessage());
        }
    }

    private static String optionalText(JsonNode node, String field, String fallback) {
        if (node != null && node.has(field) && !node.get(field).isNull()) {
            String value = node.get(field).asText();
            if (!value.isBlank()) return value.trim();
        }
        return fallback;
    }

    private static String extractTaskText(JsonNode taskNode, JsonNode statusNode) {
        StringBuilder sb = new StringBuilder();
        if (statusNode != null && statusNode.has("message")) {
            String msgText = extractTextFromParts(statusNode.get("message").get("parts"));
            if (!msgText.isEmpty()) {
                sb.append(msgText);
            }
        }
        if (taskNode.has("artifacts") && taskNode.get("artifacts").isArray()) {
            for (JsonNode artifact : taskNode.get("artifacts")) {
                String artText = extractTextFromParts(artifact.get("parts"));
                if (!artText.isEmpty()) {
                    if (sb.length() > 0) sb.append("\n");
                    sb.append(artText);
                }
            }
        }
        if (sb.length() == 0 && taskNode.has("history") && taskNode.get("history").isArray()) {
            JsonNode history = taskNode.get("history");
            for (int i = history.size() - 1; i >= 0; i--) {
                JsonNode entry = history.get(i);
                if (entry.has("role") && entry.get("role").asText().toLowerCase(java.util.Locale.ROOT).contains("agent")) {
                    String histText = extractTextFromParts(entry.get("parts"));
                    if (!histText.isEmpty()) {
                        sb.append(histText);
                        break;
                    }
                }
            }
        }
        return sb.toString();
    }

    private static String extractTextFromParts(JsonNode partsNode) {
        if (partsNode == null || !partsNode.isArray()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (JsonNode part : partsNode) {
            if (part.has("text") && !part.get("text").isNull()) {
                if (sb.length() > 0) sb.append("\n");
                sb.append(part.get("text").asText());
            }
        }
        return sb.toString();
    }
}
