package com.a2a.jmeter.sampler;

import com.a2a.jmeter.listener.A2ACsvExporter;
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
import org.apache.jmeter.util.JMeterUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * JMeter Sampler implementing A2A v1.0 and v0.3 protocol workflows
 * (automatically handling streaming SSE, sync replies, and async task polling).
 */
public class A2ASampler extends AbstractSampler implements TestStateListener {

    private static final Logger log = LoggerFactory.getLogger(A2ASampler.class);

    public static final String PROTOCOL_PROFILE = "A2ASampler.protocolProfile";
    public static final String BASE_URL = "A2ASampler.baseUrl";
    public static final String AGENT_CARD_PATH = "A2ASampler.agentCardPath";
    public static final String CACHE_SCOPE = "A2ASampler.cacheScope";
    public static final String RPC_PATH = "A2ASampler.rpcPath";
    public static final String PROMPT_TEXT = "A2ASampler.promptText";
    public static final String CONTEXT_ID = "A2ASampler.contextId";
    public static final String TASK_ID = "A2ASampler.taskId";
    public static final String RETURN_IMMEDIATELY = "A2ASampler.returnImmediately";
    public static final String STREAMING_MODE = "A2ASampler.streamingMode";
    public static final String POLL_INTERVAL_MS = "A2ASampler.pollIntervalMs";
    public static final String TASK_TIMEOUT_MS = "A2ASampler.taskTimeoutMs";
    public static final String EXPECTED_SUBSTRING = "A2ASampler.expectedSubstring";
    public static final String BEARER_TOKEN = "A2ASampler.bearerToken";
    public static final String CUSTOM_HEADERS = "A2ASampler.customHeaders";

    public static final String CACHE_PER_USER = "Per Virtual User (Thread)";
    public static final String CACHE_GLOBAL = "Global (All Users)";
    public static final String CACHE_DISABLED = "Disabled";
    public static final String A2A_METRICS_CSV_PROP = "a2a.metrics.csv";

    private static final String THREAD_VAR_PREFIX = "__A2A_CARD_CACHE__";
    private static final ObjectMapper MAPPER = new ObjectMapper();
    // Java 17 HttpClient has no close(); a shared client avoids SelectorManager thread leaks across JMeter threads.
    private static final HttpClient HTTP_CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .build();
    private static final Map<String, AgentCardInfo> GLOBAL_CARD_CACHE = new ConcurrentHashMap<>();

    @Override
    public void testStarted() { GLOBAL_CARD_CACHE.clear(); }

    @Override
    public void testStarted(String host) { GLOBAL_CARD_CACHE.clear(); }

    @Override
    public void testEnded() {
        GLOBAL_CARD_CACHE.clear();
        A2ACsvExporter.close(JMeterUtils.getProperty(A2A_METRICS_CSV_PROP));
    }

    @Override
    public void testEnded(String host) {
        GLOBAL_CARD_CACHE.clear();
        A2ACsvExporter.close(JMeterUtils.getProperty(A2A_METRICS_CSV_PROP));
    }

