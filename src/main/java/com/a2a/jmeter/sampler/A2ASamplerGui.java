package com.a2a.jmeter.sampler;

import com.a2a.jmeter.model.A2AProtocolProfile;
import org.apache.jmeter.gui.util.VerticalPanel;
import org.apache.jmeter.samplers.gui.AbstractSamplerGui;
import org.apache.jmeter.testelement.TestElement;
import org.apache.jorphan.gui.JLabeledTextField;

import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Insets;

/**
 * JMeter GUI for configuring A2ASampler with clean Basic and Advanced tabs.
 */
public class A2ASamplerGui extends AbstractSamplerGui {

    private static final int DEFAULT_PROMPT_HEIGHT = 82;
    private static final int MIN_PROMPT_HEIGHT = 56;
    private static final int MAX_PROMPT_HEIGHT = 260;

    private final JComboBox<String> protocolCombo = new JComboBox<>(new String[]{
            A2AProtocolProfile.JSON_RPC_V1_0.getDisplayName(),
            A2AProtocolProfile.JSON_RPC_V0_3.getDisplayName(),
            A2AProtocolProfile.HTTP_REST_V1.getDisplayName()
    });
    private final JLabeledTextField baseUrlField = new JLabeledTextField("Agent Base URL:");
    private final JLabeledTextField cardPathField = new JLabeledTextField("Agent Card Path:");
    private final JComboBox<String> cacheScopeCombo = new JComboBox<>(new String[]{
            A2ASampler.CACHE_PER_USER,
            A2ASampler.CACHE_GLOBAL,
            A2ASampler.CACHE_DISABLED
    });
    private final JTextArea promptArea = new JTextArea(4, 50);
    private final JScrollPane promptScroll = new JScrollPane(promptArea);
    private final JLabeledTextField expectedField = new JLabeledTextField("Expected Response Substring (optional):");
    private final JLabeledTextField tokenField = new JLabeledTextField("Bearer Token (optional):");

    // Advanced tab
    private final JLabeledTextField rpcPathField = new JLabeledTextField("Fallback Endpoint Path:");
    private final JLabeledTextField pollIntervalField = new JLabeledTextField("Poll Interval (ms):");
    private final JLabeledTextField timeoutField = new JLabeledTextField("Task Timeout (ms):");
    private final JCheckBox returnImmediatelyCheck = new JCheckBox("Non-blocking (returnImmediately = true, forces GetTask polling)", false);
    private final JLabeledTextField contextIdField = new JLabeledTextField("Context ID (multi-turn, e.g. ${A2A_CONTEXT_ID}):");
    private final JLabeledTextField taskIdField = new JLabeledTextField("Task ID (resume task, optional):");
    private final JTextArea customHeadersArea = new JTextArea(4, 50);

    public A2ASamplerGui() {
        setLayout(new BorderLayout(0, 5));
        setBorder(makeBorder());
        add(makeTitlePanel(), BorderLayout.NORTH);

        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Basic", buildBasicPanel());
        tabs.addTab("Advanced", buildAdvancedPanel());
        add(tabs, BorderLayout.CENTER);
    }

    private JPanel buildBasicPanel() {
        JPanel panel = new VerticalPanel();

        JPanel protoRow = new JPanel(new FlowLayout(FlowLayout.LEFT));
        protoRow.add(new JLabel("A2A Protocol / Version:"));
        protoRow.add(protocolCombo);
        panel.add(protoRow);

        panel.add(baseUrlField);
        panel.add(cardPathField);

        JPanel cacheRow = new JPanel(new FlowLayout(FlowLayout.LEFT));
        cacheRow.add(new JLabel("Agent Card Cache:"));
        cacheRow.add(cacheScopeCombo);
        panel.add(cacheRow);

        JPanel promptHeader = new JPanel(new BorderLayout());
        promptHeader.add(new JLabel("Prompt / Message Text:"), BorderLayout.WEST);
        JPanel sizeButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        JButton shrinkBtn = createCompactButton("-");
        JButton growBtn = createCompactButton("+");
        shrinkBtn.setToolTipText("Decrease prompt box height");
        growBtn.setToolTipText("Increase prompt box height");
        shrinkBtn.addActionListener(e -> adjustPromptHeight(-28));
        growBtn.addActionListener(e -> adjustPromptHeight(28));
        sizeButtons.add(shrinkBtn);
        sizeButtons.add(growBtn);
        promptHeader.add(sizeButtons, BorderLayout.EAST);
        panel.add(promptHeader);

        promptArea.setLineWrap(true);
        promptArea.setWrapStyleWord(true);
        setPromptHeight(DEFAULT_PROMPT_HEIGHT);
        panel.add(promptScroll);

        panel.add(expectedField);
        panel.add(tokenField);
        return panel;
    }

