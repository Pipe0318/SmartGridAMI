package edu.icesi.smartgrid.ami.distribuida.almacenamiento;

import com.zeroc.Ice.Current;
import edu.icesi.smartgrid.ami.analitica.anual.Fuente;
import edu.icesi.smartgrid.ami.contratos.IConsultaHistorica;
import edu.icesi.smartgrid.ami.contratos.Particion;
import edu.icesi.smartgrid.ami.contratos.ServicioNoDisponible;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

/**
 * C4, interfaz IConsultaHistorica: sirve el repositorio historico anual por bloques (solo lectura)
 * y las ultimas lecturas que ya estan en la base.
 */
public final class C4ConsultaHistorica implements IConsultaHistorica {
    private static final int BLOQUE_MAXIMO = 8 * 1024 * 1024;

    /** Consulta de lecturas persistidas; puede no existir si el nodo corre solo con el historico. */
    public interface LecturasPersistidas { String recientes(String medidorId, int limite) throws Exception; }

    private final Path archivo;
    private final Fuente fuente;
    private final LecturasPersistidas base;

    public C4ConsultaHistorica(Path archivo, LecturasPersistidas base) throws IOException {
        this.archivo = archivo;
        this.base = base;
        this.fuente = archivo != null && Files.isReadable(archivo) ? Fuente.archivo(archivo) : null;
    }

    private Fuente fuente() throws ServicioNoDisponible {
        if (fuente == null) throw new ServicioNoDisponible("No hay historico configurado en " + archivo);
        return fuente;
    }

    @Override
    public Particion[] particiones(long bytesPorParticion, Current actual) throws ServicioNoDisponible {
        try {
            return Fuente.partir(fuente().tamano(), bytesPorParticion).stream()
                    .map(r -> new Particion(r.numero(), r.inicio(), r.fin())).toArray(Particion[]::new);
        } catch (IOException | IllegalArgumentException e) { throw new ServicioNoDisponible(e.getMessage()); }
    }

    @Override
    public byte[] leerBloque(long desde, int longitud, Current actual) throws ServicioNoDisponible {
        if (desde < 0 || longitud < 1 || longitud > BLOQUE_MAXIMO) throw new ServicioNoDisponible("Bloque fuera de rango");
        try {
            byte[] buffer = new byte[longitud];
            int leidos = fuente().leer(desde, buffer, 0, longitud);
            if (leidos <= 0) return new byte[0];
            return leidos == longitud ? buffer : Arrays.copyOf(buffer, leidos);
        } catch (IOException e) { throw new ServicioNoDisponible("Error leyendo el historico"); }
    }

    @Override
    public String lecturasRecientes(String medidorId, int limite, Current actual) throws ServicioNoDisponible {
        if (base == null) throw new ServicioNoDisponible("Este nodo no tiene base de datos");
        try { return base.recientes(medidorId, Math.max(1, Math.min(limite, 500))); }
        catch (Exception e) { throw new ServicioNoDisponible("No se pudo consultar la base"); }
    }
}
