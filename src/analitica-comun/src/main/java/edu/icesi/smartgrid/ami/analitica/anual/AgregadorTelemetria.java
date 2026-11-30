package edu.icesi.smartgrid.ami.analitica.anual;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Arrays;

/**
 * Recorre una particion del CSV de telemetria y la resume por medidor y mes.
 * El archivo del curso tiene mas de 700 millones de filas, asi que se lee en bloques y se
 * parsea directo sobre los bytes (crear un String por campo era demasiado lento).
 *
 * <p>Regla de particion: una linea pertenece al rango donde cae su primer byte.</p>
 * No es seguro entre hilos: cada hilo usa su propia instancia.
 */
public final class AgregadorTelemetria {
    private static final int BLOQUE = 4 * 1024 * 1024;
    private static final int MAX_LINEA = 1024;

    private final ResumenAnual resumen;
    private byte[] claveMedidor = new byte[0];
    private byte[] claveTransformador = new byte[0];
    private int claveMes;
    private EstadisticaMes actual;
    private final int[] comas = new int[6];
    private long diaCache = -1;
    private long segundosDia;

    public AgregadorTelemetria(int anio) { this.resumen = new ResumenAnual(anio); }

    public ResumenAnual resumen() { return resumen; }

    public static ResumenAnual procesar(Fuente fuente, Fuente.Rango rango, int anio) throws IOException {
        var agregador = new AgregadorTelemetria(anio);
        agregador.recorrer(fuente, rango.inicio(), rango.fin());
        return agregador.resumen;
    }

    private void recorrer(Fuente fuente, long inicio, long fin) throws IOException {
        byte[] buffer = new byte[BLOQUE + MAX_LINEA];
        long posicion = Math.max(0, inicio - 1);   // un byte antes, para saber si inicio cae justo en una linea nueva
        long inicioLinea = posicion;               // posicion en el archivo de la linea que va en buffer[0]
        boolean saltando = inicio > 0;             // la primera linea (o su cola) es del rango anterior
        int pendiente = 0;                         // bytes de una linea incompleta al comienzo del buffer
        while (inicioLinea < fin) {
            int leidos = fuente.leer(posicion, buffer, pendiente, BLOQUE);
            if (leidos <= 0) {
                if (pendiente > 0 && !saltando) linea(buffer, 0, pendiente);   // ultima linea sin salto
                break;
            }
            posicion += leidos;
            int total = pendiente + leidos;
            int desde = 0;
            for (int i = pendiente; i < total && inicioLinea < fin; i++) {
                if (buffer[i] != '\n') continue;
                if (saltando) saltando = false;
                else linea(buffer, desde, i);
                inicioLinea += i + 1 - desde;
                desde = i + 1;
            }
            pendiente = total - desde;
            if (inicioLinea < fin) {
                if (pendiente > MAX_LINEA) throw new IOException("Linea demasiado larga cerca del byte " + inicioLinea);
                System.arraycopy(buffer, desde, buffer, 0, pendiente);
            }
        }
        resumen.bytes += fin - inicio;
    }

