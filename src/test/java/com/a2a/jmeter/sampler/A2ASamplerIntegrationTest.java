package com.a2a.jmeter.sampler;

import com.a2a.jmeter.model.A2AProtocolProfile;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.apache.jmeter.threads.JMeterContext;
import org.apache.jmeter.threads.JMeterContextService;
import org.apache.jmeter.threads.JMeterVariables;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * End-to-end HTTP integration tests validating A2ASampler workflows against a local mock server.
 */
class A2ASamplerIntegrationTest {

    private HttpServer server;
    private String baseUrl;
    private JMeterVariables previousVars;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        int port = server.getAddress().getPort();
        baseUrl = "http://127.0.0.1:" + port;

        JMeterContext ctx = JMeterContextService.getContext();
        previousVars = ctx.getVariables();
        ctx.setVariables(new JMeterVariables());
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
        JMeterContext ctx = JMeterContextService.getContext();
        ctx.setVariables(previousVars);
    }

    @Test
    void doesNotCacheMalformedAgentCardResponse() {
        AtomicInteger cardCalls = new AtomicInteger();
        server.createContext("/.well-known/agent-card.json", ex -> {
            int n = cardCalls.incrementAndGet();
            if (n == 1) {
                send(ex, 200, "text/html", "<html>gateway error</html>");
            } else {
                send(ex, 200, "application/json",
                        "{\"url\":\"" + baseUrl + "/rpc\",\"capabilities\":{\"streaming\":false}}");
            }
        });
        server.createContext("/rpc", ex -> send(ex, 200, "application/json", """
                {"jsonrpc":"2.0","id":"1","result":{"message":{"role":"agent","parts":[{"text":"pong"}]}}}
                """));
        server.start();

        A2ASampler sampler = createSampler(A2AProtocolProfile.JSON_RPC_V1_0, "/rpc");
        sampler.setProperty(A2ASampler.CACHE_SCOPE, A2ASampler.CACHE_PER_USER);

        A2ASampleResult first = (A2ASampleResult) sampler.sample(null);
        assertTrue(first.isSuccessful());
        assertFalse(first.isAgentCardCached());
        assertEquals("Direct Message", first.getResponseTypeLabel());

        // Because the first card was invalid JSON, the second call must refetch instead of hitting cache
        A2ASampleResult second = (A2ASampleResult) sampler.sample(null);
        assertTrue(second.isSuccessful());
        assertFalse(second.isAgentCardCached());
        assertEquals(2, cardCalls.get());

        // Now that a valid card was fetched, the third call hits cache
        A2ASampleResult third = (A2ASampleResult) sampler.sample(null);
        assertTrue(third.isSuccessful());
        assertTrue(third.isAgentCardCached());
        assertEquals(2, cardCalls.get());
    }

    @Test
    void restBindingUsesA2aJsonMediaTypeAvoidsDoubleV1AndEncodesTaskId() {
        AtomicReference<String> sendContentType = new AtomicReference<>();
        AtomicReference<String> pollPath = new AtomicReference<>();
        AtomicInteger pollCount = new AtomicInteger();

        server.createContext("/.well-known/agent-card.json", ex -> send(ex, 200, "application/json",
                "{\"supportedInterfaces\":[{\"url\":\"" + baseUrl + "/v1\",\"protocolBinding\":\"HTTP+JSON\",\"protocolVersion\":\"1.0\"}],\"capabilities\":{\"streaming\":false}}"));

        server.createContext("/v1/message:send", ex -> {
            sendContentType.set(ex.getRequestHeaders().getFirst("Content-Type"));
            send(ex, 200, A2ASampler.A2A_JSON_MEDIA_TYPE, """
                    {"id":"task/special 1","contextId":"ctx-rest","status":{"state":"TASK_STATE_WORKING"}}
                    """);
        });

        server.createContext("/v1/tasks/", ex -> {
            pollPath.set(ex.getRequestURI().getRawPath());
            int n = pollCount.incrementAndGet();
            if (n == 1) {
                send(ex, 200, A2ASampler.A2A_JSON_MEDIA_TYPE, """
                        {"id":"task/special 1","contextId":"ctx-rest","status":{"state":"TASK_STATE_WORKING"}}
                        """);
            } else {
                send(ex, 200, A2ASampler.A2A_JSON_MEDIA_TYPE, """
                        {"id":"task/special 1","contextId":"ctx-rest","status":{"state":"TASK_STATE_COMPLETED","message":{"parts":[{"text":"done-rest"}]}}}
                        """);
            }
        });
        server.start();

        A2ASampler sampler = createSampler(A2AProtocolProfile.HTTP_REST_V1, "/");
        sampler.setProperty(A2ASampler.POLL_INTERVAL_MS, "50");
        sampler.setProperty(A2ASampler.EXPECTED_SUBSTRING, "done-rest");

        A2ASampleResult result = (A2ASampleResult) sampler.sample(null);
        assertTrue(result.isSuccessful(), result.getResponseMessage());
        assertEquals(A2ASampler.A2A_JSON_MEDIA_TYPE, sendContentType.get());
        assertEquals("/v1/tasks/task%2Fspecial%201", pollPath.get());
        assertEquals(2, result.getPollCount());
        assertEquals("Async Task", result.getResponseTypeLabel());
        assertEquals("COMPLETED", result.getFinalTaskState());
        assertEquals("ctx-rest", JMeterContextService.getContext().getVariables().get("A2A_CONTEXT_ID"));
    }

    @Test
    void clearsStaleContextIdAndMarksInterruptedState() {
        JMeterVariables vars = JMeterContextService.getContext().getVariables();
        vars.put("A2A_CONTEXT_ID", "stale-ctx");
        vars.put("A2A_TASK_ID", "stale-task");

        server.createContext("/.well-known/agent-card.json", ex -> send(ex, 200, "application/json",
                "{\"url\":\"" + baseUrl + "/rpc\",\"capabilities\":{\"streaming\":false}}"));
        server.createContext("/rpc", ex -> send(ex, 200, "application/json", """
                {"jsonrpc":"2.0","id":"1","result":{"id":"task-int","status":{"state":"TASK_STATE_INPUT_REQUIRED","message":{"parts":[{"text":"Need more info"}]}}}}
                """));
        server.start();

        A2ASampler sampler = createSampler(A2AProtocolProfile.JSON_RPC_V1_0, "/rpc");
        A2ASampleResult result = (A2ASampleResult) sampler.sample(null);

        assertFalse(result.isSuccessful());
        assertEquals(A2ASampleResult.WorkflowOutcome.INTERRUPTED, result.getWorkflowOutcome());
        assertEquals("409", result.getResponseCode());
        assertEquals("INPUT_REQUIRED", result.getFinalTaskState());
        assertNull(vars.get("A2A_CONTEXT_ID"));
        assertEquals("task-int", vars.get("A2A_TASK_ID"));
    }

    @Test
    void sseFallbackToPollingAndStatusOnlyTtftIsNa() {
        server.createContext("/.well-known/agent-card.json", ex -> send(ex, 200, "application/json",
                "{\"url\":\"" + baseUrl + "/rpc\",\"capabilities\":{\"streaming\":true}}"));
        server.createContext("/rpc", ex -> {
            String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            if (body.contains("SendStreamingMessage")) {
                String sse = "data: {\"jsonrpc\":\"2.0\",\"id\":\"1\",\"result\":{\"statusUpdate\":{\"taskId\":\"task-sse\",\"contextId\":\"ctx-sse\",\"status\":{\"state\":\"TASK_STATE_WORKING\"},\"final\":false}}}\n\n";
                send(ex, 200, "text/event-stream", sse);
            } else {
                send(ex, 200, "application/json", """
                        {"jsonrpc":"2.0","id":"2","result":{"id":"task-sse","contextId":"ctx-sse","status":{"state":"TASK_STATE_COMPLETED","message":{"parts":[{"text":"polled-ok"}]}}}}
                        """);
            }
        });
        server.start();

        A2ASampler sampler = createSampler(A2AProtocolProfile.JSON_RPC_V1_0, "/rpc");
        sampler.setProperty(A2ASampler.POLL_INTERVAL_MS, "50");
        sampler.setProperty(A2ASampler.EXPECTED_SUBSTRING, "polled-ok");

        A2ASampleResult result = (A2ASampleResult) sampler.sample(null);
        assertTrue(result.isSuccessful(), result.getResponseMessage());
        assertEquals("SSE -> Async Task", result.getResponseTypeLabel());
        assertEquals(-1L, result.getTtftMs(), "Status-only SSE stream has no text tokens so TTFT should be N/A (-1)");
        assertEquals(1, result.getPollCount());
        assertEquals("COMPLETED", result.getFinalTaskState());
    }

    private A2ASampler createSampler(A2AProtocolProfile profile, String rpcPath) {
        A2ASampler sampler = new A2ASampler();
        sampler.setName("Test A2A Sampler");
        sampler.setProperty(A2ASampler.PROTOCOL_PROFILE, profile.getDisplayName());
        sampler.setProperty(A2ASampler.BASE_URL, baseUrl);
        sampler.setProperty(A2ASampler.AGENT_CARD_PATH, "/.well-known/agent-card.json");
        sampler.setProperty(A2ASampler.CACHE_SCOPE, A2ASampler.CACHE_DISABLED);
        sampler.setProperty(A2ASampler.RPC_PATH, rpcPath);
        sampler.setProperty(A2ASampler.PROMPT_TEXT, "hello");
        sampler.setProperty(A2ASampler.TASK_TIMEOUT_MS, "5000");
        return sampler;
    }

    private static void send(HttpExchange ex, int status, String contentType, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", contentType);
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }
}
