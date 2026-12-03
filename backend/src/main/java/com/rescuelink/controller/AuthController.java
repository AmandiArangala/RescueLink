package com.rescuelink.controller;

import com.rescuelink.dto.ApiErrorResponse;
import com.rescuelink.dto.AuthDtos.LoginRequest;
import com.rescuelink.dto.AuthDtos.SessionResponse;
import com.rescuelink.entity.AppUser;
import com.rescuelink.repository.AppUserRepository;
import com.rescuelink.security.JwtTokenService;
import com.rescuelink.security.JwtTokenService.IssuedToken;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Optional;

/**
 * Dispatcher and operator sign-in. Login returns a signed JWT that the
 * frontend sends as {@code Authorization: Bearer <token>}. Signing out is
 * client-side (the token is discarded); tokens expire after the configured TTL.
 */
@RestController
@RequestMapping("/auth")
public class AuthController {

    private final AppUserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService tokens;
    /** Compared against when the username is unknown, so both failures take as long. */
    private final String dummyHash;

    public AuthController(AppUserRepository users, PasswordEncoder passwordEncoder, JwtTokenService tokens) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.tokens = tokens;
        this.dummyHash = passwordEncoder.encode("rescuelink-unknown-user");
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequest request) {
        Optional<AppUser> found = users.findByUsernameIgnoreCase(request.username().trim());
        boolean passwordOk = passwordEncoder.matches(
                request.password(), found.map(AppUser::getPasswordHash).orElse(dummyHash));
        if (found.isEmpty() || !passwordOk || !found.get().isEnabled()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(ApiErrorResponse.of(
                    "INVALID_CREDENTIALS", "Incorrect username or password"));
        }
        AppUser user = found.get();
        IssuedToken issued = tokens.issue(user);
        return ResponseEntity.ok(new SessionResponse(
                issued.token(), issued.expiresAt(), user.getUsername(), user.getDisplayName(),
                user.getRole().name(), user.getAmbulanceId()));
    }

    /** The signed-in user, read from the verified token. */
    @GetMapping("/me")
    public SessionResponse me(@AuthenticationPrincipal Jwt jwt) {
        return new SessionResponse(
                null, jwt.getExpiresAt(), jwt.getSubject(),
                jwt.getClaimAsString(JwtTokenService.CLAIM_NAME),
                jwt.getClaimAsString(JwtTokenService.CLAIM_ROLE),
                jwt.getClaimAsString(JwtTokenService.CLAIM_AMBULANCE_ID));
    }

    /**
     * A 60-second token for opening the live event stream ({@code GET /events?access_token=}),
     * so the long-lived login token never has to appear in a URL.
     */
    @PostMapping("/stream-token")
    public StreamTokenResponse streamToken(@AuthenticationPrincipal Jwt jwt) {
        IssuedToken issued = tokens.issueStreamToken(jwt);
        return new StreamTokenResponse(issued.token(), issued.expiresAt());
    }

    public record StreamTokenResponse(String token, java.time.Instant expiresAt) {
    }
}
