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

    public static A2AResponse parse(String jsonBody) {
        if (jsonBody == null || jsonBody.isBlank()) {
            return new A2AResponse(A2AResponse.ResponseType.ERROR, null, A2ATaskState.UNKNOWN,
                    null, "Empty response body");
        }

        try {
            JsonNode root = MAPPER.readTree(jsonBody);

            if (root.has("error") && !root.get("error").isNull()) {
                JsonNode err = root.get("error");
                String msg = err.has("message") ? err.get("message").asText() : err.toString();
                return new A2AResponse(A2AResponse.ResponseType.ERROR, null, A2ATaskState.UNKNOWN,
                        null, "JSON-RPC error: " + msg);
            }

            JsonNode result = root.has("result") ? root.get("result") : root;
            if (result == null || result.isNull()) {
                return new A2AResponse(A2AResponse.ResponseType.ERROR, null, A2ATaskState.UNKNOWN,
                        null, "Missing 'result' object in A2A response");
            }

            // Case A: Direct Message (result.message or direct Message object)
            if (result.has("message") && result.get("message").isObject()) {
                String text = extractTextFromParts(result.get("message").get("parts"));
                return new A2AResponse(A2AResponse.ResponseType.MESSAGE, null, null, text, null);
            }
            if (result.has("parts") && result.has("role") && !result.has("status")) {
                String text = extractTextFromParts(result.get("parts"));
                return new A2AResponse(A2AResponse.ResponseType.MESSAGE, null, null, text, null);
            }

            // Case B: Task (result.task or direct Task object with id & status)
            JsonNode taskNode = result.has("task") && result.get("task").isObject()
                    ? result.get("task")
                    : result;

            if (taskNode.has("id") && taskNode.has("status")) {
                String taskId = taskNode.get("id").asText();
                JsonNode statusNode = taskNode.get("status");
                String stateRaw = statusNode.has("state") ? statusNode.get("state").asText() : "";
                A2ATaskState state = A2ATaskState.fromString(stateRaw);
                String text = extractTaskText(taskNode, statusNode);
                return new A2AResponse(A2AResponse.ResponseType.TASK, taskId, state, text, null);
            }

            return new A2AResponse(A2AResponse.ResponseType.ERROR, null, A2ATaskState.UNKNOWN,
                    null, "Unrecognized A2A result payload (neither Message nor Task)");
        } catch (Exception e) {
            return new A2AResponse(A2AResponse.ResponseType.ERROR, null, A2ATaskState.UNKNOWN,
                    null, "Failed to parse A2A JSON response: " + e.getMessage());
        }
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
                if (entry.has("role") && entry.get("role").asText().toLowerCase().contains("agent")) {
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
