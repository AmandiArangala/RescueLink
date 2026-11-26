package com.rescuelink.controller;

import com.rescuelink.network.SimulatorEndpoint;
import com.rescuelink.network.SimulatorEndpointResolver;
import com.rescuelink.network.SimulatorEndpointResolver.ServerAddresses;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Member 5 - simulator network endpoints resolved with InetAddress.
 * Dispatcher only (see SecurityConfig).
 */
@RestController
@RequestMapping("/simulators")
public class SimulatorNetworkController {

    private final SimulatorEndpointResolver resolver;

    public SimulatorNetworkController(SimulatorEndpointResolver resolver) {
        this.resolver = resolver;
    }

    /** Where each simulator connected from, plus where this server can be reached. */
    @GetMapping("/endpoints")
    public NetworkOverview endpoints() {
        return new NetworkOverview(resolver.serverAddresses(), resolver.endpoints());
    }

    public record NetworkOverview(ServerAddresses server, List<SimulatorEndpoint> simulators) {
    }
}
