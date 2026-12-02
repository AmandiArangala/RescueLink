package com.rescuelink.security;

import com.rescuelink.entity.AppUser;
import com.rescuelink.entity.UserRole;
import com.rescuelink.repository.AppUserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.NoOpPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DemoUserSeederTests {

    @SuppressWarnings("deprecation")
    private final PasswordEncoder encoder = NoOpPasswordEncoder.getInstance();
    private final Map<String, AppUser> stored = new HashMap<>();
    private final AppUserRepository users = mock(AppUserRepository.class);

    DemoUserSeederTests() {
        when(users.findByUsernameIgnoreCase(anyString()))
                .thenAnswer(call -> Optional.ofNullable(stored.get(call.<String>getArgument(0))));
        when(users.save(any(AppUser.class))).thenAnswer(call -> {
            AppUser user = call.getArgument(0);
            stored.put(user.getUsername(), user);
            return user;
        });
    }

    private void seed(String dispatcherPassword, String operatorPassword, boolean reset) {
        AuthProperties properties = new AuthProperties();
        properties.setDemoDispatcherPassword(dispatcherPassword);
        properties.setDemoOperatorPassword(operatorPassword);
        properties.setResetDemoPasswords(reset);
        new DemoUserSeeder(users, encoder, properties).run(null);
    }

    @Test
    void createsMissingAccounts() {
        seed("d-pass", "o-pass", false);
        assertEquals(4, stored.size());
        assertEquals("d-pass", stored.get("dispatcher").getPasswordHash());
        assertEquals("AMB-02", stored.get("amb02").getAmbulanceId());
    }

    @Test
    void keepsExistingPasswordsUnlessAskedToReset() {
        stored.put("dispatcher", new AppUser("dispatcher", "dispatcher123", "Hospital Dispatcher",
                UserRole.DISPATCHER, null));

        seed("new-secret", "o-pass", false);
        assertEquals("dispatcher123", stored.get("dispatcher").getPasswordHash());

        seed("new-secret", "o-pass", true);
        assertEquals("new-secret", stored.get("dispatcher").getPasswordHash());
    }
}
