package com.a2a.jmeter.sampler;

import com.a2a.jmeter.model.A2AProtocolProfile;
import com.a2a.jmeter.model.A2AResponse;
import com.a2a.jmeter.model.A2AResponseParser;
import com.a2a.jmeter.model.A2ATaskState;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.apache.jmeter.samplers.AbstractSampler;
import org.apache.jmeter.samplers.Entry;
import org.apache.jmeter.samplers.SampleResult;
import org.apache.jmeter.testelement.TestStateListener;
import org.apache.jmeter.threads.JMeterContext;
import org.apache.jmeter.threads.JMeterContextService;
import org.apache.jmeter.threads.JMeterVariables;

import java.net.URI;
import java.net.URL;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * JMeter Sampler implementing A2A v1.0 and v0.3 protocol workflows.
 */
public class A2ASampler extends AbstractSampler implements TestStateListener {

    public static final String PROTOCOL_PROFILE = "A2ASampler.protocolProfile";
    public static final String BASE_URL = "A2ASampler.baseUrl";
    public static final String AGENT_CARD_PATH = "A2ASampler.agentCardPath";
    public static final String CACHE_SCOPE = "A2ASampler.cacheScope";
    public static final String RPC_PATH = "A2ASampler.rpcPath";
    public static final String PROMPT_TEXT = "A2ASampler.promptText";
    public static final String RETURN_IMMEDIATELY = "A2ASampler.returnImmediately";
    public static final String POLL_INTERVAL_MS = "A2ASampler.pollIntervalMs";
    public static final String TASK_TIMEOUT_MS = "A2ASampler.taskTimeoutMs";
    public static final String EXPECTED_SUBSTRING = "A2ASampler.expectedSubstring";
    public static final String BEARER_TOKEN = "A2ASampler.bearerToken";

    public static final String CACHE_PER_USER = "Per Virtual User (Thread)";
    public static final String CACHE_GLOBAL = "Global (All Users)";
    public static final String CACHE_DISABLED = "Disabled";

    private static final String THREAD_VAR_PREFIX = "__A2A_CARD_CACHE__";
    private static final ObjectMapper MAPPER = new ObjectMapper();
    // Java 17 HttpClient has no close(); a shared client avoids SelectorManager thread leaks across JMeter threads.
    private static final HttpClient HTTP_CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .build();
    private static final Map<String, String> GLOBAL_CARD_CACHE = new ConcurrentHashMap<>();

    @Override
    public void testStarted() { GLOBAL_CARD_CACHE.clear(); }

    @Override
    public void testStarted(String host) { GLOBAL_CARD_CACHE.clear(); }

    @Override
    public void testEnded() { GLOBAL_CARD_CACHE.clear(); }

    @Override
    public void testEnded(String host) { GLOBAL_CARD_CACHE.clear(); }

