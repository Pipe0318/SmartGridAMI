package edu.icesi.smartgrid.ami.distribuida;

import edu.icesi.smartgrid.ami.comun.BaseDatos;
import edu.icesi.smartgrid.ami.distribuida.almacenamiento.NodoAlmacenamiento;
import edu.icesi.smartgrid.ami.distribuida.analitica.NodoAnalitico;
import edu.icesi.smartgrid.ami.distribuida.apiexterna.NodoApiExterna;
import edu.icesi.smartgrid.ami.distribuida.cod.Inicializador;
import edu.icesi.smartgrid.ami.distribuida.cod.NodoCod;
import edu.icesi.smartgrid.ami.distribuida.gateway.NodoGateway;
import edu.icesi.smartgrid.ami.distribuida.ingesta.NodoWorkerAmi;
import java.nio.file.Path;

/** Un solo jar, un proceso por nodo del diagrama de despliegue. El primer argumento dice cual. */
public final class Main {
    private Main() { }

    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            uso();
            return;
        }
        String[] resto = java.util.Arrays.copyOfRange(args, 1, args.length);
        switch (args[0]) {
            case "inicializar" -> Inicializador.ejecutar();
            case "cargar-historico" -> Inicializador.cargarHistorico(BaseDatos.desdeEntorno(),
                    Path.of(resto.length > 0 ? resto[0] : "resultados/anual"));
            case "gateway" -> NodoGateway.arrancar();               // N4
            case "worker-ami" -> NodoWorkerAmi.arrancar();          // N5: C1, C2, C3, cola e hilos
            case "almacenamiento" -> NodoAlmacenamiento.arrancar(); // N6: C4 y publicador confiable
            case "cod" -> NodoCod.arrancar();                       // N7: C5, C6, C7, C10, C11
            case "api-externa" -> NodoApiExterna.arrancar();        // N9: C12, C13
            case "historico" -> NodoAnalitico.historico();          // C4: solo IConsultaHistorica
            case "analitica" -> NodoAnalitico.coordinador(resto);   // C8 + C9
            case "worker-analitico" -> NodoAnalitico.worker(resto); // workers de C8
            default -> { uso(); System.exit(2); }
        }
    }

    private static void uso() {
        System.out.println("""
                Uso: java -jar arquitectura-distribuida.jar <rol>
                  inicializar         crea el esquema y carga topologia, usuarios y asignaciones
                  cargar-historico    carga en la base los resultados anuales de una carpeta
                  gateway             Servicio Gateway AMI (Proxy hacia los workers)
                  worker-ami          Worker AMI: C1, C2, C3, cola de tareas e hilos
                  almacenamiento      C4 y publicador confiable de eventos
                  cod                 C5, C6, C7, C10, C11 y consumidor confiable
                  api-externa         C12 y C13
                  analitica           C8 y C9. Con --una-vez calcula el anio y termina
                  worker-analitico    worker que procesa particiones para C8
                  historico           C4 sirviendo solo el historico anual""");
    }
}
