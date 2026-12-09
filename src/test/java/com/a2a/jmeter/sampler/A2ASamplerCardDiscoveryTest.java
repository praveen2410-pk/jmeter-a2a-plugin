package com.a2a.jmeter.sampler;

import com.a2a.jmeter.model.A2AProtocolProfile;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
}