    @Override
    public SampleResult sample(Entry entry) {
        A2ASampleResult result = new A2ASampleResult();
        result.setSampleLabel(getName());
        populateThreadMetadata(result);
        result.sampleStart();
        long wfStartNanos = System.nanoTime();

        A2AProtocolProfile profile = A2AProtocolProfile.fromDisplayName(
                getPropertyAsString(PROTOCOL_PROFILE, A2AProtocolProfile.JSON_RPC_V1_0.getDisplayName()));
        result.setProtocolUsed(profile.name());

        String baseUrl = trimTrailingSlash(getPropertyAsString(BASE_URL, "http://localhost:8080").trim());
        String cardPath = ensureLeadingSlash(getPropertyAsString(AGENT_CARD_PATH, "/.well-known/agent-card.json").trim());
        String cacheScope = getPropertyAsString(CACHE_SCOPE, CACHE_PER_USER);
        String configuredRpcPath = getPropertyAsString(RPC_PATH, "/").trim();
        String promptText = getPropertyAsString(PROMPT_TEXT, "Hello");
        boolean returnImmediately = getPropertyAsBoolean(RETURN_IMMEDIATELY, false);
        long pollIntervalMs = Math.max(50L, parsePositiveLong(POLL_INTERVAL_MS, 500L));
        long taskTimeoutMs = Math.max(1000L, parsePositiveLong(TASK_TIMEOUT_MS, 30000L));
        String expectedSubstring = getPropertyAsString(EXPECTED_SUBSTRING, "");
        String bearerToken = getPropertyAsString(BEARER_TOKEN, "");

        StringBuilder traceSamplerData = new StringBuilder();
        List<SampleResult> subResults = new ArrayList<>();

        try {
            // 1. Agent Card Discovery
            String cacheKey = baseUrl + "|" + cardPath + "|" + profile.name();
            String rpcEndpoint = baseUrl + ensureLeadingSlash(configuredRpcPath);
            String cachedUrl = getCachedEndpoint(cacheScope, cacheKey);

            if (cachedUrl != null) {
                result.setAcMs(0L);
                result.setAgentCardCached(true);
                rpcEndpoint = cachedUrl;
                addInfoSubResult(subResults, "AC - Agent Card (Cached)", rpcEndpoint, "Cache hit (" + cacheScope + ")");
                traceSamplerData.append("[Agent Card] Cache hit (").append(cacheScope).append(") -> ")
                        .append(rpcEndpoint).append("\n");
            } else {
                long acStart = System.nanoTime();
                String cardUrl = baseUrl + cardPath;
                HttpResponse<String> cardResp = sendGet(cardUrl, bearerToken, profile);
                long acMs = elapsedMs(acStart);
                result.setAcMs(acMs);
                addHttpSubResult(subResults, "AC - Agent Card Discovery", "GET", cardUrl, "", cardResp, acMs);
                traceSamplerData.append("[Agent Card] GET ").append(cardUrl).append(" -> HTTP ")
                        .append(cardResp.statusCode()).append(" (").append(acMs).append(" ms)\n");

                if (cardResp.statusCode() < 200 || cardResp.statusCode() >= 300) {
                    result.setSamplerData(traceSamplerData.toString());
                    return finishFailure(result, subResults, wfStartNanos, "Agent Card failed with HTTP " + cardResp.statusCode(),
                            cardResp.body());
                }

                String discoveredUrl = extractRpcUrlFromAgentCard(baseUrl, cardResp.body(), profile);
                if (discoveredUrl != null && !discoveredUrl.isBlank()) {
                    rpcEndpoint = discoveredUrl;
                }
                putCachedEndpoint(cacheScope, cacheKey, rpcEndpoint);
            }

            // 2. SendMessage
            String smUrl = profile.isRestBinding()
                    ? trimTrailingSlash(rpcEndpoint) + "/" + profile.getSendMethod()
                    : rpcEndpoint;
            String smPayload = buildSendMessagePayload(profile, promptText, returnImmediately);
            setUrlSafely(result, smUrl);
            traceSamplerData.append("\n[SendMessage] POST ").append(smUrl).append("\n").append(smPayload).append("\n");
            result.setSamplerData(traceSamplerData.toString());

            long smStart = System.nanoTime();
            HttpResponse<String> smResp = sendPostJson(smUrl, smPayload, bearerToken, profile);
            long smMs = elapsedMs(smStart);
            result.setSmMs(smMs);
            addHttpSubResult(subResults, "SM - SendMessage", "POST", smUrl, smPayload, smResp, smMs);

            if (smResp.statusCode() < 200 || smResp.statusCode() >= 300) {
                return finishFailure(result, subResults, wfStartNanos, "SendMessage failed with HTTP " + smResp.statusCode(),
                        smResp.body());
            }

            // 3. Inspect SM response: Message vs. Task
            long taStart = System.nanoTime();
            A2AResponse smParsed = A2AResponseParser.parse(smResp.body());

            if (smParsed.getResponseType() == A2AResponse.ResponseType.ERROR) {
                return finishFailure(result, subResults, wfStartNanos, smParsed.getErrorMessage(), smResp.body());
            }

            if (smParsed.getResponseType() == A2AResponse.ResponseType.MESSAGE) {
                result.setResponseTypeLabel("Direct Message");
                result.setFinalTaskState("N/A");
                result.setTaMs(-1L);
                result.setTtMs(-1L);
                result.setPollCount(0);

                if (!validateExpected(smParsed.getTextContent(), expectedSubstring)) {
                    return finishFailure(result, subResults, wfStartNanos,
                            "Validation failed: expected text '" + expectedSubstring + "' not found",
                            smResp.body());
                }
                return finishSuccess(result, subResults, wfStartNanos, "200", "Direct Message validated", smResp.body());
            }

            // Case B: Task returned by SendMessage
            long taMs = elapsedMs(taStart);
            result.setTaMs(taMs);
            result.setTaskId(smParsed.getTaskId());
            A2ATaskState state = smParsed.getTaskState() != null ? smParsed.getTaskState() : A2ATaskState.UNKNOWN;
            result.setFinalTaskState(state.name());

            if (state == A2ATaskState.COMPLETED) {
                result.setResponseTypeLabel("Blocking Task");
                result.setTtMs(-1L);
                result.setPollCount(0);
                if (!validateExpected(smParsed.getTextContent(), expectedSubstring)) {
                    return finishFailure(result, subResults, wfStartNanos,
                            "Validation failed: expected text '" + expectedSubstring + "' not found",
                            smResp.body());
                }
                return finishSuccess(result, subResults, wfStartNanos, "200", "Task completed in SendMessage", smResp.body());
            }

            if (state.isInterrupted()) {
                result.setResponseTypeLabel("Task");
                result.setTtMs(-1L);
                return finishInterrupted(result, subResults, wfStartNanos,
                        "Task interrupted with state: " + state.name(), smResp.body());
            }

            if (state.isTerminalForPolling()) {
                result.setResponseTypeLabel("Task");
                result.setTtMs(-1L);
                return finishFailure(result, subResults, wfStartNanos,
                        "Task ended with state: " + state.name(), smResp.body());
            }

            // Non-terminal -> Task Polling (TT)
            result.setResponseTypeLabel("Async Task");
            long ttStart = System.nanoTime();
            long deadline = System.currentTimeMillis() + taskTimeoutMs;
            String lastBody = smResp.body();
            String lastText = smParsed.getTextContent();
            int polls = 0;

            while (System.currentTimeMillis() < deadline) {
                long remainingMs = deadline - System.currentTimeMillis();
                if (remainingMs <= 0) break;
                Thread.sleep(Math.min(pollIntervalMs, remainingMs));
                polls++;
                result.setPollCount(polls);

                long pollStart = System.nanoTime();
                HttpResponse<String> gtResp;
                String gtUrl;
                String gtPayload = "";
                if (profile.isRestBinding()) {
                    gtUrl = trimTrailingSlash(rpcEndpoint) + "/" + profile.getGetTaskMethod() + "/" + smParsed.getTaskId();
                    gtResp = sendGet(gtUrl, bearerToken, profile);
                    long pollMs = elapsedMs(pollStart);
                    addHttpSubResult(subResults, "TT - GetTask Poll #" + polls, "GET", gtUrl, "", gtResp, pollMs);
                    traceSamplerData.append("\n[GetTask Poll #").append(polls).append("] GET ").append(gtUrl)
                            .append(" -> HTTP ").append(gtResp.statusCode()).append(" (").append(pollMs).append(" ms)\n");
                } else {
                    gtUrl = rpcEndpoint;
                    gtPayload = buildGetTaskPayload(profile.getGetTaskMethod(), smParsed.getTaskId());
                    gtResp = sendPostJson(gtUrl, gtPayload, bearerToken, profile);
                    long pollMs = elapsedMs(pollStart);
                    addHttpSubResult(subResults, "TT - GetTask Poll #" + polls, "POST", gtUrl, gtPayload, gtResp, pollMs);
                    traceSamplerData.append("\n[GetTask Poll #").append(polls).append("] POST ").append(gtUrl)
                            .append(" -> HTTP ").append(gtResp.statusCode()).append(" (").append(pollMs).append(" ms)\n");
                }
                result.setSamplerData(traceSamplerData.toString());
                lastBody = gtResp.body();

                if (gtResp.statusCode() < 200 || gtResp.statusCode() >= 300) {
                    result.setTtMs(elapsedMs(ttStart));
                    return finishFailure(result, subResults, wfStartNanos,
                            "GetTask failed with HTTP " + gtResp.statusCode(), lastBody);
                }

                A2AResponse gtParsed = A2AResponseParser.parse(lastBody);
                if (gtParsed.getResponseType() == A2AResponse.ResponseType.ERROR) {
                    result.setTtMs(elapsedMs(ttStart));
                    return finishFailure(result, subResults, wfStartNanos, gtParsed.getErrorMessage(), lastBody);
                }

                if (gtParsed.getResponseType() == A2AResponse.ResponseType.MESSAGE) {
                    result.setTtMs(elapsedMs(ttStart));
                    lastText = gtParsed.getTextContent();
                    if (!validateExpected(lastText, expectedSubstring)) {
                        return finishFailure(result, subResults, wfStartNanos,
                                "Validation failed: expected text '" + expectedSubstring + "' not found",
                                lastBody);
                    }
                    return finishSuccess(result, subResults, wfStartNanos, "200", "Async Task resolved with Message", lastBody);
                }

                state = gtParsed.getTaskState() != null ? gtParsed.getTaskState() : A2ATaskState.UNKNOWN;
                lastText = gtParsed.getTextContent();
                result.setFinalTaskState(state.name());

                if (state == A2ATaskState.COMPLETED) {
                    result.setTtMs(elapsedMs(ttStart));
                    if (!validateExpected(lastText, expectedSubstring)) {
                        return finishFailure(result, subResults, wfStartNanos,
                                "Validation failed: expected text '" + expectedSubstring + "' not found",
                                lastBody);
                    }
                    return finishSuccess(result, subResults, wfStartNanos, "200", "Async Task completed", lastBody);
                }

                if (state.isInterrupted()) {
                    result.setTtMs(elapsedMs(ttStart));
                    return finishInterrupted(result, subResults, wfStartNanos,
                            "Task interrupted during polling: " + state.name(), lastBody);
                }

                if (state.isTerminalForPolling()) {
                    result.setTtMs(elapsedMs(ttStart));
                    return finishFailure(result, subResults, wfStartNanos,
                            "Task ended with state: " + state.name(), lastBody);
                }
            }

            result.setTtMs(elapsedMs(ttStart));
            return finishFailure(result, subResults, wfStartNanos,
                    "Task polling timed out after " + taskTimeoutMs + " ms (last state: " + state + ")",
                    lastBody);

        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            return finishFailure(result, subResults, wfStartNanos, "Sampler interrupted: " + ie.getMessage(), "");
        } catch (Exception ex) {
            if (result.getSamplerData() == null || result.getSamplerData().isEmpty()) {
                result.setSamplerData(traceSamplerData.toString());
            }
            return finishFailure(result, subResults, wfStartNanos, "A2A error: " + ex.getMessage(), ex.toString());
        }
    }

