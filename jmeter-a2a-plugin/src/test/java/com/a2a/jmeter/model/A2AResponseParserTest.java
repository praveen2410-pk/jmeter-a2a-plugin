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
    void parsesWorkingTask() {
        String json = """
                {
                  "jsonrpc": "2.0",
                  "id": "102",
                  "result": {
                    "task": {
                      "id": "task-123",
                      "status": { "state": "working" }
                    }
                  }
                }
                """;

        A2AResponse resp = A2AResponseParser.parse(json);
        assertEquals(A2AResponse.ResponseType.TASK, resp.getResponseType());
        assertEquals("task-123", resp.getTaskId());
        assertEquals(A2ATaskState.WORKING, resp.getTaskState());
        assertFalse(resp.getTaskState().isTerminalForPolling());
    }

    @Test
    void parsesCompletedAndInterruptedTaskStates() {
        assertEquals(A2ATaskState.COMPLETED, A2ATaskState.fromString("completed"));
        assertTrue(A2ATaskState.COMPLETED.isSuccess());

        assertEquals(A2ATaskState.CANCELED, A2ATaskState.fromString("cancelled"));
        assertFalse(A2ATaskState.CANCELED.isSuccess());

        A2ATaskState inputReq = A2ATaskState.fromString("input-required");
        assertEquals(A2ATaskState.INPUT_REQUIRED, inputReq);
        assertTrue(inputReq.isInterrupted());
        assertFalse(inputReq.isSuccess());
    }

    @Test
    void parsesJsonRpcError() {
        String json = """
                {
                  "jsonrpc": "2.0",
                  "id": "103",
                  "error": { "code": -32602, "message": "Invalid params" }
                }
                """;

        A2AResponse resp = A2AResponseParser.parse(json);
        assertEquals(A2AResponse.ResponseType.ERROR, resp.getResponseType());
        assertTrue(resp.getErrorMessage().contains("Invalid params"));
    }

    @Test
    void extractsTextFromHistoryWhenArtifactsMissing() {
        String json = """
                {
                  "jsonrpc": "2.0",
                  "id": "104",
                  "result": {
                    "id": "task-999",
                    "status": { "state": "completed" },
                    "history": [
                      { "role": "user", "parts": [{ "kind": "text", "text": "Hi" }] },
                      { "role": "agent", "parts": [{ "kind": "text", "text": "Final answer" }] }
                    ]
                  }
                }
                """;

        A2AResponse resp = A2AResponseParser.parse(json);
        assertEquals(A2AResponse.ResponseType.TASK, resp.getResponseType());
        assertEquals(A2ATaskState.COMPLETED, resp.getTaskState());
        assertEquals("Final answer", resp.getTextContent());
    }
}
