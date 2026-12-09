package com.a2a.jmeter.sampler;

import com.a2a.jmeter.model.A2AProtocolProfile;
import org.apache.jmeter.gui.util.VerticalPanel;
import org.apache.jmeter.samplers.gui.AbstractSamplerGui;
import org.apache.jmeter.testelement.TestElement;
import org.apache.jorphan.gui.JLabeledTextField;

import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import java.awt.BorderLayout;
import java.awt.FlowLayout;

/**
 * JMeter GUI for configuring the A2ASampler (v1.0/v0.3, multi-turn contextId/taskId, SSE streaming, custom headers).
 */
public class A2ASamplerGui extends AbstractSamplerGui {

    private final JComboBox<String> protocolCombo = new JComboBox<>(new String[]{
            A2ASampler.USE_DEFAULTS,
            A2AProtocolProfile.JSON_RPC_V1_0.getDisplayName(),
            A2AProtocolProfile.JSON_RPC_V0_3.getDisplayName(),
            A2AProtocolProfile.HTTP_REST_V1.getDisplayName()
    });
    private final JLabeledTextField baseUrlField = new JLabeledTextField("Agent Base URL (blank = A2A Defaults / localhost:8080):");
    private final JLabeledTextField cardPathField = new JLabeledTextField("Agent Card Path (blank = default /.well-known/agent-card.json):");
    private final JComboBox<String> cacheScopeCombo = new JComboBox<>(new String[]{
            A2ASampler.USE_DEFAULTS,
            A2ASampler.CACHE_PER_USER,
            A2ASampler.CACHE_GLOBAL,
            A2ASampler.CACHE_DISABLED
    });
    private final JLabeledTextField rpcPathField = new JLabeledTextField("Fallback Endpoint Path (blank = default /):");
    private final JLabeledTextField promptField = new JLabeledTextField("Prompt / Message Text:");
    private final JLabeledTextField contextIdField = new JLabeledTextField("Context ID (optional, e.g. ${A2A_CONTEXT_ID}):");
    private final JLabeledTextField taskIdField = new JLabeledTextField("Task ID (optional, for resuming INPUT_REQUIRED):");
    private final JCheckBox streamingCheck = new JCheckBox("Streaming Mode (SendStreamingMessage / SSE)", false);
    private final JCheckBox returnImmediatelyCheck = new JCheckBox("Non-blocking (returnImmediately = true)", false);
    private final JLabeledTextField pollIntervalField = new JLabeledTextField("Poll Interval (ms, blank = default 500):");
    private final JLabeledTextField timeoutField = new JLabeledTextField("Task Timeout (ms, blank = default 30000):");
    private final JLabeledTextField expectedField = new JLabeledTextField("Expected Response Substring (optional):");
    private final JLabeledTextField tokenField = new JLabeledTextField("Bearer Token (optional, blank = A2A Defaults):");
    private final JTextArea customHeadersArea = new JTextArea(3, 40);

    public A2ASamplerGui() {
        setLayout(new BorderLayout(0, 5));
        setBorder(makeBorder());
        add(makeTitlePanel(), BorderLayout.NORTH);

        JPanel panel = new VerticalPanel();

        JPanel protoRow = new JPanel(new FlowLayout(FlowLayout.LEFT));
        protoRow.add(new JLabel("A2A Protocol / Version:"));
        protoRow.add(protocolCombo);
        panel.add(protoRow);

        panel.add(baseUrlField);
        panel.add(cardPathField);

        JPanel cacheRow = new JPanel(new FlowLayout(FlowLayout.LEFT));
        cacheRow.add(new JLabel("Agent Card Cache Scope:"));
        cacheRow.add(cacheScopeCombo);
        panel.add(cacheRow);

        panel.add(rpcPathField);
        panel.add(promptField);
        panel.add(contextIdField);
        panel.add(taskIdField);

        JPanel optionsRow = new JPanel(new FlowLayout(FlowLayout.LEFT));
        optionsRow.add(streamingCheck);
        optionsRow.add(returnImmediatelyCheck);
        panel.add(optionsRow);

        panel.add(pollIntervalField);
        panel.add(timeoutField);
        panel.add(expectedField);
        panel.add(tokenField);

        JPanel headersPanel = new JPanel(new BorderLayout(5, 2));
        headersPanel.add(new JLabel("Custom Headers (Header: Value per line, e.g. X-API-Key: ...):"), BorderLayout.NORTH);
        customHeadersArea.setLineWrap(false);
        headersPanel.add(new JScrollPane(customHeadersArea), BorderLayout.CENTER);
        panel.add(headersPanel);

        add(new JScrollPane(panel), BorderLayout.CENTER);
    }