    static void populateThreadMetadata(A2ASampleResult result) {
        JMeterContext context = JMeterContextService.getContext();
        if (context == null) return;
        if (context.getThread() != null && context.getThread().getThreadName() != null) {
            result.setThreadName(context.getThread().getThreadName());
        }
        JMeterVariables vars = context.getVariables();
        if (vars != null) {
            result.setIteration(vars.getIteration());
        }
    }

    private String getCachedEndpoint(String cacheScope, String cacheKey) {
        if (CACHE_DISABLED.equals(cacheScope)) return null;
        if (CACHE_GLOBAL.equals(cacheScope)) return GLOBAL_CARD_CACHE.get(cacheKey);
        JMeterVariables vars = JMeterContextService.getContext().getVariables();
        return vars != null ? vars.get(THREAD_VAR_PREFIX + cacheKey) : null;
    }

    private void putCachedEndpoint(String cacheScope, String cacheKey, String endpoint) {
        if (CACHE_DISABLED.equals(cacheScope) || endpoint == null) return;
        if (CACHE_GLOBAL.equals(cacheScope)) {
            GLOBAL_CARD_CACHE.put(cacheKey, endpoint);
            return;
        }
        JMeterVariables vars = JMeterContextService.getContext().getVariables();
        if (vars != null) vars.put(THREAD_VAR_PREFIX + cacheKey, endpoint);
    }

