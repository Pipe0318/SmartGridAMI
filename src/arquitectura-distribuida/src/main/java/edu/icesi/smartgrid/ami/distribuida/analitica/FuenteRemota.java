package edu.icesi.smartgrid.ami.distribuida.analitica;

import edu.icesi.smartgrid.ami.analitica.anual.Fuente;
import edu.icesi.smartgrid.ami.contratos.IConsultaHistoricaPrx;
import edu.icesi.smartgrid.ami.contratos.ServicioNoDisponible;
import java.io.IOException;

/** El historico visto a traves de C4 (IConsultaHistorica), bloque a bloque por TCP/IP. */
public final class FuenteRemota implements Fuente {
    private final IConsultaHistoricaPrx c4;

    public FuenteRemota(IConsultaHistoricaPrx c4) { this.c4 = c4; }

    @Override
    public long tamano() throws IOException {
        try {
            var partes = c4.particiones(Long.MAX_VALUE);
            return partes.length == 0 ? 0 : partes[partes.length - 1].fin;
        } catch (ServicioNoDisponible e) { throw new IOException(e.motivo, e); }
    }

    @Override
    public int leer(long desde, byte[] destino, int offset, int longitud) throws IOException {
        try {
            byte[] bloque = c4.leerBloque(desde, longitud);
            if (bloque.length == 0) return -1;
            System.arraycopy(bloque, 0, destino, offset, bloque.length);
            return bloque.length;
        } catch (ServicioNoDisponible e) { throw new IOException(e.motivo, e); }
        catch (com.zeroc.Ice.LocalException e) { throw new IOException("C4 no responde", e); }
    }
}
