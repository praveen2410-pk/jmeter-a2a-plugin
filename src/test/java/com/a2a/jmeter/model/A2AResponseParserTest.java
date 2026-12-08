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
}
