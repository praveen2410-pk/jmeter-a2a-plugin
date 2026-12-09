package com.a2a.jmeter.config;

import com.a2a.jmeter.model.A2AProtocolProfile;
import com.a2a.jmeter.sampler.A2ASampler;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.http.HttpRequest;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class A2AConfigAndHeadersTest {

    @Test
    void parsesAndMergesCustomHeadersCaseInsensitively() {
        Map<String, String> configHeaders = A2AConfigElement.parseHeaders("""
                # comment line
                X-API-Key: cfg-key
                X-Tenant-Id: tenant-a
                """);
        Map<String, String> samplerHeaders = A2AConfigElement.parseHeaders("""
                x-api-key: override-key
                Authorization: ApiKey custom-secret
                """);

        Map<String, String> merged = A2AConfigElement.mergeHeaders(configHeaders, samplerHeaders);
        assertEquals("override-key", merged.get("x-api-key"));
        assertEquals("tenant-a", merged.get("X-Tenant-Id"));
        assertEquals("ApiKey custom-secret", merged.get("Authorization"));
    }

    @Test
    void samplerInheritsDefaultsWithoutOverwritingExplicitValues() {
        A2AConfigElement config = new A2AConfigElement();
        config.setProperty(A2AConfigElement.PROTOCOL_PROFILE, A2AProtocolProfile.HTTP_REST_V1.getDisplayName());
        config.setProperty(A2AConfigElement.BASE_URL, "https://agent.example.com");
        config.setProperty(A2AConfigElement.BEARER_TOKEN, "cfg-token");
        config.setProperty(A2AConfigElement.CUSTOM_HEADERS, "X-Tenant: prod");

        A2ASampler sampler = new A2ASampler();
        sampler.setProperty(A2ASampler.PROTOCOL_PROFILE, A2ASampler.USE_DEFAULTS);
        sampler.setProperty(A2ASampler.BASE_URL, "");
        sampler.setProperty(A2ASampler.BEARER_TOKEN, "sampler-token");

        assertTrue(sampler.applies(config));
        sampler.addTestElement(config);

        assertEquals(A2AProtocolProfile.HTTP_REST_V1.getDisplayName(),
                sampler.getPropertyAsString(A2ASampler.PROTOCOL_PROFILE));
        assertEquals("https://agent.example.com", sampler.getPropertyAsString(A2ASampler.BASE_URL));
        assertEquals("sampler-token", sampler.getPropertyAsString(A2ASampler.BEARER_TOKEN));

        HttpRequest.Builder req = HttpRequest.newBuilder().uri(URI.create("https://agent.example.com"));
        Map<String, String> headers = A2AConfigElement.parseHeaders("Authorization: ApiKey raw-key\nX-Tenant: prod");
        A2ASampler.applyCommonHeaders(req, "sampler-token", headers, A2AProtocolProfile.HTTP_REST_V1, true);
        HttpRequest built = req.GET().build();
        assertEquals("ApiKey raw-key", built.headers().firstValue("Authorization").orElse(""));
        assertEquals("1.0", built.headers().firstValue("A2A-Version").orElse(""));
        assertEquals("text/event-stream", built.headers().firstValue("Accept").orElse(""));
    }
}
