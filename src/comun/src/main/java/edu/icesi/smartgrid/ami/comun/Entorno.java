package edu.icesi.smartgrid.ami.comun;

/** Configuracion por variables de entorno, igual en todos los nodos. */
public final class Entorno {
    private Entorno() { }

    public static String texto(String clave, String porDefecto) {
        String valor = System.getenv(clave);
        return valor == null || valor.isBlank() ? porDefecto : valor.trim();
    }

    public static String obligatorio(String clave) {
        String valor = texto(clave, "");
        if (valor.isEmpty()) throw new IllegalStateException("Falta la variable de entorno " + clave);
        return valor;
    }

    public static int entero(String clave, int porDefecto) {
        int valor = Integer.parseInt(texto(clave, Integer.toString(porDefecto)));
        if (valor < 0) throw new IllegalArgumentException(clave + " no puede ser negativo");
        return valor;
    }
}
