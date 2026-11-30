package edu.icesi.smartgrid.ami.comun;

import java.io.IOException;
import java.util.Map;
import java.util.NoSuchElementException;

/** Sirve los archivos estaticos empaquetados dentro del jar. */
public final class RecursosWeb {
    private static final Map<String, String> TIPOS = Map.of("html", "text/html; charset=utf-8",
            "js", "text/javascript; charset=utf-8", "css", "text/css; charset=utf-8",
            "json", "application/json; charset=utf-8", "svg", "image/svg+xml", "png", "image/png");

    private RecursosWeb() { }

    public static ServidorHttp.Respuesta servir(String carpeta, String nombre) throws IOException {
        String archivo = nombre.isEmpty() ? "index.html" : nombre;
        // nombres planos solamente: asi no hay forma de salirse de la carpeta
        if (!archivo.matches("[A-Za-z0-9_-]+\\.[a-z]+")) throw new NoSuchElementException("No existe");
        String tipo = TIPOS.get(archivo.substring(archivo.lastIndexOf('.') + 1));
        try (var entrada = tipo == null ? null : RecursosWeb.class.getResourceAsStream(carpeta + archivo)) {
            if (entrada == null) throw new NoSuchElementException("No existe");
            return new ServidorHttp.Respuesta(200, tipo, entrada.readAllBytes());
        }
    }
}