    private void addHttpSubResult(List<SampleResult> subResults, String label, String method, String url,
                                  String reqBody, HttpResponse<String> resp, long elapsedMs) {
        SampleResult sub = new SampleResult();
        sub.setSampleLabel(label);
        sub.setStampAndTime(System.currentTimeMillis() - elapsedMs, elapsedMs);
        setUrlSafely(sub, url);
        sub.setSamplerData(method + " " + url + (reqBody != null && !reqBody.isEmpty() ? "\n\n" + reqBody : ""));
        sub.setResponseCode(String.valueOf(resp.statusCode()));
        sub.setResponseMessage(resp.statusCode() >= 200 && resp.statusCode() < 300 ? "OK" : "HTTP " + resp.statusCode());
        sub.setResponseHeaders(formatHeaders(resp));
        sub.setResponseData(resp.body(), StandardCharsets.UTF_8.name());
        sub.setDataType(SampleResult.TEXT);
        sub.setSuccessful(resp.statusCode() >= 200 && resp.statusCode() < 300);
        subResults.add(sub);
    }

    private void addInfoSubResult(List<SampleResult> subResults, String label, String url, String info) {
        SampleResult sub = new SampleResult();
        sub.setSampleLabel(label);
        sub.setStampAndTime(System.currentTimeMillis(), 0L);
        setUrlSafely(sub, url);
        sub.setSamplerData(info);
        sub.setResponseCode("200");
        sub.setResponseMessage("Cached");
        sub.setResponseData(info, StandardCharsets.UTF_8.name());
        sub.setDataType(SampleResult.TEXT);
        sub.setSuccessful(true);
        subResults.add(sub);
    }

