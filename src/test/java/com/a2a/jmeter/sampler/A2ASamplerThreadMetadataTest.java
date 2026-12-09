package com.a2a.jmeter.sampler;

import org.apache.jmeter.threads.JMeterContext;
import org.apache.jmeter.threads.JMeterContextService;
import org.apache.jmeter.threads.JMeterVariables;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class A2ASamplerThreadMetadataTest {

    @Test
    void populatesIterationFromJMeterVariables() {
        JMeterContext context = JMeterContextService.getContext();
        JMeterVariables previousVars = context.getVariables();
        try {
            JMeterVariables vars = new JMeterVariables();
            vars.incIteration();
            vars.incIteration();
            context.setVariables(vars);

            A2ASampleResult result = new A2ASampleResult();
            A2ASampler.populateThreadMetadata(result);

            assertEquals(2, result.getIteration());
        } finally {
            context.setVariables(previousVars);
        }
    }
}
