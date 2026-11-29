package edu.icesi.smartgrid.ami.analitica;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class BootstrapSmokeTest {
    @Test
    void configuredJavaRuntimeIsAvailable() {
        assertTrue(Runtime.version().feature() >= 21);
    }
}