    private void linea(byte[] b, int desde, int hasta) {
        if (hasta > desde && b[hasta - 1] == '\r') hasta--;
        if (hasta <= desde) return;
        int n = 0;
        for (int i = desde; i < hasta; i++) {
            if (b[i] == ',') {
                if (n == 6) { n++; break; }
                comas[n++] = i;
            }
        }
        if (n != 6) { resumen.filasInvalidas++; return; }
        int ts = comas[1] + 1;
        if (comas[2] - ts != 19) {
            if (b[desde] != 'm') resumen.filasInvalidas++;   // la unica linea que empieza con 'm' es el encabezado
            return;
        }
        int anio = entero(b, ts, 4), mes = entero(b, ts + 5, 2), dia = entero(b, ts + 8, 2);
        int hora = entero(b, ts + 11, 2), minuto = entero(b, ts + 14, 2), segundo = entero(b, ts + 17, 2);
        if (anio < 0 || mes < 1 || mes > 12 || dia < 1 || dia > 31 || hora < 0 || hora > 23
                || minuto < 0 || minuto > 59 || segundo < 0 || segundo > 59) { resumen.filasInvalidas++; return; }
        if (anio != resumen.anio) { resumen.filasOtroAnio++; return; }
        double voltaje = decimal(b, comas[2] + 1, comas[3]);
        double potencia = decimal(b, comas[3] + 1, comas[4]);
        double kwh = decimal(b, comas[4] + 1, comas[5]);
        if (Double.isNaN(voltaje) || Double.isNaN(potencia) || Double.isNaN(kwh) || kwh < 0 || voltaje < 0) {
            resumen.filasInvalidas++;
            return;
        }
        long clavedia = mes * 100L + dia;
        if (clavedia != diaCache) {
            try { segundosDia = LocalDate.of(anio, mes, dia).toEpochDay() * 86_400; }
            catch (java.time.DateTimeException e) { resumen.filasInvalidas++; return; }
            diaCache = clavedia;
        }
        if (actual == null || mes != claveMes
                || !Arrays.equals(b, desde, comas[0], claveMedidor, 0, claveMedidor.length)
                || !Arrays.equals(b, comas[0] + 1, comas[1], claveTransformador, 0, claveTransformador.length)) {
            claveMedidor = Arrays.copyOfRange(b, desde, comas[0]);
            claveTransformador = Arrays.copyOfRange(b, comas[0] + 1, comas[1]);
            claveMes = mes;
            String medidor = new String(claveMedidor, StandardCharsets.UTF_8);
            String transformador = new String(claveTransformador, StandardCharsets.UTF_8);
            actual = resumen.porMedidorMes.computeIfAbsent(ResumenAnual.clave(medidor, mes),
                    k -> new EstadisticaMes(medidor, mes, transformador));
            if (!actual.transformador.equals(transformador)) actual.transformadorAmbiguo = true;
        }
        actual.agregar(segundosDia + hora * 3600L + minuto * 60L + segundo, voltaje, potencia, kwh);
        int codigo = comas[5] + 1;
        if (!esNormal(b, codigo, hasta))
            actual.eventos.merge(new String(b, codigo, hasta - codigo, StandardCharsets.UTF_8), 1L, Long::sum);
        resumen.filas++;
    }

    private static boolean esNormal(byte[] b, int desde, int hasta) {
        return hasta - desde == 6 && b[desde] == 'N' && b[desde + 1] == 'O' && b[desde + 2] == 'R'
                && b[desde + 3] == 'M' && b[desde + 4] == 'A' && b[desde + 5] == 'L';
    }

    private static int entero(byte[] b, int desde, int largo) {
        int valor = 0;
        for (int i = desde; i < desde + largo; i++) {
            int d = b[i] - '0';
            if (d < 0 || d > 9) return -1;
            valor = valor * 10 + d;
        }
        return valor;
    }

    private static final double[] POTENCIAS = {1, 10, 100, 1_000, 10_000, 100_000, 1_000_000, 1e7, 1e8, 1e9};

    /** Decimal sencillo (signo, digitos, punto). Cualquier otra forma pasa por Double.parseDouble. */
    static double decimal(byte[] b, int desde, int hasta) {
        if (desde >= hasta) return Double.NaN;
        int i = desde;
        boolean negativo = b[i] == '-';
        if (negativo) i++;
        long mantisa = 0;
        int decimales = -1, digitos = 0;
        for (; i < hasta; i++) {
            int d = b[i] - '0';
            if (d >= 0 && d <= 9) {
                mantisa = mantisa * 10 + d;
                digitos++;
                if (decimales >= 0) decimales++;
            } else if (b[i] == '.' && decimales < 0) {
                decimales = 0;
            } else {
                return lento(b, desde, hasta);
            }
        }
        if (digitos == 0 || digitos > 15 || decimales > 9) return lento(b, desde, hasta);
        double valor = mantisa / POTENCIAS[Math.max(0, decimales)];
        return negativo ? -valor : valor;
    }

    private static double lento(byte[] b, int desde, int hasta) {
        try {
            double v = Double.parseDouble(new String(b, desde, hasta - desde, StandardCharsets.UTF_8).trim());
            return Double.isFinite(v) ? v : Double.NaN;
        } catch (NumberFormatException e) { return Double.NaN; }
    }
}