    @Override
    public SampleResult sample(Entry entry) {
        A2ASampleResult result = new A2ASampleResult();
        result.setSampleLabel(getName());
        populateThreadMetadata(result);
        result.sampleStart();
        long wfStartNanos = System.nanoTime();

        A2AProtocolProfile profile = A2AProtocolProfile.fromDisplayName(
                nonBlankOrDefault(getPropertyAsString(PROTOCOL_PROFILE, ""), A2AProtocolProfile.JSON_RPC_V1_0.getDisplayName()));
        result.setProtocolUsed(profile.name());

        String baseUrl = trimTrailingSlash(nonBlankOrDefault(getPropertyAsString(BASE_URL, ""), "http://localhost:8080"));
        String cardPath = ensureLeadingSlash(nonBlankOrDefault(getPropertyAsString(AGENT_CARD_PATH, ""), "/.well-known/agent-card.json"));
        String cacheScope = nonBlankOrDefault(getPropertyAsString(CACHE_SCOPE, ""), CACHE_PER_USER);
        String configuredRpcPath = nonBlankOrDefault(getPropertyAsString(RPC_PATH, ""), "/");
        String promptText = getPropertyAsString(PROMPT_TEXT, "Hello");
        String contextId = getPropertyAsString(CONTEXT_ID, "").trim();
        String taskId = getPropertyAsString(TASK_ID, "").trim();
        boolean returnImmediately = getPropertyAsBoolean(RETURN_IMMEDIATELY, false);
        long pollIntervalMs = Math.max(50L, parsePositiveLong(POLL_INTERVAL_MS, 500L));
        long taskTimeoutMs = Math.max(1000L, parsePositiveLong(TASK_TIMEOUT_MS, 30000L));
        String expectedSubstring = getPropertyAsString(EXPECTED_SUBSTRING, "");
        String bearerToken = getPropertyAsString(BEARER_TOKEN, "");
        Map<String, String> customHeaders = parseHeaders(getPropertyAsString(CUSTOM_HEADERS, ""));

        if (!contextId.isEmpty()) {
            result.setContextId(contextId);
        }
        if (!taskId.isEmpty()) {
            result.setTaskId(taskId);
        }

        StringBuilder traceSamplerData = new StringBuilder();
        List<SampleResult> subResults = new ArrayList<>();

        try {
            // 1. Agent Card Discovery
            String cacheKey = baseUrl + "|" + cardPath + "|" + profile.name();
            String rpcEndpoint = baseUrl + ensureLeadingSlash(configuredRpcPath);
            AgentCardInfo cardInfo = getCachedCardInfo(cacheScope, cacheKey);

            if (cardInfo != null) {
                result.setAcMs(0L);
                result.setAgentCardCached(true);
                if (cardInfo.rpcUrl() != null && !cardInfo.rpcUrl().isBlank()) {
                    rpcEndpoint = cardInfo.rpcUrl();
                }
                addInfoSubResult(subResults, "AC - Agent Card (Cached)", rpcEndpoint, "Cache hit (" + cacheScope + ")");
                traceSamplerData.append("[Agent Card] Cache hit (").append(cacheScope).append(") -> ")
                        .append(rpcEndpoint).append("\n");
            } else {
                long acStart = System.nanoTime();
                String cardUrl = baseUrl + cardPath;
                HttpResponse<String> cardResp = sendGet(cardUrl, bearerToken, customHeaders, profile);
                long acMs = elapsedMs(acStart);
                result.setAcMs(acMs);
                addHttpSubResult(subResults, "AC - Agent Card Discovery", "GET", cardUrl, "", cardResp, acMs);
                traceSamplerData.append("[Agent Card] GET ").append(cardUrl).append(" -> HTTP ")
                        .append(cardResp.statusCode()).append(" (").append(acMs).append(" ms)\n");

                if (cardResp.statusCode() < 200 || cardResp.statusCode() >= 300) {
                    result.setSamplerData(traceSamplerData.toString());
                    return finishFailure(result, subResults, wfStartNanos,
                            String.valueOf(cardResp.statusCode()),
                            "Agent Card failed with HTTP " + cardResp.statusCode(),
                            cardResp.body(), null);
                }

                AgentCardParseResult parsedCard = parseAgentCard(baseUrl, cardResp.body(), profile, rpcEndpoint);
                cardInfo = parsedCard.info();
                rpcEndpoint = cardInfo.rpcUrl();
                if (parsedCard.parsed()) {
                    putCachedCardInfo(cacheScope, cacheKey, cardInfo);
                } else {
                    log.warn("Agent Card from {} was not valid JSON; using fallback URL without caching.", cardUrl);
                }
            }

            boolean streamingMode = shouldUseStreaming(returnImmediately,
                    getPropertyAsBoolean(STREAMING_MODE, false), cardInfo);

            if (streamingMode) {
                return executeStreamingWorkflow(result, subResults, wfStartNanos, traceSamplerData,
                        profile, rpcEndpoint, promptText, contextId, taskId, returnImmediately,
                        pollIntervalMs, taskTimeoutMs, expectedSubstring, bearerToken, customHeaders);
            }

            // 2. SendMessage
            String smUrl = profile.isRestBinding()
                    ? buildRestUrl(rpcEndpoint, profile.getSendMethod())
                    : rpcEndpoint;
            String smPayload = buildSendMessagePayload(profile, profile.getSendMethod(), promptText,
                    contextId, taskId, returnImmediately);
            setUrlSafely(result, smUrl);
            traceSamplerData.append("\n[SendMessage] POST ").append(smUrl).append("\n").append(smPayload).append("\n");
            result.setSamplerData(traceSamplerData.toString());

            long smStart = System.nanoTime();
            HttpResponse<String> smResp = sendPostJson(smUrl, smPayload, bearerToken, customHeaders, profile, taskTimeoutMs);
            long smMs = elapsedMs(smStart);
            result.setSmMs(smMs);
            addHttpSubResult(subResults, "SM - SendMessage", "POST", smUrl, smPayload, smResp, smMs);

            if (smResp.statusCode() < 200 || smResp.statusCode() >= 300) {
                return finishFailure(result, subResults, wfStartNanos,
                        String.valueOf(smResp.statusCode()),
                        "SendMessage failed with HTTP " + smResp.statusCode(),
                        smResp.body(), null);
            }

            return handleParsedSendResponse(result, subResults, wfStartNanos, traceSamplerData,
                    profile, rpcEndpoint, smResp.body(), pollIntervalMs, taskTimeoutMs,
                    expectedSubstring, bearerToken, customHeaders);

        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            return finishFailure(result, subResults, wfStartNanos, "Sampler interrupted: " + ie.getMessage(), "", null);
        } catch (Exception ex) {
            if (result.getSamplerData() == null || result.getSamplerData().isEmpty()) {
                result.setSamplerData(traceSamplerData.toString());
            }
            return finishFailure(result, subResults, wfStartNanos, "A2A error: " + ex.getMessage(), ex.toString(), null);
        }
    }

    static boolean shouldUseStreaming(boolean returnImmediately, boolean legacyStreamingFlag, AgentCardInfo cardInfo) {
        if (returnImmediately) {
            return false;
        }
        return legacyStreamingFlag || (cardInfo != null && cardInfo.streamingSupported());
    }

