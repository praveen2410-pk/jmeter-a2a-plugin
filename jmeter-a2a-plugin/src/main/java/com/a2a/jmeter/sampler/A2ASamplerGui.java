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
import java.awt.BorderLayout;
import java.awt.FlowLayout;

/**
 * JMeter GUI for configuring the A2ASampler with protocol dropdown and per-user caching.
 */
public class A2ASamplerGui extends AbstractSamplerGui {

    private final JComboBox<String> protocolCombo = new JComboBox<>(new String[]{
            A2AProtocolProfile.JSON_RPC_2_0.getDisplayName(),
            A2AProtocolProfile.JSON_RPC_2_0_LEGACY.getDisplayName(),
            A2AProtocolProfile.HTTP_REST_V1.getDisplayName()
    });
    private final JLabeledTextField baseUrlField = new JLabeledTextField("Agent Base URL:");
    private final JLabeledTextField cardPathField = new JLabeledTextField("Agent Card Path:");
    private final JComboBox<String> cacheScopeCombo = new JComboBox<>(new String[]{
            A2ASampler.CACHE_PER_USER,
            A2ASampler.CACHE_GLOBAL,
            A2ASampler.CACHE_DISABLED
    });
    private final JLabeledTextField rpcPathField = new JLabeledTextField("Fallback Endpoint Path:");
    private final JLabeledTextField promptField = new JLabeledTextField("Prompt / Message Text:");
    private final JCheckBox returnImmediatelyCheck = new JCheckBox("Non-blocking (returnImmediately = true)", false);
    private final JLabeledTextField pollIntervalField = new JLabeledTextField("Poll Interval (ms):");
    private final JLabeledTextField timeoutField = new JLabeledTextField("Task Timeout (ms):");
    private final JLabeledTextField expectedField = new JLabeledTextField("Expected Response Substring (optional):");
    private final JLabeledTextField tokenField = new JLabeledTextField("Bearer Token (optional):");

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
        panel.add(returnImmediatelyCheck);
        panel.add(pollIntervalField);
        panel.add(timeoutField);
        panel.add(expectedField);
        panel.add(tokenField);

        add(panel, BorderLayout.CENTER);
    }

    @Override
    public String getStaticLabel() {
        return "A2A Protocol Sampler";
    }

    @Override
    public String getLabelResource() {
        return null;
    }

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
        element.setProperty(A2ASampler.RETURN_IMMEDIATELY, returnImmediatelyCheck.isSelected());
        element.setProperty(A2ASampler.POLL_INTERVAL_MS, pollIntervalField.getText());
        element.setProperty(A2ASampler.TASK_TIMEOUT_MS, timeoutField.getText());
        element.setProperty(A2ASampler.EXPECTED_SUBSTRING, expectedField.getText());
        element.setProperty(A2ASampler.BEARER_TOKEN, tokenField.getText());
    }

    @Override
    public void configure(TestElement element) {
        super.configure(element);
        protocolCombo.setSelectedItem(element.getPropertyAsString(
                A2ASampler.PROTOCOL_PROFILE, A2AProtocolProfile.JSON_RPC_2_0.getDisplayName()));
        baseUrlField.setText(element.getPropertyAsString(A2ASampler.BASE_URL, "http://localhost:8080"));
        cardPathField.setText(element.getPropertyAsString(A2ASampler.AGENT_CARD_PATH, "/.well-known/agent-card.json"));
        cacheScopeCombo.setSelectedItem(element.getPropertyAsString(
                A2ASampler.CACHE_SCOPE, A2ASampler.CACHE_PER_USER));
        rpcPathField.setText(element.getPropertyAsString(A2ASampler.RPC_PATH, "/"));
        promptField.setText(element.getPropertyAsString(A2ASampler.PROMPT_TEXT, "Find three available hotels in Paris."));
        returnImmediatelyCheck.setSelected(element.getPropertyAsBoolean(A2ASampler.RETURN_IMMEDIATELY, false));
        pollIntervalField.setText(element.getPropertyAsString(A2ASampler.POLL_INTERVAL_MS, "500"));
        timeoutField.setText(element.getPropertyAsString(A2ASampler.TASK_TIMEOUT_MS, "30000"));
        expectedField.setText(element.getPropertyAsString(A2ASampler.EXPECTED_SUBSTRING, ""));
        tokenField.setText(element.getPropertyAsString(A2ASampler.BEARER_TOKEN, ""));
    }

    @Override
    public void clearGui() {
        super.clearGui();
        protocolCombo.setSelectedIndex(0);
        baseUrlField.setText("http://localhost:8080");
        cardPathField.setText("/.well-known/agent-card.json");
        cacheScopeCombo.setSelectedItem(A2ASampler.CACHE_PER_USER);
        rpcPathField.setText("/");
        promptField.setText("Find three available hotels in Paris.");
        returnImmediatelyCheck.setSelected(false);
        pollIntervalField.setText("500");
        timeoutField.setText("30000");
        expectedField.setText("");
        tokenField.setText("");
    }
}
