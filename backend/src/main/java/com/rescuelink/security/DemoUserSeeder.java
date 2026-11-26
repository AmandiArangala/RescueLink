package com.rescuelink.security;

import com.rescuelink.entity.AppUser;
import com.rescuelink.entity.UserRole;
import com.rescuelink.repository.AppUserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Creates the demo accounts on startup if they do not exist yet:
 * {@code dispatcher} and one operator per simulated ambulance
 * ({@code amb01} -> AMB-01, ...). Existing accounts are never overwritten,
 * so changing a demo password env var later does not reset a stored password.
 */
@Component
public class DemoUserSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoUserSeeder.class);

    private final AppUserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final AuthProperties properties;

    public DemoUserSeeder(AppUserRepository users, PasswordEncoder passwordEncoder, AuthProperties properties) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
    }

    @Override
    public void run(ApplicationArguments args) {
        String dispatcherPassword = properties.getDemoDispatcherPassword();
        String operatorPassword = properties.getDemoOperatorPassword();

        createIfMissing("dispatcher", dispatcherPassword, "Hospital Dispatcher", UserRole.DISPATCHER, null);
        for (int unit = 1; unit <= 3; unit++) {
            createIfMissing("amb0" + unit, operatorPassword, "Ambulance unit " + unit + " operator",
                    UserRole.OPERATOR, "AMB-0" + unit);
        }
    }

    private void createIfMissing(String username, String password, String displayName,
                                 UserRole role, String ambulanceId) {
        if (users.existsByUsernameIgnoreCase(username)) {
            return;
        }
        if (password == null || password.isBlank()) {
            log.warn("Demo account '{}' not created: no password configured", username);
            return;
        }
        users.save(new AppUser(username, passwordEncoder.encode(password), displayName, role, ambulanceId));
        log.info("Created demo {} account '{}'", role, username);
    }
}
