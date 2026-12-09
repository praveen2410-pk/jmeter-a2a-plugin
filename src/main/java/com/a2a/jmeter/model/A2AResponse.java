package com.a2a.jmeter.model;

/**
 * Parsed representation of an A2A SendMessage or GetTask response.
 */
public class A2AResponse {

    public enum ResponseType {
        MESSAGE,
        TASK,
        ERROR
    }

    private final ResponseType responseType;
    private final String taskId;
    private final String contextId;
    private final A2ATaskState taskState;
    private final String textContent;
    private final String errorMessage;

    public A2AResponse(ResponseType responseType, String taskId, A2ATaskState taskState,
                       String textContent, String errorMessage) {
        this(responseType, taskId, null, taskState, textContent, errorMessage);
    }

    public A2AResponse(ResponseType responseType, String taskId, String contextId, A2ATaskState taskState,
                       String textContent, String errorMessage) {
        this.responseType = responseType;
        this.taskId = taskId;
        this.contextId = contextId;
        this.taskState = taskState;
        this.textContent = textContent;
        this.errorMessage = errorMessage;
    }

    public ResponseType getResponseType() { return responseType; }
    public String getTaskId() { return taskId; }
    public String getContextId() { return contextId; }
    public A2ATaskState getTaskState() { return taskState; }
    public String getTextContent() { return textContent; }
    public String getErrorMessage() { return errorMessage; }
}