    private JPanel buildAdvancedPanel() {
        JPanel panel = new VerticalPanel();
        panel.add(rpcPathField);
        panel.add(pollIntervalField);
        panel.add(timeoutField);
        panel.add(returnImmediatelyCheck);
        panel.add(contextIdField);
        panel.add(taskIdField);

        JPanel headersHeader = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 2));
        headersHeader.add(new JLabel("Custom Headers (Header: Value per line, e.g. X-API-Key: ...):"));
        panel.add(headersHeader);

        customHeadersArea.setLineWrap(false);
        JScrollPane headersScroll = new JScrollPane(customHeadersArea);
        headersScroll.setPreferredSize(new Dimension(520, 82));
        headersScroll.setMaximumSize(new Dimension(Integer.MAX_VALUE, 140));
        panel.add(headersScroll);
        return panel;
    }

    private static JButton createCompactButton(String text) {
        JButton btn = new JButton(text);
        btn.setMargin(new Insets(1, 6, 1, 6));
        btn.setFocusable(false);
        return btn;
    }

    private void adjustPromptHeight(int delta) {
        int current = promptScroll.getPreferredSize().height;
        int next = Math.max(MIN_PROMPT_HEIGHT, Math.min(MAX_PROMPT_HEIGHT, current + delta));
        setPromptHeight(next);
        promptScroll.revalidate();
        if (promptScroll.getParent() != null) {
            promptScroll.getParent().revalidate();
            promptScroll.getParent().repaint();
        }
    }

    private void setPromptHeight(int height) {
        promptScroll.setMinimumSize(new Dimension(200, MIN_PROMPT_HEIGHT));
        promptScroll.setPreferredSize(new Dimension(520, height));
        promptScroll.setMaximumSize(new Dimension(Integer.MAX_VALUE, height));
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
        element.setProperty(A2ASampler.PROMPT_TEXT, promptArea.getText());
        element.setProperty(A2ASampler.CONTEXT_ID, contextIdField.getText());
        element.setProperty(A2ASampler.TASK_ID, taskIdField.getText());
        element.setProperty(A2ASampler.RETURN_IMMEDIATELY, returnImmediatelyCheck.isSelected());
        element.setProperty(A2ASampler.POLL_INTERVAL_MS, pollIntervalField.getText());
        element.setProperty(A2ASampler.TASK_TIMEOUT_MS, timeoutField.getText());
        element.setProperty(A2ASampler.EXPECTED_SUBSTRING, expectedField.getText());
        element.setProperty(A2ASampler.BEARER_TOKEN, tokenField.getText());
        element.setProperty(A2ASampler.CUSTOM_HEADERS, customHeadersArea.getText());
        element.removeProperty(A2ASampler.STREAMING_MODE);
        element.removeProperty("A2ASampler.messageMode");
    }

    @Override
    public void configure(TestElement element) {
        super.configure(element);
        String profile = element.getPropertyAsString(A2ASampler.PROTOCOL_PROFILE,
                A2AProtocolProfile.JSON_RPC_V1_0.getDisplayName());
        if (profile.isBlank() || "Use A2A Defaults".equals(profile) || "Auto (from Agent Card)".equals(profile)) {
            profile = A2AProtocolProfile.JSON_RPC_V1_0.getDisplayName();
        }
        protocolCombo.setSelectedItem(profile);

        baseUrlField.setText(nonBlank(element.getPropertyAsString(A2ASampler.BASE_URL, ""), "http://localhost:8080"));
        cardPathField.setText(nonBlank(element.getPropertyAsString(A2ASampler.AGENT_CARD_PATH, ""), "/.well-known/agent-card.json"));

        String cacheScope = element.getPropertyAsString(A2ASampler.CACHE_SCOPE, A2ASampler.CACHE_PER_USER);
        cacheScopeCombo.setSelectedItem(
                (cacheScope.isBlank() || "Use A2A Defaults".equals(cacheScope)) ? A2ASampler.CACHE_PER_USER : cacheScope);

        rpcPathField.setText(nonBlank(element.getPropertyAsString(A2ASampler.RPC_PATH, ""), "/"));
        promptArea.setText(element.getPropertyAsString(A2ASampler.PROMPT_TEXT, "Find three available hotels in Paris."));
        contextIdField.setText(element.getPropertyAsString(A2ASampler.CONTEXT_ID, ""));
        taskIdField.setText(element.getPropertyAsString(A2ASampler.TASK_ID, ""));
        returnImmediatelyCheck.setSelected(element.getPropertyAsBoolean(A2ASampler.RETURN_IMMEDIATELY, false));
        pollIntervalField.setText(nonBlank(element.getPropertyAsString(A2ASampler.POLL_INTERVAL_MS, ""), "500"));
        timeoutField.setText(nonBlank(element.getPropertyAsString(A2ASampler.TASK_TIMEOUT_MS, ""), "30000"));
        expectedField.setText(element.getPropertyAsString(A2ASampler.EXPECTED_SUBSTRING, ""));
        tokenField.setText(element.getPropertyAsString(A2ASampler.BEARER_TOKEN, ""));
        customHeadersArea.setText(element.getPropertyAsString(A2ASampler.CUSTOM_HEADERS, ""));
    }

    @Override
    public void clearGui() {
        super.clearGui();
        protocolCombo.setSelectedIndex(0);
        baseUrlField.setText("http://localhost:8080");
        cardPathField.setText("/.well-known/agent-card.json");
        cacheScopeCombo.setSelectedItem(A2ASampler.CACHE_PER_USER);
        rpcPathField.setText("/");
        promptArea.setText("Find three available hotels in Paris.");
        setPromptHeight(DEFAULT_PROMPT_HEIGHT);
        contextIdField.setText("");
        taskIdField.setText("");
        returnImmediatelyCheck.setSelected(false);
        pollIntervalField.setText("500");
        timeoutField.setText("30000");
        expectedField.setText("");
        tokenField.setText("");
        customHeadersArea.setText("");
    }

    private static String nonBlank(String value, String fallback) {
        return (value == null || value.isBlank()) ? fallback : value;
    }
}
