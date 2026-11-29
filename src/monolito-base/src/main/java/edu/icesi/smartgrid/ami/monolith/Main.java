package edu.icesi.smartgrid.ami.monolith;

public final class Main {
    private Main() {}
    public static void main(String[] args) {
        if (args.length != 0 && !(args.length == 1 && args[0].equals("--check"))) throw new IllegalArgumentException("uso: --check");
        var config = AppConfig.from(System.getenv());
        System.out.println("Smart Grid AMI | monolito base | Java " + Runtime.version().feature());
        System.out.println("directorio de datos: " + config.dataDirectory());
        System.out.println("arranque local correcto; receptor de red pendiente");
    }
}
