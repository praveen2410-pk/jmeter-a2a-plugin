package com.a2a.jmeter.config;

import com.a2a.jmeter.model.A2AProtocolProfile;
import com.a2a.jmeter.sampler.A2ASampler;
import org.apache.jmeter.config.gui.AbstractConfigGui;
import org.apache.jmeter.gui.util.VerticalPanel;
import org.apache.jmeter.testelement.TestElement;
import org.apache.jorphan.gui.JLabeledTextField;

import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import java.awt.BorderLayout;
import java.awt.FlowLayout;

/**
 * JMeter GUI for configuring shared A2A Agent Defaults across samplers.
 */
public class A2AConfigGui extends AbstractConfigGui {

    private final JComboBox<String> protocolCombo = new JComboBox<>(new String[]{
            A2AProtocolProfile.JSON_RPC_V1_0.getDisplayName(),
            A2AProtocolProfile.JSON_RPC_V0_3.getDisplayName(),
            A2AProtocolProfile.HTTP_REST_V1.getDisplayName()
    });
    private final JLabeledTextField baseUrlField = new JLabeledTextField("Default Agent Base URL:");
    private final JLabeledTextField cardPathField = new JLabeledTextField("Default Agent Card Path:");
    private final JComboBox<String> cacheScopeCombo = new JComboBox<>(new String[]{
            A2ASampler.CACHE_PER_USER,
            A2ASampler.CACHE_GLOBAL,
            A2ASampler.CACHE_DISABLED
    });
    private final JLabeledTextField rpcPathField = new JLabeledTextField("Default Fallback Endpoint Path:");
    private final JLabeledTextField pollIntervalField = new JLabeledTextField("Default Poll Interval (ms):");
    private final JLabeledTextField timeoutField = new JLabeledTextField("Default Task Timeout (ms):");
    private final JLabeledTextField tokenField = new JLabeledTextField("Default Bearer Token (optional):");
    private final JTextArea customHeadersArea = new JTextArea(4, 40);

    public A2AConfigGui() {
        setLayout(new BorderLayout(0, 5));
        setBorder(makeBorder());
        add(makeTitlePanel(), BorderLayout.NORTH);

        JPanel panel = new VerticalPanel();

        JPanel protoRow = new JPanel(new FlowLayout(FlowLayout.LEFT));
        protoRow.add(new JLabel("Default A2A Protocol / Version:"));
        protoRow.add(protocolCombo);
        panel.add(protoRow);

        panel.add(baseUrlField);
        panel.add(cardPathField);

        JPanel cacheRow = new JPanel(new FlowLayout(FlowLayout.LEFT));
        cacheRow.add(new JLabel("Default Agent Card Cache Scope:"));
        cacheRow.add(cacheScopeCombo);
        panel.add(cacheRow);

        panel.add(rpcPathField);
        panel.add(pollIntervalField);
        panel.add(timeoutField);
        panel.add(tokenField);

        JPanel headersPanel = new JPanel(new BorderLayout(5, 2));
        headersPanel.add(new JLabel("Default Custom Headers (Header: Value per line, e.g. X-API-Key: ...):"), BorderLayout.NORTH);
        customHeadersArea.setLineWrap(false);
        headersPanel.add(new JScrollPane(customHeadersArea), BorderLayout.CENTER);
        panel.add(headersPanel);

        add(panel, BorderLayout.CENTER);
    }

    @Override
    public String getStaticLabel() {
        return "A2A Agent Defaults";
    }

    @Override
    public String getLabelResource() {
        return null;
    }

    @Override
    public TestElement createTestElement() {
        A2AConfigElement config = new A2AConfigElement();
        modifyTestElement(config);
        return config;
    }

    @Override
    public void modifyTestElement(TestElement element) {
        configureTestElement(element);
        element.setProperty(A2AConfigElement.PROTOCOL_PROFILE, (String) protocolCombo.getSelectedItem());
        element.setProperty(A2AConfigElement.BASE_URL, baseUrlField.getText());
        element.setProperty(A2AConfigElement.AGENT_CARD_PATH, cardPathField.getText());
        element.setProperty(A2AConfigElement.CACHE_SCOPE, (String) cacheScopeCombo.getSelectedItem());
        element.setProperty(A2AConfigElement.RPC_PATH, rpcPathField.getText());
        element.setProperty(A2AConfigElement.POLL_INTERVAL_MS, pollIntervalField.getText());
        element.setProperty(A2AConfigElement.TASK_TIMEOUT_MS, timeoutField.getText());
        element.setProperty(A2AConfigElement.BEARER_TOKEN, tokenField.getText());
        element.setProperty(A2AConfigElement.CUSTOM_HEADERS, customHeadersArea.getText());
    }

    @Override
    public void configure(TestElement element) {
        super.configure(element);
        protocolCombo.setSelectedItem(element.getPropertyAsString(
                A2AConfigElement.PROTOCOL_PROFILE, A2AProtocolProfile.JSON_RPC_V1_0.getDisplayName()));
        baseUrlField.setText(element.getPropertyAsString(A2AConfigElement.BASE_URL, "http://localhost:8080"));
        cardPathField.setText(element.getPropertyAsString(A2AConfigElement.AGENT_CARD_PATH, "/.well-known/agent-card.json"));
        cacheScopeCombo.setSelectedItem(element.getPropertyAsString(
                A2AConfigElement.CACHE_SCOPE, A2ASampler.CACHE_PER_USER));
        rpcPathField.setText(element.getPropertyAsString(A2AConfigElement.RPC_PATH, "/"));
        pollIntervalField.setText(element.getPropertyAsString(A2AConfigElement.POLL_INTERVAL_MS, "500"));
        timeoutField.setText(element.getPropertyAsString(A2AConfigElement.TASK_TIMEOUT_MS, "30000"));
        tokenField.setText(element.getPropertyAsString(A2AConfigElement.BEARER_TOKEN, ""));
        customHeadersArea.setText(element.getPropertyAsString(A2AConfigElement.CUSTOM_HEADERS, ""));
    }

    @Override
    public void clearGui() {
        super.clearGui();
        protocolCombo.setSelectedIndex(0);
        baseUrlField.setText("http://localhost:8080");
        cardPathField.setText("/.well-known/agent-card.json");
        cacheScopeCombo.setSelectedItem(A2ASampler.CACHE_PER_USER);
        rpcPathField.setText("/");
        pollIntervalField.setText("500");
        timeoutField.setText("30000");
        tokenField.setText("");
        customHeadersArea.setText("");
    }
}