    private A2ASampleResult handleParsedSendResponse(A2ASampleResult result, List<SampleResult> subResults,
                                                     long wfStartNanos, StringBuilder traceSamplerData,
                                                     A2AProtocolProfile profile, String rpcEndpoint,
                                                     String responseBody, long pollIntervalMs, long taskTimeoutMs,
                                                     String expectedSubstring, String bearerToken,
                                                     Map<String, String> customHeaders) throws Exception {
        long taStart = System.nanoTime();
        A2AResponse smParsed = A2AResponseParser.parse(responseBody);
        if (smParsed.getContextId() != null) {
            result.setContextId(smParsed.getContextId());
        }

        if (smParsed.getResponseType() == A2AResponse.ResponseType.ERROR) {
            return finishFailure(result, subResults, wfStartNanos, smParsed.getErrorMessage(), responseBody, null);
        }

        if (smParsed.getResponseType() == A2AResponse.ResponseType.MESSAGE) {
            result.setResponseTypeLabel("Direct Message");
            result.setFinalTaskState("N/A");
            result.setTaMs(-1L);
            result.setTtMs(-1L);
            result.setPollCount(0);

            String replyText = smParsed.getTextContent();
            if (!validateExpected(replyText, expectedSubstring)) {
                return finishFailure(result, subResults, wfStartNanos,
                        "Validation failed: expected text '" + expectedSubstring + "' not found",
                        responseBody, replyText);
            }
            return finishSuccess(result, subResults, wfStartNanos, "200", "Direct Message validated", responseBody, replyText);
        }

        long taMs = elapsedMs(taStart);
        result.setTaMs(taMs);
        result.setTaskId(smParsed.getTaskId());
        A2ATaskState state = smParsed.getTaskState() != null ? smParsed.getTaskState() : A2ATaskState.UNKNOWN;
        result.setFinalTaskState(state.name());

        if (state == A2ATaskState.COMPLETED) {
            result.setResponseTypeLabel("Blocking Task");
            result.setTtMs(-1L);
            result.setPollCount(0);
            String replyText = smParsed.getTextContent();
            if (!validateExpected(replyText, expectedSubstring)) {
                return finishFailure(result, subResults, wfStartNanos,
                        "Validation failed: expected text '" + expectedSubstring + "' not found",
                        responseBody, replyText);
            }
            return finishSuccess(result, subResults, wfStartNanos, "200", "Task completed in SendMessage", responseBody, replyText);
        }

        if (state.isInterrupted()) {
            result.setResponseTypeLabel("Task");
            result.setTtMs(-1L);
            return finishInterrupted(result, subResults, wfStartNanos,
                    "Task interrupted with state: " + state.name(), responseBody, smParsed.getTextContent());
        }

        if (state.isTerminalForPolling()) {
            result.setResponseTypeLabel("Task");
            result.setTtMs(-1L);
            return finishFailure(result, subResults, wfStartNanos,
                    "Task ended with state: " + state.name(), responseBody, smParsed.getTextContent());
        }

        if (smParsed.getTaskId() == null || smParsed.getTaskId().isBlank()) {
            result.setResponseTypeLabel("Task");
            result.setTtMs(-1L);
            return finishFailure(result, subResults, wfStartNanos,
                    "Non-terminal task missing 'id' for GetTask polling", responseBody, smParsed.getTextContent());
        }

        result.setResponseTypeLabel("Async Task");
        return pollGetTask(result, subResults, wfStartNanos, traceSamplerData, profile, rpcEndpoint,
                smParsed.getTaskId(), state, responseBody, smParsed.getTextContent(),
                pollIntervalMs, taskTimeoutMs, expectedSubstring, bearerToken, customHeaders);
    }

