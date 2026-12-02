package com.rescuelink.security;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Login settings ({@code rescuelink.auth.*}). The JWT secret and demo passwords
 * come from environment variables (see backend/.env.example), never from source.
 */
@Component
@ConfigurationProperties(prefix = "rescuelink.auth")
public class AuthProperties {

    /**
     * HMAC secret for signing tokens, at least 32 characters. When blank a
     * random secret is generated at startup, so tokens stop working after a
     * restart (fine for local development).
     */
    private String jwtSecret = "";

    /** How long a login stays valid. */
    private Duration tokenTtl = Duration.ofHours(8);

    /** Password for the seeded {@code dispatcher} account. */
    private String demoDispatcherPassword = "";

    /**
     * When true, startup applies the demo passwords above to the demo accounts
     * that already exist (normally they are only used when creating them).
     * Use it once to rotate the passwords on the shared database.
     */
    private boolean resetDemoPasswords = false;

    /** Password for the seeded {@code amb01}..{@code amb03} operator accounts. */
    private String demoOperatorPassword = "";

    public boolean isResetDemoPasswords() { return resetDemoPasswords; }
    public void setResetDemoPasswords(boolean value) { this.resetDemoPasswords = value; }
    public String getJwtSecret() { return jwtSecret; }
    public void setJwtSecret(String jwtSecret) { this.jwtSecret = jwtSecret; }
    public Duration getTokenTtl() { return tokenTtl; }
    public void setTokenTtl(Duration tokenTtl) { this.tokenTtl = tokenTtl; }
    public String getDemoDispatcherPassword() { return demoDispatcherPassword; }
    public void setDemoDispatcherPassword(String value) { this.demoDispatcherPassword = value; }
    public String getDemoOperatorPassword() { return demoOperatorPassword; }
    public void setDemoOperatorPassword(String value) { this.demoOperatorPassword = value; }
}
