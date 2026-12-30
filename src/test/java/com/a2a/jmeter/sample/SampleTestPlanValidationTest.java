package com.a2a.jmeter.sample;

import com.a2a.jmeter.listener.A2ACsvExporter;
import com.a2a.jmeter.listener.A2AWorkflowCollector;
import com.a2a.jmeter.sampler.A2ASampler;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilderFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Validates that sample test plan and sample output artifacts stay aligned with plugin constants.
 */
class SampleTestPlanValidationTest {

    private static final Set<String> KNOWN_SAMPLER_PROPS = Set.of(
            A2ASampler.PROTOCOL_PROFILE,
            A2ASampler.BASE_URL,
            A2ASampler.AGENT_CARD_PATH,
            A2ASampler.CACHE_SCOPE,
            A2ASampler.RPC_PATH,
            A2ASampler.PROMPT_TEXT,
            A2ASampler.CONTEXT_ID,
            A2ASampler.TASK_ID,
            A2ASampler.RETURN_IMMEDIATELY,
            A2ASampler.POLL_INTERVAL_MS,
            A2ASampler.TASK_TIMEOUT_MS,
            A2ASampler.EXPECTED_SUBSTRING,
            A2ASampler.BEARER_TOKEN,
            A2ASampler.CUSTOM_HEADERS
    );

    @Test
    void sampleJmxIsValidXmlAndUsesKnownPluginProperties() throws Exception {
        Path jmxPath = Path.of("sample", "sampledesign.jmx");
        assertTrue(Files.exists(jmxPath), "sample/sampledesign.jmx should exist");

        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        Document doc = factory.newDocumentBuilder().parse(jmxPath.toFile());

        NodeList samplers = doc.getElementsByTagName(A2ASampler.class.getName());
        assertTrue(samplers.getLength() >= 1, "Expected at least one A2ASampler in sampledesign.jmx");

        for (int i = 0; i < samplers.getLength(); i++) {
            Element sampler = (Element) samplers.item(i);
            NodeList children = sampler.getChildNodes();
            for (int j = 0; j < children.getLength(); j++) {
                if (children.item(j) instanceof Element prop) {
                    String name = prop.getAttribute("name");
                    assertTrue(KNOWN_SAMPLER_PROPS.contains(name),
                            "Unknown/legacy A2ASampler property in sampledesign.jmx: " + name);
                }
            }
        }

        NodeList collectors = doc.getElementsByTagName(A2AWorkflowCollector.class.getName());
        assertEquals(1, collectors.getLength(), "Expected one A2AWorkflowCollector in sampledesign.jmx");
        assertTrue(Files.readString(jmxPath, StandardCharsets.UTF_8).contains(A2AWorkflowCollector.STAGE_CSV_FILE));
    }

    @Test
    void sampleStageMetricsCsvAndJtlMatchExpectedFormat() throws Exception {
        List<String> csvLines = Files.readAllLines(Path.of("sample", "sample-stage-metrics.csv"), StandardCharsets.UTF_8);
        assertFalse(csvLines.isEmpty());
        assertEquals(A2ACsvExporter.CSV_HEADER, csvLines.get(0));
        int expectedColumns = A2ACsvExporter.CSV_HEADER.split(",").length;
        for (int i = 1; i < csvLines.size(); i++) {
            assertEquals(expectedColumns, csvLines.get(i).split(",", -1).length,
                    "Row " + i + " column count mismatch in sample-stage-metrics.csv");
        }

        List<String> jtlLines = Files.readAllLines(Path.of("sample", "sample-results.jtl"), StandardCharsets.UTF_8);
        assertTrue(jtlLines.size() > 1);
        assertTrue(jtlLines.get(0).startsWith("timeStamp,elapsed,label,responseCode,responseMessage,threadName"));
    }
}