    private static String formatHeaders(HttpResponse<String> resp) {
        return resp.headers().map().entrySet().stream()
                .map(e -> e.getKey() + ": " + String.join(", ", e.getValue()))
                .collect(Collectors.joining("\n"));
    }

    private static void setUrlSafely(SampleResult sr, String url) {
        try { sr.setURL(new URL(url)); } catch (Exception ignored) {}
    }

    private long parsePositiveLong(String propertyName, long defaultValue) {
        String raw = getPropertyAsString(propertyName, "");
        if (raw == null || raw.isBlank()) return defaultValue;
        try {
            long parsed = Long.parseLong(raw.trim());
            return parsed > 0 ? parsed : defaultValue;
        } catch (NumberFormatException ex) {
            return defaultValue;
        }
    }

    private A2ASampleResult finishSuccess(A2ASampleResult result, List<SampleResult> subResults, long wfStartNanos,
                                          String code, String message, String responseBody) {
        return finalizeResult(result, subResults, wfStartNanos, A2ASampleResult.WorkflowOutcome.SUCCESS,
                true, code, message, responseBody == null ? "" : responseBody);
    }

    private A2ASampleResult finishFailure(A2ASampleResult result, List<SampleResult> subResults, long wfStartNanos,
                                          String message, String responseBody) {
        return finalizeResult(result, subResults, wfStartNanos, A2ASampleResult.WorkflowOutcome.FAILURE,
                false, "500", message, responseBody == null ? message : responseBody);
    }

