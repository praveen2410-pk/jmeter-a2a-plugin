package com.a2a.jmeter.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class A2AResponseParserTest {

    @Test
    void parsesDirectMessageWithoutTask() {
        String json = """
                {
                  "jsonrpc": "2.0",
                  "id": "101",
                  "result": {
                    "message": {
                      "messageId": "msg-101",
                      "role": "agent",
                      "parts": [
                        { "kind": "text", "text": "Here are three available hotels in Paris." }
                      ]
                    }
                  }
                }
                """;

        A2AResponse resp = A2AResponseParser.parse(json);
        assertEquals(A2AResponse.ResponseType.MESSAGE, resp.getResponseType());
        assertNull(resp.getTaskId());
        assertEquals("Here are three available hotels in Paris.", resp.getTextContent());
    }

    @Test
    void parsesWorkingTaskAndV1TaskStatePrefix() {
        assertEquals(A2ATaskState.WORKING, A2ATaskState.fromString("TASK_STATE_WORKING"));
        assertEquals(A2ATaskState.COMPLETED, A2ATaskState.fromString("TASK_STATE_COMPLETED"));
        assertTrue(A2ATaskState.fromString("TASK_STATE_INPUT_REQUIRED").isInterrupted());
    }

    @Test
    void parsesJsonRpcError() {
        String json = """
                {
                  "jsonrpc": "2.0",
                  "id": "103",
                  "error": { "code": -32601, "message": "Method not found" }
                }
                """;

        A2AResponse resp = A2AResponseParser.parse(json);
        assertEquals(A2AResponse.ResponseType.ERROR, resp.getResponseType());
        assertTrue(resp.getErrorMessage().contains("Method not found"));
    }

    @Test
    void extractsContextIdAndParsesStreamEvents() {
        String taskJson = """
                {
                  "jsonrpc": "2.0",
                  "id": "104",
                  "result": {
                    "id": "task-42",
                    "contextId": "ctx-99",
                    "status": {
                      "state": "TASK_STATE_INPUT_REQUIRED",
                      "message": {
                        "role": "ROLE_AGENT",
                        "parts": [ { "text": "Which date?" } ]
                      }
                    }
                  }
                }
                """;
        A2AResponse taskResp = A2AResponseParser.parse(taskJson);
        assertEquals(A2AResponse.ResponseType.TASK, taskResp.getResponseType());
        assertEquals("task-42", taskResp.getTaskId());
        assertEquals("ctx-99", taskResp.getContextId());
        assertEquals(A2ATaskState.INPUT_REQUIRED, taskResp.getTaskState());

        String artifactEvent = """
                {"jsonrpc":"2.0","id":"1","result":{"artifactUpdate":{"taskId":"task-42","contextId":"ctx-99","artifact":{"parts":[{"text":"Hello "}]}}}}
                """;
        A2AResponseParser.StreamEvent ev = A2AResponseParser.parseStreamEvent(artifactEvent);
        assertEquals(A2AResponseParser.StreamEvent.EventKind.ARTIFACT_UPDATE, ev.getEventKind());
        assertEquals("task-42", ev.getTaskId());
        assertEquals("ctx-99", ev.getContextId());
        assertEquals("Hello ", ev.getTextChunk());

        A2AResponse nullId = A2AResponseParser.parse("""
                {"jsonrpc":"2.0","id":"1","result":{"id":null,"status":{"state":null}}}
                """);
        assertNull(nullId.getTaskId());
        assertEquals(A2ATaskState.UNKNOWN, nullId.getTaskState());
    }

    @Test
    void handlesMalformedEmptyAndLocaleSensitiveInputs() {
        assertEquals(A2AResponse.ResponseType.ERROR, A2AResponseParser.parse("").getResponseType());
        assertEquals(A2AResponse.ResponseType.ERROR, A2AResponseParser.parse("{not-json").getResponseType());
        assertEquals(A2AResponse.ResponseType.ERROR, A2AResponseParser.parse("{\"result\":null}").getResponseType());
        assertEquals(A2ATaskState.CANCELED, A2ATaskState.fromString("cancelled"));
        assertEquals(A2ATaskState.AUTH_REQUIRED, A2ATaskState.fromString("TASK_STATE_AUTH_REQUIRED"));

        java.util.Locale prev = java.util.Locale.getDefault();
        try {
            java.util.Locale.setDefault(new java.util.Locale("tr", "TR"));
            String historyTask = """
                    {
                      "id": "task-tr",
                      "status": { "state": "working" },
                      "history": [
                        { "role": "AGENT", "parts": [ { "text": "Fallback reply" } ] }
                      ]
                    }
                    """;
            A2AResponse resp = A2AResponseParser.parse(historyTask);
            assertEquals(A2AResponse.ResponseType.TASK, resp.getResponseType());
            assertEquals("Fallback reply", resp.getTextContent());
        } finally {
            java.util.Locale.setDefault(prev);
        }

        A2AResponseParser.StreamEvent su = A2AResponseParser.parseStreamEvent("""
                {"kind":"status-update","taskId":"t1","contextId":"c1","status":{"state":"working"},"final":false}
                """);
        assertEquals(A2AResponseParser.StreamEvent.EventKind.STATUS_UPDATE, su.getEventKind());
        assertEquals(A2ATaskState.WORKING, su.getTaskState());
        assertFalse(su.isFinalEvent());
    }
}
