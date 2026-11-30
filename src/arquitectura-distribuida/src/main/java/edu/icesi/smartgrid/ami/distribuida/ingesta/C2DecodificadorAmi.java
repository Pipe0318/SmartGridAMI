package edu.icesi.smartgrid.ami.distribuida.ingesta;

import edu.icesi.smartgrid.ami.comun.DecodificadorR12;
import edu.icesi.smartgrid.ami.comun.LecturaR12;
import edu.icesi.smartgrid.ami.contratos.Acuse;
import edu.icesi.smartgrid.ami.contratos.IAlmacenamientoTelemetriaPrx;
import edu.icesi.smartgrid.ami.contratos.RegistroLectura;
import edu.icesi.smartgrid.ami.contratos.ServicioNoDisponible;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * C2. Decodificador AMI. Extrae los campos R12 y entrega a C4 las lecturas ya decodificadas
 * que no traen evento (IAlmacenamientoTelemetria).
 */
public final class C2DecodificadorAmi implements IExtraccionAMI {
    private final IAlmacenamientoTelemetriaPrx c4;

    public C2DecodificadorAmi(IAlmacenamientoTelemetriaPrx c4) { this.c4 = c4; }

    @Override
    public LecturaR12 extraer(String trama) { return DecodificadorR12.decodificar(trama); }

    @Override
    public CompletableFuture<Acuse[]> almacenar(List<RegistroLectura> lecturas) {
        try { return c4.almacenarLecturasAsync(lecturas.toArray(RegistroLectura[]::new)); }
        catch (com.zeroc.Ice.LocalException e) { return CompletableFuture.failedFuture(new ServicioNoDisponible("C4")); }
    }
}
