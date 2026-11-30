package edu.icesi.smartgrid.ami.analitica.anual;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.Map;
import java.util.TreeMap;

/**
 * Resumen de un medidor en un mes. Dos resumenes de tramos distintos se pueden unir,
 * por eso el calculo se puede partir entre workers y da lo mismo que hacerlo seguido.
 */
public final class EstadisticaMes {
    public final String medidor;
    public final int mes;                 // 1..12
    public String transformador;
    public long muestras;
    public long tsPrimero = Long.MAX_VALUE;
    public long tsUltimo = Long.MIN_VALUE;
    public double kwhPrimero;
    public double kwhUltimo;
    public double incrementos;            // suma de subidas del contador dentro del tramo
    public long descensos;                // el contador bajo (reset o dato malo)
    public long desordenadas;             // timestamp repetido o hacia atras
    public double sumaPotencia;
    public long fueraTension;
    public boolean transformadorAmbiguo;
    public final Map<String, Long> eventos = new TreeMap<>();

    public EstadisticaMes(String medidor, int mes, String transformador) {
        this.medidor = medidor;
        this.mes = mes;
        this.transformador = transformador;
    }

    void agregar(long ts, double voltaje, double potencia, double kwh) {
        if (muestras == 0) {
            tsPrimero = tsUltimo = ts;
            kwhPrimero = kwhUltimo = kwh;
        } else if (ts > tsUltimo) {
            double delta = kwh - kwhUltimo;
            if (delta >= 0) incrementos += delta; else descensos++;
            tsUltimo = ts;
            kwhUltimo = kwh;
        } else {
            desordenadas++;
            if (ts < tsPrimero) { tsPrimero = ts; kwhPrimero = kwh; }
        }
        muestras++;
        sumaPotencia += potencia;
        double nominal = voltaje > 160 ? 208 : 120;
        if (voltaje < nominal * 0.9 || voltaje > nominal * 1.1) fueraTension++;
    }

    /** Une otro tramo del mismo medidor y mes (en cualquier orden). */
    public void unir(EstadisticaMes otro) {
        if (!medidor.equals(otro.medidor) || mes != otro.mes) throw new IllegalArgumentException("Resumenes distintos");
        if (otro.muestras == 0) return;
        if (!transformador.equals(otro.transformador)) transformadorAmbiguo = true;
        transformadorAmbiguo |= otro.transformadorAmbiguo;
        if (muestras == 0) {
            tsPrimero = otro.tsPrimero; kwhPrimero = otro.kwhPrimero;
            tsUltimo = otro.tsUltimo; kwhUltimo = otro.kwhUltimo;
            incrementos = otro.incrementos;
        } else {
            boolean otroDespues = otro.tsPrimero > tsUltimo;
            boolean otroAntes = otro.tsUltimo < tsPrimero;
            incrementos += otro.incrementos;
            if (otroDespues || otroAntes) {
                // el salto entre los dos tramos tambien es consumo
                double salto = otroDespues ? otro.kwhPrimero - kwhUltimo : kwhPrimero - otro.kwhUltimo;
                if (salto >= 0) incrementos += salto; else descensos++;
            } else {
                desordenadas++;
            }
            if (otro.tsPrimero < tsPrimero) { tsPrimero = otro.tsPrimero; kwhPrimero = otro.kwhPrimero; }
            if (otro.tsUltimo > tsUltimo) { tsUltimo = otro.tsUltimo; kwhUltimo = otro.kwhUltimo; }
        }
        muestras += otro.muestras;
        descensos += otro.descensos;
        desordenadas += otro.desordenadas;
        sumaPotencia += otro.sumaPotencia;
        fueraTension += otro.fueraTension;
        otro.eventos.forEach((k, v) -> eventos.merge(k, v, Long::sum));
    }

    /** Energia del mes a partir del contador acumulado. Si hubo reset se suman solo las subidas. */
    public double energiaKwh() {
        return descensos == 0 && desordenadas == 0 ? kwhUltimo - kwhPrimero : incrementos;
    }

    void escribir(DataOutput salida) throws IOException {
        salida.writeUTF(medidor);
        salida.writeByte(mes);
        salida.writeUTF(transformador);
        salida.writeLong(muestras);
        salida.writeLong(tsPrimero);
        salida.writeLong(tsUltimo);
        salida.writeDouble(kwhPrimero);
        salida.writeDouble(kwhUltimo);
        salida.writeDouble(incrementos);
        salida.writeLong(descensos);
        salida.writeLong(desordenadas);
        salida.writeDouble(sumaPotencia);
        salida.writeLong(fueraTension);
        salida.writeBoolean(transformadorAmbiguo);
        salida.writeInt(eventos.size());
        for (var e : eventos.entrySet()) {
            salida.writeUTF(e.getKey());
            salida.writeLong(e.getValue());
        }
    }

    static EstadisticaMes leer(DataInput entrada) throws IOException {
        var e = new EstadisticaMes(entrada.readUTF(), entrada.readByte(), entrada.readUTF());
        e.muestras = entrada.readLong();
        e.tsPrimero = entrada.readLong();
        e.tsUltimo = entrada.readLong();
        e.kwhPrimero = entrada.readDouble();
        e.kwhUltimo = entrada.readDouble();
        e.incrementos = entrada.readDouble();
        e.descensos = entrada.readLong();
        e.desordenadas = entrada.readLong();
        e.sumaPotencia = entrada.readDouble();
        e.fueraTension = entrada.readLong();
        e.transformadorAmbiguo = entrada.readBoolean();
        for (int i = entrada.readInt(); i > 0; i--) e.eventos.put(entrada.readUTF(), entrada.readLong());
        return e;
    }
}
