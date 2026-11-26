package com.rescuelink.udp;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Member 4 - configuration properties for UDP heartbeat monitoring on port 9002.
 * Binds to {@code rescuelink.udp.*} in {@code application.properties}.
 */
@Component
@ConfigurationProperties(prefix = "rescuelink.udp")
public class UdpProperties {

    private int port = 9002;
    private long heartbeatIntervalMs = 5000L;
    private long unreachableAfterMs = 15000L;
    private long monitorCheckIntervalMs = 1000L;
    private boolean enabled = true;

    public int getPort() {
        return port;
    }

    public void setPort(int port) {
        this.port = port;
    }

    public long getHeartbeatIntervalMs() {
        return heartbeatIntervalMs;
    }

    public void setHeartbeatIntervalMs(long heartbeatIntervalMs) {
        this.heartbeatIntervalMs = heartbeatIntervalMs;
    }

    public long getUnreachableAfterMs() {
        return unreachableAfterMs;
    }

    public void setUnreachableAfterMs(long unreachableAfterMs) {
        this.unreachableAfterMs = unreachableAfterMs;
    }

    public long getMonitorCheckIntervalMs() {
        return monitorCheckIntervalMs;
    }

    public void setMonitorCheckIntervalMs(long monitorCheckIntervalMs) {
        this.monitorCheckIntervalMs = monitorCheckIntervalMs;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }
}

