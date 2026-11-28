package edu.icesi.smartgrid.ami.simulador;

import BootstrapSmoke.Marker;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotNull;

class BootstrapSmokeTest {
    @Test
    void generatedSliceTypesAreAvailableToTheTestBuild() {
        assertNotNull(Marker.class);
    }
}
