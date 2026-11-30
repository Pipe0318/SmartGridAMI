// Contratos remotos (TCP/IP) de Smart Grid AMI.
// Los nombres de las interfaces son los mismos del diagrama de despliegue,
// asi se puede rastrear cada linea del diagrama hasta el codigo.
[["java:package:edu.icesi.smartgrid.ami"]]
module contratos {

    exception SolicitudInvalida { string motivo; };
    exception CapacidadAgotada { string motivo; };
    exception ServicioNoDisponible { string motivo; };

    sequence<byte> Bytes;

    // --- Entrada de telemetria (Gateway AMI -> Worker AMI) ---

    // trama R12: meter_id,transformer_id,timestamp,voltage_rms,active_power,cumulative_kwh,event_code
    struct Datagrama { string idMensaje; string origen; string trama; };
    sequence<Datagrama> Datagramas;

    // estado: PERSISTIDO | DUPLICADO | RECHAZADO
    struct Acuse { string idMensaje; string estado; string detalle; };
    sequence<Acuse> Acuses;

    struct ReporteCampo {
        string idMensaje; string tecnicoId; string transformadorId; string medidorId;
        string tipoEvento; string fechaHora; string observacion;
    };

    /** Provista por C1. Receptor de telemetria (y reexpuesta por el Proxy del gateway). */
    interface IRecepcionDatagramas {
        ["amd"] Acuse recibir(Datagrama datagrama) throws CapacidadAgotada, ServicioNoDisponible;
        idempotent string estadoNodo();
    };

    /** Provista por C1 para los reportes de cuadrilla. */
    interface IIngresoReportesCampo {
        ["amd"] Acuse reportar(ReporteCampo reporte) throws CapacidadAgotada, ServicioNoDisponible;
    };

    // --- Persistencia (C4) ---

    struct Lectura {
        string idMensaje; string origen; string medidorId; string transformadorId; string fechaHora;
        double voltajeRms; double potenciaActivaKw; double energiaAcumuladaKwh; string codigoEvento;
    };

    struct Evento {
        bool presente; string idMensaje; string activoId; string transformadorId; string codigo;
        string categoria; int prioridad; string estadoRed; string fechaHora; string fuente;
    };
    sequence<Evento> Eventos;

    struct RegistroLectura { Lectura datos; Evento evento; string estadoRed; };
    sequence<RegistroLectura> RegistrosLectura;

    interface IAlmacenamientoTelemetria {
        ["amd"] Acuses almacenarLecturas(RegistrosLectura lote) throws ServicioNoDisponible;
    };

    interface IAlmacenamientoEventos {
        Acuse almacenarReporte(ReporteCampo reporte, Evento evento) throws ServicioNoDisponible;
        idempotent Eventos consultarEventos(int limite) throws ServicioNoDisponible;
    };

    struct EstadoMedidor {
        string medidorId; string transformadorId; string fechaHora; string estadoRed;
        string codigoEvento; double voltajeRms; double potenciaActivaKw;
    };
    sequence<EstadoMedidor> EstadosMedidor;

    interface IConsultaUltimoEstado {
        idempotent EstadosMedidor ultimoEstado() throws ServicioNoDisponible;
    };

    struct Particion { int numero; long inicio; long fin; };
    sequence<Particion> ListaParticiones;

    /** Historico anual (repositorio CSV del curso) y lecturas ya persistidas. */
    interface IConsultaHistorica {
        idempotent ListaParticiones particiones(long bytesPorParticion) throws ServicioNoDisponible;
        idempotent Bytes leerBloque(long desde, int longitud) throws ServicioNoDisponible;
        idempotent string lecturasRecientes(string medidorId, int limite) throws ServicioNoDisponible;
    };

    interface IConsultaDatosConsumo {
        idempotent string consumoMensual(string medidorId) throws ServicioNoDisponible;
        idempotent string datosCalidad(string zona) throws ServicioNoDisponible;
    };

    // --- Lo que el servidor COD consulta en el cluster de ingesta ---
    // (IConsultaTopologia e IValidacionSesion viajan por HTTPS/REST, como dice el diagrama)

    interface IConsultaEstadoEventos {
        idempotent Eventos eventosRecientes(int limite) throws ServicioNoDisponible;
    };

    // --- Interno del cluster analitico: C8 reparte particiones a sus workers ---

    struct TrabajoAnalitico { bool hayTrabajo; bool terminado; string corrida; Particion rango; };

    interface ICoordinadorAnalitico {
        TrabajoAnalitico pedirTrabajo(string workerId);
        void entregarResultado(string workerId, string corrida, int numero, Bytes estadisticas, long milisegundos);
        void reportarFallo(string workerId, string corrida, int numero, string motivo);
    };
};
