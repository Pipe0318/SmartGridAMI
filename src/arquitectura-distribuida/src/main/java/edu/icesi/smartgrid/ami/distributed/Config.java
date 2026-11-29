package edu.icesi.smartgrid.ami.distributed;

public record Config(String jdbc, String user, String password, int leaseSeconds,
                     int maxAttempts, int capacity, int dashboardPort) {
    public static Config load() {
        return new Config(env("AMI_JDBC_URL", "jdbc:postgresql://localhost:5432/ami"),
                env("AMI_DB_USER", "ami"), required("AMI_DB_PASSWORD"),
                positive("AMI_LEASE_SECONDS", 120), positive("AMI_MAX_ATTEMPTS", 5),
                positive("AMI_QUEUE_CAPACITY", 100000), positive("AMI_DASHBOARD_PORT", 8080));
    }
    public static String env(String key, String fallback) { return System.getenv().getOrDefault(key, fallback); }
    private static String required(String key) {
        String value = System.getenv(key);
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Falta " + key);
        return value;
    }
    private static int positive(String key, int fallback) {
        int value = Integer.parseInt(env(key, Integer.toString(fallback)));
        if (value <= 0) throw new IllegalArgumentException(key + " debe ser positivo");
        return value;
    }
}