    private A2ASampleResult finishInterrupted(A2ASampleResult result, List<SampleResult> subResults, long wfStartNanos,
                                              String message, String responseBody) {
        return finalizeResult(result, subResults, wfStartNanos, A2ASampleResult.WorkflowOutcome.INTERRUPTED,
                false, "409", message, responseBody == null ? message : responseBody);
    }

    private static A2ASampleResult finalizeResult(A2ASampleResult result, List<SampleResult> subResults, long wfStartNanos,
                                                  A2ASampleResult.WorkflowOutcome outcome, boolean successful,
                                                  String code, String message, String responseBody) {
        result.sampleEnd();
        String threadName = result.getThreadName();
        for (SampleResult sub : subResults) {
            if (threadName != null && !threadName.isBlank()) {
                sub.setThreadName(threadName);
            }
            result.addSubResult(sub, false);
        }
        result.setWfMs(elapsedMs(wfStartNanos));
        result.setWorkflowOutcome(outcome);
        result.setSuccessful(successful);
        result.setResponseCode(code);
        result.setResponseMessage(message);
        result.setResponseData(responseBody, StandardCharsets.UTF_8.name());
        result.setDataType(SampleResult.TEXT);
        return result;
    }

    private static HttpResponse<String> sendGet(String url, String bearerToken, A2AProtocolProfile profile) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(15))
                .GET();
        if (profile.isV1Protocol()) {
            builder.header("A2A-Version", "1.0");
        }
        if (bearerToken != null && !bearerToken.isBlank()) {
            builder.header("Authorization", "Bearer " + bearerToken.trim());
        }
        return HTTP_CLIENT.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private static HttpResponse<String> sendPostJson(String url, String jsonBody, String bearerToken,
                                                     A2AProtocolProfile profile) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(30))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(jsonBody, StandardCharsets.UTF_8));
        if (profile.isV1Protocol()) {
            builder.header("A2A-Version", "1.0");
        }
        if (bearerToken != null && !bearerToken.isBlank()) {
            builder.header("Authorization", "Bearer " + bearerToken.trim());
        }
        return HTTP_CLIENT.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    static String extractRpcUrlFromAgentCard(String baseUrl, String cardJson, A2AProtocolProfile profile) {
        try {
            JsonNode card = MAPPER.readTree(cardJson);
            String rawUrl = selectInterfaceUrl(card.get("supportedInterfaces"), profile);
            if ((rawUrl == null || rawUrl.isEmpty()) && card.has("url") && !card.get("url").isNull()) {
                rawUrl = card.get("url").asText().trim();
            }
            if (rawUrl != null && !rawUrl.isEmpty()) {
                return resolveCardUrl(baseUrl, rawUrl);
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private static String selectInterfaceUrl(JsonNode interfaces, A2AProtocolProfile profile) {
        if (interfaces == null || !interfaces.isArray() || interfaces.isEmpty()) {
            return null;
        }
        String firstUrl = null;
        String bindingMatchUrl = null;
        for (JsonNode entry : interfaces) {
            if (!entry.has("url") || entry.get("url").isNull()) continue;
            String url = entry.get("url").asText().trim();
            if (url.isEmpty()) continue;
            if (firstUrl == null) firstUrl = url;

            if (matchesBinding(entry, profile)) {
                if (matchesProtocolVersion(entry, profile)) {
                    return url;
                }
                if (bindingMatchUrl == null) bindingMatchUrl = url;
            }
        }
        return bindingMatchUrl != null ? bindingMatchUrl : firstUrl;
    }

    private static boolean matchesBinding(JsonNode entry, A2AProtocolProfile profile) {
        String binding = textOrEmpty(entry, "protocolBinding");
        if (binding.isEmpty()) {
            binding = textOrEmpty(entry, "transport");
        }
        if (binding.isEmpty()) return false;
        String normalized = binding.trim().toUpperCase(java.util.Locale.ROOT);
        if (profile.isRestBinding()) {
            return "HTTP+JSON".equals(normalized) || "REST".equals(normalized);
        }
        return "JSONRPC".equals(normalized) || "JSON-RPC".equals(normalized);
    }

    private static boolean matchesProtocolVersion(JsonNode entry, A2AProtocolProfile profile) {
        String version = textOrEmpty(entry, "protocolVersion").trim();
        if (version.isEmpty()) return false;
        return profile.isV1Protocol() ? version.startsWith("1.") : version.startsWith("0.");
    }

    private static String textOrEmpty(JsonNode node, String field) {
        return node.has(field) && !node.get(field).isNull() ? node.get(field).asText() : "";
    }

    private static String resolveCardUrl(String baseUrl, String rawUrl) {
        URI baseUri = URI.create(trimTrailingSlash(baseUrl) + "/");
        URI resolved = baseUri.resolve(rawUrl);
        // Protect against local dev cards (localhost / 127.0.0.1) when testing via remote proxy/Codespaces
        String resolvedHost = resolved.getHost();
        String baseHost = baseUri.getHost();
        if (resolvedHost != null && baseHost != null
                && ("localhost".equalsIgnoreCase(resolvedHost) || "127.0.0.1".equals(resolvedHost))
                && !("localhost".equalsIgnoreCase(baseHost) || "127.0.0.1".equals(baseHost))) {
            String path = resolved.getRawPath();
            return trimTrailingSlash(baseUrl) + (path != null && !path.isEmpty() ? path : "/");
        }
        return resolved.toString();
    }

    private static String buildSendMessagePayload(A2AProtocolProfile profile, String promptText,
                                                  boolean returnImmediately) throws Exception {
        ObjectNode message = MAPPER.createObjectNode();
        message.put("messageId", "msg-" + UUID.randomUUID());
        message.put("role", profile.isV1Protocol() ? "ROLE_USER" : "user");

        ArrayNode parts = message.putArray("parts");
        ObjectNode part = parts.addObject();
        if (!profile.isV1Protocol()) {
            part.put("kind", "text");
        }
        part.put("text", promptText);

        ObjectNode config = MAPPER.createObjectNode();
        config.put("returnImmediately", returnImmediately);

        if (profile.isRestBinding()) {
            ObjectNode restBody = MAPPER.createObjectNode();
            restBody.set("message", message);
            restBody.set("configuration", config);
            return MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(restBody);
        }

        ObjectNode root = MAPPER.createObjectNode();
        root.put("jsonrpc", "2.0");
        root.put("id", UUID.randomUUID().toString());
        root.put("method", profile.getSendMethod());

        ObjectNode params = root.putObject("params");
        params.set("message", message);
        params.set("configuration", config);

        return MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(root);
    }

    private static String buildGetTaskPayload(String method, String taskId) throws Exception {
        ObjectNode root = MAPPER.createObjectNode();
        root.put("jsonrpc", "2.0");
        root.put("id", UUID.randomUUID().toString());
        root.put("method", method);

        ObjectNode params = root.putObject("params");
        params.put("id", taskId);

        return MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(root);
    }

    private static boolean validateExpected(String actualText, String expectedSubstring) {
        if (expectedSubstring == null || expectedSubstring.isBlank()) return true;
        return actualText != null && actualText.contains(expectedSubstring);
    }

    private static long elapsedMs(long startNanos) {
        return Math.max(0L, (System.nanoTime() - startNanos) / 1_000_000L);
    }

    private static String trimTrailingSlash(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    private static String ensureLeadingSlash(String path) {
        if (path == null || path.isBlank()) return "/";
        return path.startsWith("/") ? path : "/" + path;
    }
}
