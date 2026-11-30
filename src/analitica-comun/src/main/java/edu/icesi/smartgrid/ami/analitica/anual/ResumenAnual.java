package edu.icesi.smartgrid.ami.analitica.anual;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/** Resultado parcial (de una particion) o total del recorrido del historico. */
public final class ResumenAnual {
    public final int anio;
    public long filas;
    public long filasInvalidas;
    public long filasOtroAnio;
    public long bytes;
    public final Map<String, EstadisticaMes> porMedidorMes = new TreeMap<>();

    public ResumenAnual(int anio) { this.anio = anio; }

    static String clave(String medidor, int mes) { return medidor + '|' + (mes < 10 ? "0" : "") + mes; }

    public synchronized void unir(ResumenAnual otro) {
        if (anio != otro.anio) throw new IllegalArgumentException("Se mezclaron anios distintos");
        filas += otro.filas;
        filasInvalidas += otro.filasInvalidas;
        filasOtroAnio += otro.filasOtroAnio;
        bytes += otro.bytes;
        otro.porMedidorMes.forEach((clave, valor) -> porMedidorMes
                .computeIfAbsent(clave, k -> new EstadisticaMes(valor.medidor, valor.mes, valor.transformador))
                .unir(valor));
    }

    /** Formato binario comprimido: es lo que un worker le devuelve al coordinador. */
    public byte[] serializar() {
        var buffer = new ByteArrayOutputStream();
        try (var salida = new DataOutputStream(new GZIPOutputStream(buffer))) {
            salida.writeInt(anio);
            salida.writeLong(filas);
            salida.writeLong(filasInvalidas);
            salida.writeLong(filasOtroAnio);
            salida.writeLong(bytes);
            salida.writeInt(porMedidorMes.size());
            for (var e : porMedidorMes.values()) e.escribir(salida);
        } catch (IOException e) { throw new UncheckedIOException(e); }
        return buffer.toByteArray();
    }

    public static ResumenAnual deserializar(byte[] datos) {
        try (var entrada = new DataInputStream(new GZIPInputStream(new ByteArrayInputStream(datos)))) {
            var resumen = new ResumenAnual(entrada.readInt());
            resumen.filas = entrada.readLong();
            resumen.filasInvalidas = entrada.readLong();
            resumen.filasOtroAnio = entrada.readLong();
            resumen.bytes = entrada.readLong();
            for (int i = entrada.readInt(); i > 0; i--) {
                var e = EstadisticaMes.leer(entrada);
                resumen.porMedidorMes.put(clave(e.medidor, e.mes), e);
            }
            return resumen;
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }
}
