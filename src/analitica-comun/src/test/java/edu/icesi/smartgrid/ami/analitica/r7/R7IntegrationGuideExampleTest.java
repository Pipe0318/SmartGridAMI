package edu.icesi.smartgrid.ami.analitica.r7;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

class R7IntegrationGuideExampleTest {
    @Test
    void completePublishedIntegrationExampleCompilesAndRuns() {
        assertDoesNotThrow(R7IntegrationGuideExample::run);
    }
}
