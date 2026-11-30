package edu.icesi.smartgrid.ami.analitica.anual;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;

/** De donde salen los bytes del historico: archivo local o, en la distribuida, C4 por la red. */
public interface Fuente extends AutoCloseable {
    long tamano() throws IOException;

    /** Lee a partir de la posicion absoluta y deja los bytes en destino[offset..]; devuelve -1 al final. */
    int leer(long desde, byte[] destino, int offset, int longitud) throws IOException;

    @Override
    default void close() throws IOException { }

    record Rango(int numero, long inicio, long fin) { }

    static List<Rango> partir(long tamano, long bytesPorParte) {
        if (tamano < 0 || bytesPorParte < 1) throw new IllegalArgumentException("Tamano de particion invalido");
        var rangos = new ArrayList<Rango>();
        for (long inicio = 0, n = 0; inicio < tamano; inicio += bytesPorParte, n++)
            rangos.add(new Rango((int) n, inicio, Math.min(tamano, inicio + bytesPorParte)));
        return rangos;
    }

    static Fuente archivo(Path ruta) throws IOException {
        FileChannel canal = FileChannel.open(ruta, StandardOpenOption.READ);   // solo lectura
        return new Fuente() {
            @Override public long tamano() throws IOException { return canal.size(); }
            @Override public int leer(long desde, byte[] destino, int offset, int longitud) throws IOException {
                return canal.read(ByteBuffer.wrap(destino, offset, longitud), desde);
            }
            @Override public void close() throws IOException { canal.close(); }
        };
    }
}
