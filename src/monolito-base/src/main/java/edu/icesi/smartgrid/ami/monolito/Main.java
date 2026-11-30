package edu.icesi.smartgrid.ami.monolito;

import java.nio.file.Path;
import java.util.HashMap;

/** Linea base: todo vive en este unico proceso. */
public final class Main {
    private Main() { }

    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            uso();
            return;
        }
        var opciones = new HashMap<String, String>();
        for (int i = 1; i + 1 < args.length; i += 2) opciones.put(args[i], args[i + 1]);
        switch (args[0]) {
            case "servidor" -> ServidorMonolitico.arrancar();
            case "anual" -> AnalisisAnualSecuencial.ejecutar(
                    Path.of(opciones.getOrDefault("--datos", "datos")),
                    Path.of(opciones.getOrDefault("--telemetria", "datos/telemetria_ami_piloto.csv")),
                    Path.of(opciones.getOrDefault("--salida", "resultados/monolito")),
                    Integer.parseInt(opciones.getOrDefault("--anio", "2025")),
                    Long.parseLong(opciones.getOrDefault("--hasta-bytes", "0")));
            default -> { uso(); System.exit(2); }
        }
    }

    private static void uso() {
        System.out.println("""
                Uso: java -jar monolito-base.jar <modo>
                  servidor recibe datagramas en tiempo real (Ice) y expone consola HTTP
                  anual    calcula R7 del anio completo
                           --datos carpeta --telemetria archivo.csv --salida carpeta --anio 2025""");
    }
}
