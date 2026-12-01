package com.rescuelink.simulator;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.ConsoleHandler;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.Locale;

public final class AmbulanceSimulator {
    private static final Logger LOG = Logger.getLogger(AmbulanceSimulator.class.getName());

    private static final List<String> FLEET = List.of("AMB-01", "AMB-02", "AMB-03");

    private AmbulanceSimulator() {
    }

    public static void main(String[] args) throws Exception {
        configureLogging();

        if (args.length != 1) {
            System.err.println("Usage: java -jar target/rescuelink-simulator.jar <AMB-01|AMB-02|AMB-03|ALL>");
            System.exit(2);
        }

        String arg = args[0].trim().toUpperCase(Locale.ROOT);
        List<String> ambulanceIds;
        if (arg.equals("ALL")) {
            ambulanceIds = FLEET;
        } else if (arg.matches("AMB-0[1-3]")) {
            ambulanceIds = List.of(arg);
        } else {
            System.err.println("Ambulance ID must be AMB-01, AMB-02, AMB-03 or ALL");
            System.exit(2);
            return;
        }

        String host = System.getenv().getOrDefault("RESCUELINK_TCP_HOST", "127.0.0.1");
        int tcpPort = Integer.parseInt(System.getenv().getOrDefault("RESCUELINK_TCP_PORT", "9001"));
        int udpPort = Integer.parseInt(System.getenv().getOrDefault("RESCUELINK_UDP_PORT", "9002"));
        String tlsHost = System.getenv().getOrDefault("RESCUELINK_TLS_HOST", host);
        int tlsPort = Integer.parseInt(System.getenv().getOrDefault("RESCUELINK_TLS_PORT", "9443"));

        // UDP heartbeats keep each ambulance Reachable so the dispatcher can assign it.
        for (String ambulanceId : ambulanceIds) {
            new HeartbeatSender(ambulanceId, host, udpPort).start();
        }

        if (ambulanceIds.size() == 1) {
            String ambulanceId = ambulanceIds.get(0);
            LOG.log(Level.INFO, "Starting ambulance simulator {0}", ambulanceId);
            runClient(ambulanceId, host, tcpPort, tlsHost, tlsPort);
            return;
        }

        // Fleet mode: one TCP control client (+ TLS client) per ambulance, each on its own thread.
        List<Thread> threads = new ArrayList<>();
        for (String ambulanceId : ambulanceIds) {
            Thread thread = new Thread(
                    () -> runClient(ambulanceId, host, tcpPort, tlsHost, tlsPort), "sim-" + ambulanceId);
            thread.start();
            threads.add(thread);
        }
        LOG.log(Level.INFO, "Started fleet simulators {0}", ambulanceIds);
        for (Thread thread : threads) {
            thread.join();
        }
    }

    private static void runClient(String ambulanceId, String host, int tcpPort, String tlsHost, int tlsPort) {
        SimulatorClient client = new SimulatorClient(ambulanceId, host, tcpPort);
        // Receive encrypted assignments over TLS; the client sends DELIVERED over TCP.
        new SimulatorTlsClient(ambulanceId, tlsHost, tlsPort, client).start();
        try {
            client.run();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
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
