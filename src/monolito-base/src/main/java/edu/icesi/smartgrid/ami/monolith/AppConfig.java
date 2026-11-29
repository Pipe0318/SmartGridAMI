package edu.icesi.smartgrid.ami.monolith;

import java.nio.file.Path;
import java.util.Map;
public record AppConfig(Path dataDirectory) {
    public AppConfig { if (dataDirectory == null) throw new IllegalArgumentException("directorio requerido"); }
    public static AppConfig from(Map<String,String> env) {
        String dir = env.getOrDefault("AMI_DATA_DIR", "data");
        if (dir.isBlank()) throw new IllegalArgumentException("AMI_DATA_DIR vacio");
        return new AppConfig(Path.of(dir).toAbsolutePath().normalize());
    }
}
