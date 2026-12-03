package com.rescuelink.tls;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Member 2 - configuration for the TLS assignment channel (port 9443).
 *
 * <p>Values come from {@code application.properties} / {@code .env}:
 * {@code rescuelink.tls.port}, {@code rescuelink.tls.keystore-path},
 * {@code rescuelink.tls.keystore-password}. The shared properties file sets the
 * keystore path/password to the {@code TLS_KEYSTORE_*} env vars which are empty
 * by default, so blank values fall back to the local development keystore
 * ({@code backend/certs/rescuelink-tls.p12}, password {@code changeit}).</p>
 *
 * <p>That keystore is <strong>not</strong> committed - keys stay out of version
 * control. Generate it once with {@code certs/generate-keystore.{sh,cmd}} (see
 * {@code certs/README.md}). If it is absent the server logs and disables secure
 * delivery instead of failing to boot.</p>
 */
@Component
public class TlsProperties {

    private static final String DEFAULT_KEYSTORE_PATH = "certs/rescuelink-tls.p12";
    private static final String DEFAULT_KEYSTORE_PASSWORD = "changeit";

    @Value("${rescuelink.tls.port:9443}")
    private int port;

    @Value("${rescuelink.tls.keystore-path:}")
    private String keystorePath;

    @Value("${rescuelink.tls.keystore-password:}")
    private String keystorePassword;

    public int getPort() {
        return port;
    }

    public String getKeystorePath() {
        return isBlank(keystorePath) ? DEFAULT_KEYSTORE_PATH : keystorePath;
    }

    public String getKeystorePassword() {
        return isBlank(keystorePassword) ? DEFAULT_KEYSTORE_PASSWORD : keystorePassword;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
