package com.a2a.jmeter.config;

import org.apache.jmeter.config.ConfigTestElement;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * JMeter Config Element providing shared defaults for A2ASampler instances
 * (base URL, protocol profile, agent card path/cache, polling timeouts, bearer token, and custom headers).
 */
public class A2AConfigElement extends ConfigTestElement {

    public static final String PROTOCOL_PROFILE = "A2AConfig.protocolProfile";
    public static final String BASE_URL = "A2AConfig.baseUrl";
    public static final String AGENT_CARD_PATH = "A2AConfig.agentCardPath";
    public static final String CACHE_SCOPE = "A2AConfig.cacheScope";
    public static final String RPC_PATH = "A2AConfig.rpcPath";
    public static final String POLL_INTERVAL_MS = "A2AConfig.pollIntervalMs";
    public static final String TASK_TIMEOUT_MS = "A2AConfig.taskTimeoutMs";
    public static final String BEARER_TOKEN = "A2AConfig.bearerToken";
    public static final String CUSTOM_HEADERS = "A2AConfig.customHeaders";

    /**
     * Parses newline-delimited "Header-Name: value" entries into a case-preserving map
     * deduplicated case-insensitively by header name (latest entry wins).
     */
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

    /**
     * Merges base headers with override headers (case-insensitive by header name).
     */
    public static Map<String, String> mergeHeaders(Map<String, String> base, Map<String, String> overrides) {
        Map<String, String> merged = new LinkedHashMap<>();
        Map<String, String> canonicalNames = new LinkedHashMap<>();
        copyInto(merged, canonicalNames, base);
        copyInto(merged, canonicalNames, overrides);
        return merged;
    }

    private static void copyInto(Map<String, String> target, Map<String, String> canonicalNames,
                                 Map<String, String> source) {
        if (source == null) return;
        for (Map.Entry<String, String> entry : source.entrySet()) {
            String name = entry.getKey();
            String lower = name.toLowerCase(Locale.ROOT);
            String prev = canonicalNames.put(lower, name);
            if (prev != null && !prev.equals(name)) {
                target.remove(prev);
            }
            target.put(name, entry.getValue());
        }
    }
}
