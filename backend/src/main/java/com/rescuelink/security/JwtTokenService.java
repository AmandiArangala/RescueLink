package com.rescuelink.security;

import com.rescuelink.entity.AppUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;

/**
 * Issues and verifies the HS256-signed JWTs handed out at login. The token
 * carries the user's role and, for operators, the ambulance they drive.
 */
@Service
public class JwtTokenService {

    public static final String ISSUER = "rescuelink";
    public static final String CLAIM_ROLE = "role";
    public static final String CLAIM_AMBULANCE_ID = "ambulanceId";
    public static final String CLAIM_NAME = "name";
    /** Marks a token's purpose; only stream tokens carry it. */
    public static final String CLAIM_TOKEN_USE = "use";
    public static final String TOKEN_USE_STREAM = "stream";
    private static final Duration STREAM_TOKEN_TTL = Duration.ofSeconds(60);

    private static final Logger log = LoggerFactory.getLogger(JwtTokenService.class);
    private static final int MIN_SECRET_BYTES = 32;

    private final AuthProperties properties;
    private final JwtEncoder encoder;
    private final JwtDecoder decoder;

    public JwtTokenService(AuthProperties properties) {
        this.properties = properties;
        SecretKey key = signingKey(properties.getJwtSecret());
        this.encoder = NimbusJwtEncoder.withSecretKey(key).build();
        this.decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
    }

    /** A signed token for {@code user}, valid for {@code rescuelink.auth.token-ttl}. */
    public IssuedToken issue(AppUser user) {
        Instant now = Instant.now();
        Instant expiresAt = now.plus(properties.getTokenTtl());
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .subject(user.getUsername())
                .issuedAt(now)
                .expiresAt(expiresAt)
                .claim(CLAIM_ROLE, user.getRole().name())
                .claim(CLAIM_NAME, user.getDisplayName());
        if (user.getAmbulanceId() != null) {
            claims.claim(CLAIM_AMBULANCE_ID, user.getAmbulanceId());
        }
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = encoder.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();
        return new IssuedToken(token, expiresAt);
    }

    /**
     * A short-lived token that only opens the live event stream. EventSource
     * cannot send headers, so this token travels in the URL, where it may end
     * up in server or proxy logs: it expires within a minute and the security
     * filter accepts it on {@code GET /events} only, never as an API login.
     */
    public IssuedToken issueStreamToken(Jwt session) {
        Instant now = Instant.now();
        Instant expiresAt = now.plus(STREAM_TOKEN_TTL);
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .subject(session.getSubject())
                .issuedAt(now)
                .expiresAt(expiresAt)
                .claim(CLAIM_TOKEN_USE, TOKEN_USE_STREAM)
                .claim(CLAIM_ROLE, session.getClaimAsString(CLAIM_ROLE));
        String ambulanceId = session.getClaimAsString(CLAIM_AMBULANCE_ID);
        if (ambulanceId != null) {
            claims.claim(CLAIM_AMBULANCE_ID, ambulanceId);
        }
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = encoder.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();
        return new IssuedToken(token, expiresAt);
    }

    /** True for a token from {@link #issueStreamToken}. */
    public static boolean isStreamToken(Jwt jwt) {
        return TOKEN_USE_STREAM.equals(jwt.getClaimAsString(CLAIM_TOKEN_USE));
    }

    public JwtDecoder decoder() {
        return decoder;
    }

    private static SecretKey signingKey(String configured) {
        byte[] bytes;
        if (configured == null || configured.isBlank()) {
            bytes = new byte[MIN_SECRET_BYTES];
            new SecureRandom().nextBytes(bytes);
            log.warn("JWT_SECRET is not set; using a random signing key. "
                    + "Logins will not survive a backend restart.");
        } else {
            bytes = configured.getBytes(StandardCharsets.UTF_8);
            if (bytes.length < MIN_SECRET_BYTES) {
                throw new IllegalStateException(
                        "JWT_SECRET must be at least " + MIN_SECRET_BYTES + " characters long");
            }
        }
        return new SecretKeySpec(bytes, "HmacSHA256");
    }

    public record IssuedToken(String token, Instant expiresAt) {
    }
}
