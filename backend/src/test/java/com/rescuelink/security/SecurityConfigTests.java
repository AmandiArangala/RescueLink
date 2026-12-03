package com.rescuelink.security;

import com.rescuelink.controller.AmbulanceController;
import com.rescuelink.controller.AuthController;
import com.rescuelink.controller.OperatorController;
import com.rescuelink.controller.SimulatorNetworkController;
import com.rescuelink.controller.SseTestController;
import com.rescuelink.network.SimulatorEndpointResolver;
import com.rescuelink.dto.OperatorDtos;
import com.rescuelink.entity.AppUser;
import com.rescuelink.entity.UserRole;
import com.rescuelink.repository.AppUserRepository;
import com.rescuelink.service.AmbulanceService;
import com.rescuelink.service.OperatorService;
import com.rescuelink.service.SseEventHub;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Runs real requests through the security filter chain: login, role rules,
 * operator-owns-ambulance rule, and that client-sent role headers are ignored.
 */
@WebMvcTest(controllers = {AuthController.class, AmbulanceController.class, OperatorController.class,
        SimulatorNetworkController.class, SseTestController.class})
@Import({SecurityConfig.class, JwtTokenService.class, AuthProperties.class})
class SecurityConfigTests {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JwtTokenService tokens;
    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private AppUserRepository users;
    @MockitoBean
    private AmbulanceService ambulanceService;
    @MockitoBean
    private OperatorService operatorService;
    @MockitoBean
    private SseEventHub sseEventHub;
    @MockitoBean
    private SimulatorEndpointResolver endpointResolver;

    private static final AppUser DISPATCHER =
            new AppUser("dispatcher", "unused", "Hospital Dispatcher", UserRole.DISPATCHER, null);
    private static final AppUser AMB02 =
            new AppUser("amb02", "unused", "Ambulance unit 2 operator", UserRole.OPERATOR, "AMB-02");

    private String bearer(AppUser user) {
        return "Bearer " + tokens.issue(user).token();
    }

    @Test
    void loginWithCorrectPasswordReturnsTokenAndRole() throws Exception {
        AppUser stored = new AppUser("amb02", passwordEncoder.encode("secret-pass"),
                "Ambulance unit 2 operator", UserRole.OPERATOR, "AMB-02");
        when(users.findByUsernameIgnoreCase("amb02")).thenReturn(Optional.of(stored));

        mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"amb02\",\"password\":\"secret-pass\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("OPERATOR"))
                .andExpect(jsonPath("$.ambulanceId").value("AMB-02"))
                .andExpect(jsonPath("$.token").isNotEmpty());
    }

    @Test
    void loginWithWrongPasswordOrUnknownUserIsRejected() throws Exception {
        AppUser stored = new AppUser("dispatcher", passwordEncoder.encode("right"),
                "Hospital Dispatcher", UserRole.DISPATCHER, null);
        when(users.findByUsernameIgnoreCase("dispatcher")).thenReturn(Optional.of(stored));
        when(users.findByUsernameIgnoreCase("nobody")).thenReturn(Optional.empty());

        mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"dispatcher\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("INVALID_CREDENTIALS"));
        mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"nobody\",\"password\":\"right\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void footerSseTestStreamIsPublic() throws Exception {
        mockMvc.perform(get("/events/test"))
                .andExpect(status().isOk());
    }

