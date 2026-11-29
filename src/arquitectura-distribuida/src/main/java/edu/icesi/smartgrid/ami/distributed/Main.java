package edu.icesi.smartgrid.ami.distributed;

public final class Main {
    private Main() { }
    public static void main(String[] args) throws Exception {
        if (args.length != 1) throw new IllegalArgumentException("Uso: migrate | broker | worker | dashboard");
        Config config = Config.load();
        Store store = new Store(config);
        switch (args[0]) {
            case "migrate" -> store.migrate();
            case "worker" -> new Worker(store, config, AnnualEngine.load()).run(Config.env("AMI_WORKER_QUEUE", "realtime"));
            case "broker" -> {
                var properties = com.zeroc.Ice.Util.createProperties();
                properties.setProperty("Ice.MessageSizeMax", "128");
                properties.setProperty("Ice.ThreadPool.Server.Size", "4");
                properties.setProperty("Ice.ThreadPool.Server.SizeMax", "16");
                var init = new com.zeroc.Ice.InitializationData(); init.properties = properties;
                try (var communicator = com.zeroc.Ice.Util.initialize(init)) {
                    var adapter = communicator.createObjectAdapterWithEndpoints("P4Broker", Config.env("AMI_ICE_ENDPOINTS", "tcp -h 127.0.0.1 -p 10010"));
                    adapter.add(new Ingress(store, AnnualEngine.load()), com.zeroc.Ice.Util.stringToIdentity("P4Ingestion"));
                    Runtime.getRuntime().addShutdownHook(new Thread(communicator::shutdown));
                    adapter.activate(); System.out.println("Broker Ice iniciado; ACK=cola persistida"); communicator.waitForShutdown();
                }
            }
            case "dashboard" -> new DashboardApi(store, config).run();
            default -> throw new IllegalArgumentException("Rol desconocido");
        }
    }
}
