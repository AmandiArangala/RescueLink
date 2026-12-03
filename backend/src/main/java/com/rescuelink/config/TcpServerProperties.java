package com.rescuelink.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Configuration properties for the Java NIO TCP Server on port 9001.
 * Binds to "rescuelink.tcp.*" from application.properties.
 * Matches docs/api-contract.md (Section 7: Simulator networking).
 */
@Component
@ConfigurationProperties(prefix = "rescuelink.tcp")
public class TcpServerProperties {

    /**
     * Port number to bind the ServerSocketChannel to (default: 9001).
     */
    private int port = 9001;

    /**
     * Host address or network interface to bind to (default: 0.0.0.0).
     */
    private String host = "0.0.0.0";

    /**
     * Read buffer capacity in bytes for non-blocking channel socket reads.
     */
    private int bufferSize = 8192;

    /**
     * Maximum allowable payload length prefix in bytes to guard against OOM from corrupt frames.
     */
    private int maxFrameSize = 65536;

    /**
     * Whether the NIO TCP server should automatically start listening on application startup.
     */
    private boolean enabled = true;

    public int getPort() {
        return port;
    }

    public void setPort(int port) {
        this.port = port;
    }

    public String getHost() {
        return host;
    }

    public void setHost(String host) {
        this.host = host;
    }

    public int getBufferSize() {
        return bufferSize;
    }

    public void setBufferSize(int bufferSize) {
        this.bufferSize = bufferSize;
    }

    public int getMaxFrameSize() {
        return maxFrameSize;
    }

    public void setMaxFrameSize(int maxFrameSize) {
        this.maxFrameSize = maxFrameSize;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }
}