    @Test
    void dispatcherEndpointsNeedALogin() throws Exception {
        mockMvc.perform(get("/ambulances"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"));
    }

    @Test
    void spoofedRoleHeaderWithoutLoginIsRejected() throws Exception {
        mockMvc.perform(get("/ambulances").header("X-Role", "DISPATCHER"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void dispatcherTokenCanListAmbulances() throws Exception {
        when(ambulanceService.listAmbulances()).thenReturn(List.of());

        mockMvc.perform(get("/ambulances").header("Authorization", bearer(DISPATCHER)))
                .andExpect(status().isOk());
    }

    @Test
    void operatorTokenCannotUseDispatcherEndpoints() throws Exception {
        mockMvc.perform(get("/ambulances").header("Authorization", bearer(AMB02)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("FORBIDDEN_ROLE"));
    }

    @Test
    void simulatorEndpointsAreDispatcherOnly() throws Exception {
        when(endpointResolver.serverAddresses()).thenReturn(
                new SimulatorEndpointResolver.ServerAddresses("rescue-host", List.of("192.168.1.10"), 9001));
        when(endpointResolver.endpoints()).thenReturn(List.of());

        mockMvc.perform(get("/simulators/endpoints").header("Authorization", bearer(DISPATCHER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.server.hostName").value("rescue-host"))
                .andExpect(jsonPath("$.server.tcpPort").value(9001));
        mockMvc.perform(get("/simulators/endpoints").header("Authorization", bearer(AMB02)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/simulators/endpoints"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void operatorCanOnlyReachTheirOwnAmbulance() throws Exception {
        when(operatorService.current(eq("AMB-02"))).thenReturn(
                new OperatorDtos.CurrentResponse(null, null, null));

        mockMvc.perform(get("/operator/AMB-02/current").header("Authorization", bearer(AMB02)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/operator/AMB-01/current").header("Authorization", bearer(AMB02)))
                .andExpect(status().isForbidden());
    }

    @Test
    void operatorRoleHeaderIsTakenFromTheTokenNotTheClient() throws Exception {
        when(operatorService.current(any())).thenReturn(new OperatorDtos.CurrentResponse(null, null, null));

        // The client claims AMB-01 in the header, but the token says AMB-02.
        mockMvc.perform(get("/operator/AMB-02/current")
                        .header("Authorization", bearer(AMB02))
                        .header("X-Ambulance-Id", "AMB-01"))
                .andExpect(status().isOk());
    }

    /** A 60-second stream token for {@code user}, as POST /auth/stream-token issues it. */
    private String streamToken(AppUser user) {
        return tokens.issueStreamToken(tokens.decoder().decode(tokens.issue(user).token())).token();
    }

    @Test
    void eventStreamMustMatchTheSignedInRole() throws Exception {
        mockMvc.perform(get("/events").param("role", "DISPATCHER")
                        .param("access_token", streamToken(AMB02)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/events").param("role", "OPERATOR").param("ambulanceId", "AMB-01")
                        .param("access_token", streamToken(AMB02)))
                .andExpect(status().isForbidden());
    }

    @Test
    void signedInUserGetsAStreamToken() throws Exception {
        mockMvc.perform(post("/auth/stream-token").header("Authorization", bearer(AMB02)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());
        mockMvc.perform(post("/auth/stream-token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void loginTokenIsNeverAcceptedInAUrl() throws Exception {
        // The long-lived login token must not travel in URLs (they end up in logs).
        mockMvc.perform(get("/events").param("role", "OPERATOR").param("ambulanceId", "AMB-02")
                        .param("access_token", tokens.issue(AMB02).token()))
                .andExpect(status().isUnauthorized());
        // ...and a URL token is ignored on every other endpoint.
        mockMvc.perform(get("/ambulances").param("access_token", tokens.issue(DISPATCHER).token()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void streamTokenCannotCallTheApi() throws Exception {
        mockMvc.perform(get("/operator/AMB-02/current").header("Authorization", "Bearer " + streamToken(AMB02)))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/auth/stream-token").header("Authorization", "Bearer " + streamToken(AMB02)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tamperedTokenIsRejected() throws Exception {
        String token = tokens.issue(AMB02).token();
        String tampered = token.substring(0, token.length() - 2) + "xx";

        mockMvc.perform(get("/operator/AMB-02/current").header("Authorization", "Bearer " + tampered))
                .andExpect(status().isUnauthorized());
    }
}
