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
}
