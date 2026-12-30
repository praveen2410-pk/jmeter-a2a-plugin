package com.a2a.jmeter.sampler;

import com.a2a.jmeter.model.A2AProtocolProfile;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class A2ASamplerCardDiscoveryTest {

    @Test
    void selectsMatchingProtocolBindingFromSupportedInterfaces() {
        String cardJson = """
                {
                  "name": "Multi-Binding Agent",
                  "supportedInterfaces": [
                    {
                      "url": "https://agent.example.com/a2a/jsonrpc",
                      "protocolBinding": "JSONRPC",
                      "protocolVersion": "1.0"
                    },
                    {
                      "url": "https://agent.example.com/a2a/rest",
                      "protocolBinding": "HTTP+JSON",
                      "protocolVersion": "1.0"
                    }
                  ]
                }
                """;

        assertEquals("https://agent.example.com/a2a/jsonrpc",
                A2ASampler.extractRpcUrlFromAgentCard("https://agent.example.com", cardJson, A2AProtocolProfile.JSON_RPC_V1_0));
        assertEquals("https://agent.example.com/a2a/rest",
                A2ASampler.extractRpcUrlFromAgentCard("https://agent.example.com", cardJson, A2AProtocolProfile.HTTP_REST_V1));
    }

    @Test
    void fallsBackToFirstInterfaceAndRewritesLocalhostBehindRemoteProxy() {
        String cardJson = """
                {
                  "name": "Dev Agent",
                  "supportedInterfaces": [
                    {
                      "url": "http://localhost:9999/rpc"
                    }
                  ]
                }
                """;

        assertEquals("https://proxy.example.com/rpc",
                A2ASampler.extractRpcUrlFromAgentCard("https://proxy.example.com", cardJson, A2AProtocolProfile.HTTP_REST_V1));
    }

    @Test
    void inspectsStreamingCapabilityAndRespectsNonBlockingPollingOverride() {
        String streamingCard = """
                {
                  "name": "Streaming Agent",
                  "supportedInterfaces": [
                    { "url": "https://agent.example.com/rpc", "protocolBinding": "JSONRPC", "protocolVersion": "1.0" }
                  ],
                  "capabilities": { "streaming": true }
                }
                """;
        A2ASampler.AgentCardInfo info = A2ASampler.inspectAgentCard(
                "https://agent.example.com", streamingCard, A2AProtocolProfile.JSON_RPC_V1_0, "https://agent.example.com/");
        assertTrue(info.streamingSupported());
        assertEquals("https://agent.example.com/rpc", info.rpcUrl());
        assertTrue(A2ASampler.shouldUseStreaming(false, false, info));
        // Checking Non-blocking (returnImmediately=true) forces SendMessage + GetTask polling
        assertFalse(A2ASampler.shouldUseStreaming(true, false, info));

        A2ASampler.AgentCardInfo decoded = A2ASampler.AgentCardInfo.decode(info.encode());
        assertNotNull(decoded);
        assertEquals(info, decoded);
    }

    @Test
    void marksMalformedAgentCardInvalidAndHandlesIpv6AndRestPaths() {
        A2ASampler.AgentCardInfo invalid = A2ASampler.inspectAgentCard(
                "https://agent.example.com", "<html>login</html>", A2AProtocolProfile.JSON_RPC_V1_0, "https://agent.example.com/");
        assertFalse(invalid.valid());
        assertFalse(invalid.streamingSupported());

        String ipv6Card = """
                {
                  "supportedInterfaces": [
                    { "url": "http://[::1]:8080/rpc", "protocolBinding": "JSONRPC", "protocolVersion": "1.0" }
                  ]
                }
                """;
        assertEquals("https://proxy.example.com/rpc",
                A2ASampler.extractRpcUrlFromAgentCard("https://proxy.example.com", ipv6Card, A2AProtocolProfile.JSON_RPC_V1_0));

        assertEquals("https://agent.example.com/v1/message:send",
                A2ASampler.appendRestPath("https://agent.example.com/v1///", "v1/message:send"));
        assertEquals("https://agent.example.com/a2a/v1/tasks",
                A2ASampler.appendRestPath("https://agent.example.com/a2a/", "v1/tasks"));
        assertEquals("task%2F1%20a%3Fb%23c",
                A2ASampler.encodePathSegment("task/1 a?b#c"));
    }
}