    @Override
    public String getStaticLabel() { return "A2A Protocol Sampler"; }

    @Override
    public String getLabelResource() { return null; }

    @Override
    public TestElement createTestElement() {
        A2ASampler sampler = new A2ASampler();
        modifyTestElement(sampler);
        return sampler;
    }

    @Override
    public void modifyTestElement(TestElement element) {
        configureTestElement(element);
        element.setProperty(A2ASampler.PROTOCOL_PROFILE, (String) protocolCombo.getSelectedItem());
        element.setProperty(A2ASampler.BASE_URL, baseUrlField.getText());
        element.setProperty(A2ASampler.AGENT_CARD_PATH, cardPathField.getText());
        element.setProperty(A2ASampler.CACHE_SCOPE, (String) cacheScopeCombo.getSelectedItem());
        element.setProperty(A2ASampler.RPC_PATH, rpcPathField.getText());
        element.setProperty(A2ASampler.PROMPT_TEXT, promptField.getText());
        element.setProperty(A2ASampler.CONTEXT_ID, contextIdField.getText());
        element.setProperty(A2ASampler.TASK_ID, taskIdField.getText());
        element.setProperty(A2ASampler.STREAMING_MODE, streamingCheck.isSelected());
        element.setProperty(A2ASampler.RETURN_IMMEDIATELY, returnImmediatelyCheck.isSelected());
        element.setProperty(A2ASampler.POLL_INTERVAL_MS, pollIntervalField.getText());
        element.setProperty(A2ASampler.TASK_TIMEOUT_MS, timeoutField.getText());
        element.setProperty(A2ASampler.EXPECTED_SUBSTRING, expectedField.getText());
        element.setProperty(A2ASampler.BEARER_TOKEN, tokenField.getText());
        element.setProperty(A2ASampler.CUSTOM_HEADERS, customHeadersArea.getText());
    }

    @Override
    public void configure(TestElement element) {
        super.configure(element);
        String profile = element.getPropertyAsString(A2ASampler.PROTOCOL_PROFILE, A2ASampler.USE_DEFAULTS);
        protocolCombo.setSelectedItem(profile.isBlank() ? A2ASampler.USE_DEFAULTS : profile);
        baseUrlField.setText(element.getPropertyAsString(A2ASampler.BASE_URL, ""));
        cardPathField.setText(element.getPropertyAsString(A2ASampler.AGENT_CARD_PATH, ""));
        String cacheScope = element.getPropertyAsString(A2ASampler.CACHE_SCOPE, A2ASampler.USE_DEFAULTS);
        cacheScopeCombo.setSelectedItem(cacheScope.isBlank() ? A2ASampler.USE_DEFAULTS : cacheScope);
        rpcPathField.setText(element.getPropertyAsString(A2ASampler.RPC_PATH, ""));
        promptField.setText(element.getPropertyAsString(A2ASampler.PROMPT_TEXT, "Find three available hotels in Paris."));
        contextIdField.setText(element.getPropertyAsString(A2ASampler.CONTEXT_ID, ""));
        taskIdField.setText(element.getPropertyAsString(A2ASampler.TASK_ID, ""));
        streamingCheck.setSelected(element.getPropertyAsBoolean(A2ASampler.STREAMING_MODE, false));
        returnImmediatelyCheck.setSelected(element.getPropertyAsBoolean(A2ASampler.RETURN_IMMEDIATELY, false));
        pollIntervalField.setText(element.getPropertyAsString(A2ASampler.POLL_INTERVAL_MS, ""));
        timeoutField.setText(element.getPropertyAsString(A2ASampler.TASK_TIMEOUT_MS, ""));
        expectedField.setText(element.getPropertyAsString(A2ASampler.EXPECTED_SUBSTRING, ""));
        tokenField.setText(element.getPropertyAsString(A2ASampler.BEARER_TOKEN, ""));
        customHeadersArea.setText(element.getPropertyAsString(A2ASampler.CUSTOM_HEADERS, ""));
    }

    @Override
    public void clearGui() {
        super.clearGui();
        protocolCombo.setSelectedIndex(0);
        baseUrlField.setText("");
        cardPathField.setText("");
        cacheScopeCombo.setSelectedIndex(0);
        rpcPathField.setText("");
        promptField.setText("Find three available hotels in Paris.");
        contextIdField.setText("");
        taskIdField.setText("");
        streamingCheck.setSelected(false);
        returnImmediatelyCheck.setSelected(false);
        pollIntervalField.setText("");
        timeoutField.setText("");
        expectedField.setText("");
        tokenField.setText("");
        customHeadersArea.setText("");
    }
}