    private A2ASampleResult pollGetTask(A2ASampleResult result, List<SampleResult> subResults,
                                        long wfStartNanos, StringBuilder traceSamplerData,
                                        A2AProtocolProfile profile, String rpcEndpoint,
                                        String taskId, A2ATaskState initialState,
                                        String initialBody, String initialText,
                                        long pollIntervalMs, long taskTimeoutMs,
                                        String expectedSubstring, String bearerToken,
                                        Map<String, String> customHeaders) throws Exception {
        long ttStart = System.nanoTime();
        long deadline = System.currentTimeMillis() + taskTimeoutMs;
        A2ATaskState state = initialState;
        String lastBody = initialBody;
        String lastText = initialText;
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
                gtUrl = buildRestUrl(rpcEndpoint, profile.getGetTaskMethod() + "/" + encodePathSegment(taskId));
                gtResp = sendGet(gtUrl, bearerToken, customHeaders, profile, remainingMs);
                long pollMs = elapsedMs(pollStart);
                addHttpSubResult(subResults, "TT - GetTask Poll #" + polls, "GET", gtUrl, "", gtResp, pollMs);
                traceSamplerData.append("\n[GetTask Poll #").append(polls).append("] GET ").append(gtUrl)
                        .append(" -> HTTP ").append(gtResp.statusCode()).append(" (").append(pollMs).append(" ms)\n");
            } else {
                gtUrl = rpcEndpoint;
                gtPayload = buildGetTaskPayload(profile.getGetTaskMethod(), taskId);
                gtResp = sendPostJson(gtUrl, gtPayload, bearerToken, customHeaders, profile, remainingMs);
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
                        String.valueOf(gtResp.statusCode()),
                        "GetTask failed with HTTP " + gtResp.statusCode(), lastBody, lastText);
            }

            A2AResponse gtParsed = A2AResponseParser.parse(lastBody);
            if (gtParsed.getContextId() != null) {
                result.setContextId(gtParsed.getContextId());
            }
            if (gtParsed.getResponseType() == A2AResponse.ResponseType.ERROR) {
                result.setTtMs(elapsedMs(ttStart));
                return finishFailure(result, subResults, wfStartNanos, gtParsed.getErrorMessage(), lastBody, lastText);
            }

            if (gtParsed.getResponseType() == A2AResponse.ResponseType.MESSAGE) {
                result.setTtMs(elapsedMs(ttStart));
                lastText = gtParsed.getTextContent();
                if (!validateExpected(lastText, expectedSubstring)) {
                    return finishFailure(result, subResults, wfStartNanos,
                            "Validation failed: expected text '" + expectedSubstring + "' not found",
                            lastBody, lastText);
                }
                return finishSuccess(result, subResults, wfStartNanos, "200", "Async Task resolved with Message", lastBody, lastText);
            }

            state = gtParsed.getTaskState() != null ? gtParsed.getTaskState() : A2ATaskState.UNKNOWN;
            lastText = gtParsed.getTextContent();
            result.setFinalTaskState(state.name());

            if (state == A2ATaskState.COMPLETED) {
                result.setTtMs(elapsedMs(ttStart));
                if (!validateExpected(lastText, expectedSubstring)) {
                    return finishFailure(result, subResults, wfStartNanos,
                            "Validation failed: expected text '" + expectedSubstring + "' not found",
                            lastBody, lastText);
                }
                return finishSuccess(result, subResults, wfStartNanos, "200", "Async Task completed", lastBody, lastText);
            }

            if (state.isInterrupted()) {
                result.setTtMs(elapsedMs(ttStart));
                return finishInterrupted(result, subResults, wfStartNanos,
                        "Task interrupted during polling: " + state.name(), lastBody, lastText);
            }

            if (state.isTerminalForPolling()) {
                result.setTtMs(elapsedMs(ttStart));
                return finishFailure(result, subResults, wfStartNanos,
                        "Task ended with state: " + state.name(), lastBody, lastText);
            }
        }

        result.setTtMs(elapsedMs(ttStart));
        return finishFailure(result, subResults, wfStartNanos,
                "Task polling timed out after " + taskTimeoutMs + " ms (last state: " + state + ")",
                lastBody, lastText);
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

    private AgentCardInfo getCachedCardInfo(String cacheScope, String cacheKey) {
        if (CACHE_DISABLED.equals(cacheScope)) return null;
        if (CACHE_GLOBAL.equals(cacheScope)) return GLOBAL_CARD_CACHE.get(cacheKey);
        JMeterContext context = JMeterContextService.getContext();
        JMeterVariables vars = context != null ? context.getVariables() : null;
        return vars != null ? AgentCardInfo.decode(vars.get(THREAD_VAR_PREFIX + cacheKey)) : null;
    }

    private void putCachedCardInfo(String cacheScope, String cacheKey, AgentCardInfo info) {
        if (CACHE_DISABLED.equals(cacheScope) || info == null) return;
        if (CACHE_GLOBAL.equals(cacheScope)) {
            GLOBAL_CARD_CACHE.put(cacheKey, info);
            return;
        }
        JMeterContext context = JMeterContextService.getContext();
        JMeterVariables vars = context != null ? context.getVariables() : null;
        if (vars != null) vars.put(THREAD_VAR_PREFIX + cacheKey, info.encode());
    }

    record AgentCardInfo(String rpcUrl, boolean streamingSupported) {
        String encode() {
            return streamingSupported + "|" + (rpcUrl == null ? "" : rpcUrl);
        }

        static AgentCardInfo decode(String raw) {
            if (raw == null || raw.isBlank()) return null;
            String[] parts = raw.split("\\|", 2);
            if (parts.length < 2) return null;
            return new AgentCardInfo(parts[1], Boolean.parseBoolean(parts[0]));
        }
    }

    public static Map<String, String> parseHeaders(String rawHeaders) {
        Map<String, String> result = new LinkedHashMap<>();
        if (rawHeaders == null || rawHeaders.isBlank()) {
            return result;
        }
        Map<String, String> canonicalNames = new LinkedHashMap<>();
        for (String line : rawHeaders.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }
            int colonIdx = trimmed.indexOf(':');
            if (colonIdx <= 0) {
                continue;
            }
            String name = trimmed.substring(0, colonIdx).trim();
            String value = trimmed.substring(colonIdx + 1).trim();
            if (name.isEmpty()) {
                continue;
            }
            String lower = name.toLowerCase(Locale.ROOT);
            String previousName = canonicalNames.put(lower, name);
            if (previousName != null && !previousName.equals(name)) {
                result.remove(previousName);
            }
            result.put(name, value);
        }
        return result;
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

    private A2ASampleResult executeStreamingWorkflow(A2ASampleResult result, List<SampleResult> subResults,
                                                   long wfStartNanos, StringBuilder traceSamplerData,
                                                   A2AProtocolProfile profile, String rpcEndpoint,
                                                   String promptText, String contextId, String taskId,
                                                   boolean returnImmediately, long pollIntervalMs, long taskTimeoutMs,
                                                   String expectedSubstring, String bearerToken,
                                                   Map<String, String> customHeaders) throws Exception {
        String streamUrl = profile.isRestBinding()
                ? buildRestUrl(rpcEndpoint, profile.getStreamMethod())
                : rpcEndpoint;
        String streamPayload = buildSendMessagePayload(profile, profile.getStreamMethod(), promptText,
                contextId, taskId, returnImmediately);
        setUrlSafely(result, streamUrl);
        traceSamplerData.append("\n[SendStreamingMessage] POST ").append(streamUrl).append("\n")
                .append(streamPayload).append("\n");
        result.setSamplerData(traceSamplerData.toString());

        long smStart = System.nanoTime();
        HttpResponse<InputStream> resp = sendPostSse(streamUrl, streamPayload, bearerToken, customHeaders,
                profile, taskTimeoutMs);

        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
            String errBody;
            try (InputStream is = resp.body()) {
                errBody = new String(is.readAllBytes(), StandardCharsets.UTF_8);
            }
            long smMs = elapsedMs(smStart);
            result.setSmMs(smMs);
            addStreamingSubResult(subResults, "SM - SendStreamingMessage (SSE)", streamUrl, streamPayload,
                    resp.statusCode(), formatHeaders(resp), errBody, smMs);
            return finishFailure(result, subResults, wfStartNanos,
                    String.valueOf(resp.statusCode()),
                    "SendStreamingMessage failed with HTTP " + resp.statusCode(), errBody, null);
        }

        String contentType = resp.headers().firstValue("Content-Type").orElse("").toLowerCase(Locale.ROOT);
        if (!contentType.contains("text/event-stream")) {
            String jsonBody;
            try (InputStream is = resp.body()) {
                jsonBody = new String(is.readAllBytes(), StandardCharsets.UTF_8);
            }
            long smMs = elapsedMs(smStart);
            result.setSmMs(smMs);
            addStreamingSubResult(subResults, "SM - SendStreamingMessage (JSON)", streamUrl, streamPayload,
                    resp.statusCode(), formatHeaders(resp), jsonBody, smMs);
            return handleParsedSendResponse(result, subResults, wfStartNanos, traceSamplerData,
                    profile, rpcEndpoint, jsonBody, pollIntervalMs, taskTimeoutMs,
                    expectedSubstring, bearerToken, customHeaders);
        }

        StreamOutcome streamOutcome;
        try (InputStream is = resp.body()) {
            streamOutcome = processSseStream(is, smStart, result);
        }
        long streamMs = elapsedMs(smStart);
        result.setSmMs(streamMs);
        result.setTaMs(-1L);
        result.setTtMs(-1L);
        result.setPollCount(0);
        result.setResponseTypeLabel("SSE Stream");
        String timingLine = String.format(
                "[SSE Timing] First Event: +%d ms | First Token (TTFT): +%d ms | Last Event / Stream End: +%d ms | Events: %d",
                streamOutcome.firstEventMs(), result.getTtftMs(), streamMs, streamOutcome.eventCount());
        traceSamplerData.append(timingLine).append("\n");
        result.setSamplerData(traceSamplerData.toString());
        addStreamingSubResult(subResults, "SM - SendStreamingMessage (SSE)", streamUrl, streamPayload,
                resp.statusCode(), formatHeaders(resp), timingLine + "\n\n" + streamOutcome.rawLog(), streamMs);

        if (streamOutcome.errorMessage() != null) {
            return finishFailure(result, subResults, wfStartNanos, streamOutcome.errorMessage(),
                    streamOutcome.rawLog(), streamOutcome.text());
        }

        A2ATaskState state = streamOutcome.finalState();
        if (state != null) {
            result.setFinalTaskState(state.name());
            if (state.isInterrupted()) {
                return finishInterrupted(result, subResults, wfStartNanos,
                        "Streaming task interrupted with state: " + state.name(),
                        streamOutcome.rawLog(), streamOutcome.text());
            }
            if (!streamOutcome.terminalFrameSeen() && !state.isTerminalForPolling()
                    && result.getTaskId() != null && !result.getTaskId().isBlank()) {
                result.setResponseTypeLabel("SSE -> Async Task");
                return pollGetTask(result, subResults, wfStartNanos, traceSamplerData, profile, rpcEndpoint,
                        result.getTaskId(), state, streamOutcome.rawLog(), streamOutcome.text(),
                        pollIntervalMs, taskTimeoutMs, expectedSubstring, bearerToken, customHeaders);
            }
            if (state.isTerminalForPolling() && !state.isSuccess()) {
                return finishFailure(result, subResults, wfStartNanos,
                        "Streaming task ended with state: " + state.name(),
                        streamOutcome.rawLog(), streamOutcome.text());
            }
        } else {
            result.setFinalTaskState("N/A");
        }

        if (!validateExpected(streamOutcome.text(), expectedSubstring)) {
            return finishFailure(result, subResults, wfStartNanos,
                    "Validation failed: expected text '" + expectedSubstring + "' not found",
                    streamOutcome.rawLog(), streamOutcome.text());
        }
        return finishSuccess(result, subResults, wfStartNanos, "200",
                "SSE Stream completed (" + streamOutcome.eventCount() + " events)",
                streamOutcome.text().isEmpty() ? streamOutcome.rawLog() : streamOutcome.text(),
                streamOutcome.text());
    }

    static StreamOutcome processSseStream(InputStream stream, long smStartNanos, A2ASampleResult result) throws IOException {
        SseAccumulator acc = new SseAccumulator(smStartNanos, result);
        StringBuilder eventData = new StringBuilder();

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isEmpty()) {
                    if (eventData.length() > 0) {
                        String payload = eventData.toString();
                        eventData.setLength(0);
                        if (!acc.accept(payload)) {
                            break;
                        }
                    }
                    continue;
                }
                if (line.startsWith(":")) {
                    continue;
                }
                if (line.startsWith("data:")) {
                    String dataPart = line.substring(5);
                    if (dataPart.startsWith(" ")) dataPart = dataPart.substring(1);
                    if (eventData.length() > 0) eventData.append('\n');
                    eventData.append(dataPart);
                }
            }
            if (acc.errorMessage == null && eventData.length() > 0) {
                acc.accept(eventData.toString());
            }
        }

        return acc.finish();
    }

    private static final class SseAccumulator {
        private final long smStartNanos;
        private final A2ASampleResult result;
        private final StringBuilder rawLog = new StringBuilder();
        private final StringBuilder textBuilder = new StringBuilder();
        private long firstEventMs = -1L;
        private long firstTokenMs = -1L;
        private int eventCount = 0;
        private A2ATaskState finalState = null;
        private boolean terminalFrameSeen = false;
        private String errorMessage = null;

        private SseAccumulator(long smStartNanos, A2ASampleResult result) {
            this.smStartNanos = smStartNanos;
            this.result = result;
        }

        private boolean accept(String payload) {
            eventCount++;
            if (firstEventMs < 0) firstEventMs = elapsedMs(smStartNanos);
            rawLog.append("data: ").append(payload).append("\n\n");

            A2AResponseParser.StreamEvent ev = A2AResponseParser.parseStreamEvent(payload);
            if (ev.getTaskId() != null) result.setTaskId(ev.getTaskId());
            if (ev.getContextId() != null) result.setContextId(ev.getContextId());
            if (ev.getTaskState() != null) finalState = ev.getTaskState();
            if (ev.isFinalEvent()) terminalFrameSeen = true;
            if (ev.getEventKind() == A2AResponseParser.StreamEvent.EventKind.ERROR) {
                errorMessage = ev.getErrorMessage();
                return false;
            }
            if (ev.getTextChunk() != null && !ev.getTextChunk().isEmpty()) {
                if (firstTokenMs < 0) firstTokenMs = elapsedMs(smStartNanos);
                if (ev.isAppend()) {
                    textBuilder.append(ev.getTextChunk());
                } else {
                    textBuilder.setLength(0);
                    textBuilder.append(ev.getTextChunk());
                }
            }
            return true;
        }

        private StreamOutcome finish() {
            long firstEv = firstEventMs >= 0 ? firstEventMs : elapsedMs(smStartNanos);
            long ttftMs = firstTokenMs >= 0 ? firstTokenMs : firstEv;
            result.setTtftMs(ttftMs);
            result.setLatency(ttftMs);
            if (eventCount == 0 && errorMessage == null) {
                errorMessage = "SSE stream ended with 0 data events";
            }
            return new StreamOutcome(eventCount, firstEv, finalState, terminalFrameSeen,
                    textBuilder.toString(), rawLog.toString(), errorMessage);
        }
    }

    record StreamOutcome(int eventCount, long firstEventMs, A2ATaskState finalState, boolean terminalFrameSeen,
                         String text, String rawLog, String errorMessage) {
    }

    private void addStreamingSubResult(List<SampleResult> subResults, String label, String url, String reqBody,
                                       int statusCode, String headers, String respBody, long elapsedMs) {
        addHttpSubResultRaw(subResults, label, "POST", url, reqBody, statusCode, headers, respBody, elapsedMs);
    }

    private void addHttpSubResult(List<SampleResult> subResults, String label, String method, String url,
                                  String reqBody, HttpResponse<String> resp, long elapsedMs) {
        addHttpSubResultRaw(subResults, label, method, url, reqBody, resp.statusCode(),
                formatHeaders(resp), resp.body(), elapsedMs);
    }

    private void addHttpSubResultRaw(List<SampleResult> subResults, String label, String method, String url,
                                     String reqBody, int statusCode, String headers, String respBody, long elapsedMs) {
        SampleResult sub = new SampleResult();
        sub.setSampleLabel(label);
        sub.setStampAndTime(System.currentTimeMillis() - elapsedMs, elapsedMs);
        setUrlSafely(sub, url);
        sub.setSamplerData(method + " " + url + (reqBody != null && !reqBody.isEmpty() ? "\n\n" + reqBody : ""));
        sub.setResponseCode(String.valueOf(statusCode));
        sub.setResponseMessage(statusCode >= 200 && statusCode < 300 ? "OK" : "HTTP " + statusCode);
        sub.setResponseHeaders(headers);
        sub.setResponseData(respBody == null ? "" : respBody, StandardCharsets.UTF_8.name());
        sub.setDataType(SampleResult.TEXT);
        sub.setSuccessful(statusCode >= 200 && statusCode < 300);
        subResults.add(sub);
    }

    private static String formatHeaders(HttpResponse<?> resp) {
        return resp.headers().map().entrySet().stream()
                .map(e -> e.getKey() + ": " + String.join(", ", e.getValue()))
                .collect(Collectors.joining("\n"));
    }

    private static void setUrlSafely(SampleResult sr, String url) {
        try { sr.setURL(URI.create(url).toURL()); } catch (Exception ignored) {}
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
                                          String code, String message, String responseBody, String replyText) {
        return finalizeResult(result, subResults, wfStartNanos, A2ASampleResult.WorkflowOutcome.SUCCESS,
                true, code, message, responseBody == null ? "" : responseBody, replyText);
    }

    private A2ASampleResult finishFailure(A2ASampleResult result, List<SampleResult> subResults, long wfStartNanos,
                                          String message, String responseBody, String replyText) {
        return finishFailure(result, subResults, wfStartNanos, "500", message, responseBody, replyText);
    }

    private A2ASampleResult finishFailure(A2ASampleResult result, List<SampleResult> subResults, long wfStartNanos,
                                          String code, String message, String responseBody, String replyText) {
        return finalizeResult(result, subResults, wfStartNanos, A2ASampleResult.WorkflowOutcome.FAILURE,
                false, (code == null || code.isBlank()) ? "500" : code,
                message, responseBody == null ? message : responseBody, replyText);
    }

    private A2ASampleResult finishInterrupted(A2ASampleResult result, List<SampleResult> subResults, long wfStartNanos,
                                              String message, String responseBody, String replyText) {
        return finalizeResult(result, subResults, wfStartNanos, A2ASampleResult.WorkflowOutcome.INTERRUPTED,
                false, "409", message, responseBody == null ? message : responseBody, replyText);
    }

    private static A2ASampleResult finalizeResult(A2ASampleResult result, List<SampleResult> subResults, long wfStartNanos,
                                                  A2ASampleResult.WorkflowOutcome outcome, boolean successful,
                                                  String code, String message, String responseBody, String replyText) {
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
        publishVariables(result, replyText);
        exportHeadlessCsvIfConfigured(result);
        return result;
    }

    private static void publishVariables(A2ASampleResult result, String replyText) {
        JMeterContext context = JMeterContextService.getContext();
        if (context == null || context.getVariables() == null) {
            return;
        }
        JMeterVariables vars = context.getVariables();
        if (result.getContextId() != null && !result.getContextId().isBlank()) {
            vars.put("A2A_CONTEXT_ID", result.getContextId());
        }
        if (result.getTaskId() != null && !result.getTaskId().isBlank()) {
            vars.put("A2A_TASK_ID", result.getTaskId());
        } else {
            vars.remove("A2A_TASK_ID");
        }
        vars.put("A2A_TASK_STATE", result.getFinalTaskState() == null ? "N/A" : result.getFinalTaskState());
        vars.put("A2A_RESPONSE_TEXT", replyText == null ? "" : replyText);
        vars.put("A2A_AC_MS", String.valueOf(result.getAcMs()));
        vars.put("A2A_SM_MS", String.valueOf(result.getSmMs()));
        vars.put("A2A_TA_MS", String.valueOf(result.getTaMs()));
        vars.put("A2A_TT_MS", String.valueOf(result.getTtMs()));
        vars.put("A2A_TTFT_MS", String.valueOf(result.getTtftMs()));
        vars.put("A2A_POLLS", String.valueOf(result.getPollCount()));
        vars.put("A2A_WF_MS", String.valueOf(result.getWfMs()));
        vars.put("A2A_OUTCOME", result.getWorkflowOutcome().getDisplayName());
    }

    private static void exportHeadlessCsvIfConfigured(A2ASampleResult result) {
        String csvPath = JMeterUtils.getProperty(A2A_METRICS_CSV_PROP);
        if (csvPath == null || csvPath.isBlank()) {
            return;
        }
        try {
            A2ACsvExporter.appendSample(csvPath, result);
        } catch (IOException ex) {
            log.warn("Failed to export A2A stage metrics to {}: {}", csvPath, ex.getMessage());
        }
    }

    private static HttpResponse<String> sendGet(String url, String bearerToken, Map<String, String> customHeaders,
                                                A2AProtocolProfile profile) throws Exception {
        return sendGet(url, bearerToken, customHeaders, profile, 15_000L);
    }

    private static HttpResponse<String> sendGet(String url, String bearerToken, Map<String, String> customHeaders,
                                                A2AProtocolProfile profile, long timeoutMs) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofMillis(Math.max(5_000L, timeoutMs)))
                .GET();
        applyCommonHeaders(builder, bearerToken, customHeaders, profile, false);
        return HTTP_CLIENT.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private static HttpResponse<String> sendPostJson(String url, String jsonBody, String bearerToken,
                                                     Map<String, String> customHeaders,
                                                     A2AProtocolProfile profile, long timeoutMs) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofMillis(Math.max(5_000L, timeoutMs)))
                .header("Content-Type", contentTypeForProfile(profile))
                .POST(HttpRequest.BodyPublishers.ofString(jsonBody, StandardCharsets.UTF_8));
        applyCommonHeaders(builder, bearerToken, customHeaders, profile, false);
        return HTTP_CLIENT.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private static HttpResponse<InputStream> sendPostSse(String url, String jsonBody, String bearerToken,
                                                         Map<String, String> customHeaders,
                                                         A2AProtocolProfile profile, long timeoutMs) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofMillis(Math.max(5_000L, timeoutMs)))
                .header("Content-Type", contentTypeForProfile(profile))
                .POST(HttpRequest.BodyPublishers.ofString(jsonBody, StandardCharsets.UTF_8));
        applyCommonHeaders(builder, bearerToken, customHeaders, profile, true);
        return HTTP_CLIENT.send(builder.build(), HttpResponse.BodyHandlers.ofInputStream());
    }

    static String contentTypeForProfile(A2AProtocolProfile profile) {
        return profile != null && profile.isRestBinding() ? "application/a2a+json" : "application/json";
    }

    public static void applyCommonHeaders(HttpRequest.Builder builder, String bearerToken,
                                   Map<String, String> customHeaders, A2AProtocolProfile profile,
                                   boolean acceptSse) {
        if (profile.isV1Protocol()) {
            builder.setHeader("A2A-Version", "1.0");
        }
        if (acceptSse) {
            builder.setHeader("Accept", "text/event-stream");
        }
        boolean hasExplicitAuth = customHeaders != null && customHeaders.keySet().stream()
                .anyMatch(k -> "authorization".equals(k.toLowerCase(Locale.ROOT)));
        if (!hasExplicitAuth && bearerToken != null && !bearerToken.isBlank()) {
            builder.setHeader("Authorization", "Bearer " + bearerToken.trim());
        }
        if (customHeaders != null) {
            for (Map.Entry<String, String> entry : customHeaders.entrySet()) {
                builder.setHeader(entry.getKey(), entry.getValue());
            }
        }
    }

    record AgentCardParseResult(AgentCardInfo info, boolean parsed) {
    }

    static AgentCardParseResult parseAgentCard(String baseUrl, String cardJson,
                                               A2AProtocolProfile profile, String fallbackRpcUrl) {
        try {
            JsonNode card = MAPPER.readTree(cardJson);
            if (card == null || !card.isObject()) {
                return new AgentCardParseResult(new AgentCardInfo(fallbackRpcUrl, false), false);
            }
            boolean streamingSupported = card.path("capabilities").path("streaming").asBoolean(false);
            String rawUrl = selectInterfaceUrl(card.get("supportedInterfaces"), profile);
            if ((rawUrl == null || rawUrl.isEmpty()) && card.has("url") && !card.get("url").isNull()) {
                rawUrl = card.get("url").asText().trim();
            }
            String resolvedUrl = (rawUrl != null && !rawUrl.isEmpty())
                    ? resolveCardUrl(baseUrl, rawUrl)
                    : fallbackRpcUrl;
            return new AgentCardParseResult(new AgentCardInfo(resolvedUrl, streamingSupported), true);
        } catch (Exception ignored) {
            return new AgentCardParseResult(new AgentCardInfo(fallbackRpcUrl, false), false);
        }
    }

    static AgentCardInfo inspectAgentCard(String baseUrl, String cardJson,
                                          A2AProtocolProfile profile, String fallbackRpcUrl) {
        return parseAgentCard(baseUrl, cardJson, profile, fallbackRpcUrl).info();
    }

    static String extractRpcUrlFromAgentCard(String baseUrl, String cardJson, A2AProtocolProfile profile) {
        return inspectAgentCard(baseUrl, cardJson, profile, null).rpcUrl();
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

    static String buildSendMessagePayload(A2AProtocolProfile profile, String methodName, String promptText,
                                          String contextId, String taskId, boolean returnImmediately) throws Exception {
        ObjectNode message = MAPPER.createObjectNode();
        message.put("messageId", "msg-" + UUID.randomUUID());
        message.put("role", profile.isV1Protocol() ? "ROLE_USER" : "user");
        if (contextId != null && !contextId.isBlank()) {
            message.put("contextId", contextId.trim());
        }
        if (taskId != null && !taskId.isBlank()) {
            message.put("taskId", taskId.trim());
        }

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
        root.put("method", methodName);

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

    private static String nonBlankOrDefault(String value, String fallback) {
        return (value == null || value.isBlank()) ? fallback : value.trim();
    }

    static String buildRestUrl(String rpcEndpoint, String methodPath) {
        String base = trimTrailingSlash(rpcEndpoint == null ? "" : rpcEndpoint.trim());
        String method = methodPath == null ? "" : methodPath.trim();
        while (method.startsWith("/")) {
            method = method.substring(1);
        }
        // Avoid doubling /v1 when the Agent Card interface URL already ends with /v1.
        if (base.endsWith("/v1") && method.startsWith("v1/")) {
            method = method.substring(3);
        }
        return base + "/" + method;
    }

    static String encodePathSegment(String value) {
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String ensureLeadingSlash(String path) {
        if (path == null || path.isBlank()) return "/";
        return path.startsWith("/") ? path : "/" + path;
    }
}
