package edu.icesi.smartgrid.ami.comun;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DominioComunTest {
    private final CatalogoEventos catalogo = CatalogoEventos.cargar();

    @Test
    void extraeLosSieteCamposDeR12() {
        var l = DecodificadorR12.decodificar("SM-0001,T-101,2025-01-01 00:00:30,119.6,0.863,4411.13,NORMAL");
        assertEquals("SM-0001", l.medidorId());
        assertEquals("T-101", l.transformadorId());
        assertEquals(30, l.fechaHora().getSecond());
        assertEquals(119.6, l.voltajeRms());
        assertEquals(0.863, l.potenciaActivaKw());
        assertEquals(4411.13, l.energiaAcumuladaKwh());
        assertEquals("NORMAL", l.codigoEvento());
        assertEquals(l, DecodificadorR12.decodificar(l.comoTrama()));
    }

    @Test
    void rechazaTramasMalFormadas() {
        for (String mala : new String[]{null, "", "a,b,c",
                "SM-1,T-1,2025-02-30 00:00:00,120,1,1,NORMAL",    // fecha que no existe
                "SM-1,T-1,2025-01-01 00:00:00,abc,1,1,NORMAL",
                "SM-1,T-1,2025-01-01 00:00:00,-1,1,1,NORMAL",
                "SM-1,T-1,2025-01-01 00:00:00,NaN,1,1,NORMAL",
                ",T-1,2025-01-01 00:00:00,120,1,1,NORMAL"})
            assertThrows(IllegalArgumentException.class, () -> DecodificadorR12.decodificar(mala), String.valueOf(mala));
    }

    private CatalogoEventos.Clasificacion clasificar(double voltaje, String codigo) {
        return catalogo.clasificarTelemetria(DecodificadorR12.decodificar(
                "SM-1,T-1,2025-01-01 00:00:00," + voltaje + ",1,1," + codigo));
    }

    @Test
    void categorizaYPriorizaLosEventosDeR1() {
        assertFalse(clasificar(120, "NORMAL").esEvento());
        assertEquals(EstadoRed.CORTE_ENERGIA, clasificar(10, "LAST_GASP").estado());
        assertEquals(1, clasificar(120, "TAMPER_ALARM").prioridad());
        assertEquals(EstadoRed.SOSPECHA_FRAUDE, clasificar(120, "TAMPER").estado());
        assertEquals("CALIDAD", clasificar(100, "VOLTAGE_SAG").categoria());
        // aunque el medidor diga NORMAL, una tension fuera del 10 % se reporta
        assertEquals("VOLTAGE_DROP", clasificar(100, "NORMAL").codigo());
        assertEquals("OVERVOLTAGE", clasificar(140, "NORMAL").codigo());
        var raro = clasificar(120, "ALGO_NUEVO");
        assertTrue(raro.esEvento());
        assertFalse(raro.reconocido());
    }

    @Test
    void losReportesDeCampoSoloAceptanElMenuParametrizado() {
        assertEquals(4, catalogo.menuCampo().size());
        assertEquals(EstadoRed.CORTE_ENERGIA, catalogo.clasificarReporte("FUSIBLE_PRIMARIO_FUNDIDO").estado());
        assertThrows(IllegalArgumentException.class, () -> catalogo.clasificarReporte("OTRA_COSA"));
    }

    /** QAW-4: un codigo de evento nuevo se registra solo con configuracion. */
    @Test
    void unCodigoNuevoSeAgregaSinTocarElCodigo(@TempDir Path carpeta) throws IOException {
        Path archivo = carpeta.resolve("catalogo.properties");
        Files.writeString(archivo, "telemetria.PHASE_LOSS=SUMINISTRO|1|CORTE_ENERGIA|Perdida de fase\n");
        var lectura = DecodificadorR12.decodificar("SM-1,T-1,2025-01-01 00:00:00,120,1,1,PHASE_LOSS");
        assertFalse(catalogo.clasificarTelemetria(lectura).reconocido());
        var k = CatalogoEventos.cargar(archivo.toString()).clasificarTelemetria(lectura);
        assertTrue(k.reconocido());
        assertEquals(EstadoRed.CORTE_ENERGIA, k.estado());
        assertEquals(1, k.prioridad());
    }

    @Test
    void elTokenNoSePuedeAlterarNiUsarVencido() {
        String secreto = "secreto-de-prueba-largo";
        long manana = System.currentTimeMillis() / 1000 + 86_400;
        String token = new TokenSesion("1", "op01", "OPERADOR", "", manana).firmar(secreto);
        assertEquals("op01", TokenSesion.verificar(token, secreto).usuario());
        assertThrows(SecurityException.class, () -> TokenSesion.verificar(token, "otro-secreto-igual-de-largo"));
        assertThrows(SecurityException.class, () -> TokenSesion.verificar("x" + token, secreto));
        String vencido = new TokenSesion("1", "op01", "OPERADOR", "", 10).firmar(secreto);
        assertThrows(SecurityException.class, () -> TokenSesion.verificar(vencido, secreto));
    }
}
