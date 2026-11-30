package edu.icesi.smartgrid.ami.distribuida.ingesta;

import edu.icesi.smartgrid.ami.comun.CatalogoEventos;
import edu.icesi.smartgrid.ami.comun.DecodificadorR12;
import edu.icesi.smartgrid.ami.comun.LecturaR12;
import edu.icesi.smartgrid.ami.comun.RepositorioAmi;
import edu.icesi.smartgrid.ami.contratos.Acuse;
import edu.icesi.smartgrid.ami.contratos.Evento;
import edu.icesi.smartgrid.ami.contratos.IAlmacenamientoEventosPrx;
import edu.icesi.smartgrid.ami.contratos.IConsultaEstadoEventos;
import edu.icesi.smartgrid.ami.contratos.ReporteCampo;
import edu.icesi.smartgrid.ami.contratos.ServicioNoDisponible;
import java.util.Map;

/**
 * C3. Gestor de eventos: categoriza y prioriza (IClasificacionEventos), guarda los reportes de
 * cuadrilla en el Event Store (IAlmacenamientoEventos de C4) y responde las consultas de eventos
 * (IConsultaEstadoEventos).
 */
public final class C3GestorEventos implements IClasificacionEventos {
    private final CatalogoEventos catalogo = CatalogoEventos.cargar();
    private final IAlmacenamientoEventosPrx c4;

    public C3GestorEventos(IAlmacenamientoEventosPrx c4) { this.c4 = c4; }

    @Override
    public CatalogoEventos.Clasificacion clasificar(LecturaR12 lectura) { return catalogo.clasificarTelemetria(lectura); }

    @Override
    public Acuse registrarReporte(RepositorioAmi.Reporte r) throws ServicioNoDisponible {
        var k = catalogo.clasificarReporte(r.tipo());
        String fecha = DecodificadorR12.FORMATO.format(r.fechaHora());
        var evento = new Evento(true, r.idMensaje(), r.medidorId(), r.transformadorId(), k.codigo(), k.categoria(),
                k.prioridad(), k.estado().name(), fecha, "FIELD_TERMINAL");
        return c4.almacenarReporte(new ReporteCampo(r.idMensaje(), r.tecnicoId(), r.transformadorId(),
                r.medidorId(), r.tipo(), fecha, r.observacion()), evento);
    }

    @Override
    public Map<String, CatalogoEventos.Regla> menuCampo() { return catalogo.menuCampo(); }

    public IConsultaEstadoEventos consultaEstadoEventos() {
        return (limite, actual) -> c4.consultarEventos(limite);
    }
}
