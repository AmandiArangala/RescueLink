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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Creates the demo accounts on startup if they do not exist yet:
 * {@code dispatcher} and one operator per simulated ambulance
 * ({@code amb01} -> AMB-01, ...).
 *
 * <p>Existing accounts are normally left alone, so changing a demo password
 * env var later does not change a stored password. To rotate them on the
 * shared database, start once with {@code RESET_DEMO_PASSWORDS=true}: the
 * configured passwords are then applied to the existing accounts.</p>
 *
 * <p>Every startup warns while any demo account still accepts its public
 * default password (the ones in the README and on the login page).</p>
 */
@Component
public class DemoUserSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoUserSeeder.class);

    /** Published defaults: anyone who read the README or the login page knows them. */
    static final Map<UserRole, String> PUBLIC_DEFAULTS = Map.of(
            UserRole.DISPATCHER, "dispatcher123",
            UserRole.OPERATOR, "operator123");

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
        List<String> stillDefault = new ArrayList<>();

        ensure("dispatcher", dispatcherPassword, "Hospital Dispatcher", UserRole.DISPATCHER, null, stillDefault);
        for (int unit = 1; unit <= 3; unit++) {
            ensure("amb0" + unit, operatorPassword, "Ambulance unit " + unit + " operator",
                    UserRole.OPERATOR, "AMB-0" + unit, stillDefault);
        }

        if (!stillDefault.isEmpty()) {
            log.warn("Demo account(s) {} still use the public default password. Fine for local "
                            + "development; before a real demo set DEMO_DISPATCHER_PASSWORD / "
                            + "DEMO_OPERATOR_PASSWORD and start once with RESET_DEMO_PASSWORDS=true.",
                    stillDefault);
        }
    }

    private void ensure(String username, String password, String displayName,
                        UserRole role, String ambulanceId, List<String> stillDefault) {
        boolean configured = password != null && !password.isBlank();
        Optional<AppUser> existing = users.findByUsernameIgnoreCase(username);

        if (existing.isEmpty()) {
            if (!configured) {
                log.warn("Demo account '{}' not created: no password configured", username);
                return;
            }
            users.save(new AppUser(username, passwordEncoder.encode(password), displayName, role, ambulanceId));
            log.info("Created demo {} account '{}'", role, username);
            if (password.equals(PUBLIC_DEFAULTS.get(role))) {
                stillDefault.add(username);
            }
            return;
        }

        AppUser user = existing.get();
        if (properties.isResetDemoPasswords() && configured
                && !passwordEncoder.matches(password, user.getPasswordHash())) {
            user.setPasswordHash(passwordEncoder.encode(password));
            users.save(user);
            log.info("Demo account '{}': password reset from configuration", username);
        }
        if (passwordEncoder.matches(PUBLIC_DEFAULTS.get(role), user.getPasswordHash())) {
            stillDefault.add(username);
        }
    }
}
