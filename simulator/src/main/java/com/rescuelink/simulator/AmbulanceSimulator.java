package com.rescuelink.simulator;

import java.util.logging.ConsoleHandler;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.Locale;

public final class AmbulanceSimulator {
    private static final Logger LOG = Logger.getLogger(AmbulanceSimulator.class.getName());

    private AmbulanceSimulator() {
    }

    public static void main(String[] args) throws Exception {
        configureLogging();

        if (args.length != 1) {
            System.err.println("Usage: java -jar target/rescuelink-simulator.jar AMB-01");
            System.exit(2);
        }

        String ambulanceId = args[0].trim().toUpperCase(Locale.ROOT);
        if (!ambulanceId.matches("AMB-0[1-3]")) {
            System.err.println("Ambulance ID must be AMB-01, AMB-02 or AMB-03");
            System.exit(2);
        }

        String host = System.getenv().getOrDefault("RESCUELINK_TCP_HOST", "127.0.0.1");
        int port = Integer.parseInt(System.getenv().getOrDefault("RESCUELINK_TCP_PORT", "9001"));

        LOG.log(Level.INFO, "Starting ambulance simulator {0}", ambulanceId);
        new SimulatorClient(ambulanceId, host, port).run();
    }

    private static void configureLogging() {
        Logger root = Logger.getLogger("");
        root.setLevel(Level.INFO);
        root.setUseParentHandlers(false);

        ConsoleHandler handler = new ConsoleHandler();
        handler.setLevel(Level.INFO);
        root.addHandler(handler);
    }
}
