package com.intellihire;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.intellihire.entity.Role;
import com.intellihire.entity.User;
import com.intellihire.repository.PasswordResetTokenRepository;
import com.intellihire.repository.RevokedTokenRepository;
import com.intellihire.repository.UserRepository;
import com.intellihire.service.JwtService;
import com.intellihire.service.PasswordResetNotifier;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
class SecurityIntegrationTest {

    private static final String RUNTIME_JWT_SECRET = generateEphemeralSecret();
    private static final String CANDIDATE_EMAIL = "sec.candidate@example.com";
    private static final String RECRUITER_EMAIL = "sec.recruiter@example.com";
    private static final String ADMIN_EMAIL = "sec.admin@example.com";

    @DynamicPropertySource
    static void configureJwtSecret(DynamicPropertyRegistry registry) {
        registry.add("intellihire.security.jwt.secret", () -> RUNTIME_JWT_SECRET);
        registry.add("intellihire.security.jwt.expiration-ms", () -> "3600000");
    }

    private static String generateEphemeralSecret() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return Base64.getEncoder().encodeToString(bytes);
    }

    @TestConfiguration
    static class TestNotifierConfig {
        @Bean
        @Primary
        RecordingPasswordResetNotifier recordingPasswordResetNotifier() {
            return new RecordingPasswordResetNotifier();
        }
    }

    static class RecordingPasswordResetNotifier implements PasswordResetNotifier {
        private final Map<String, String> capturedTokens = new ConcurrentHashMap<>();

        @Override
        public void sendResetToken(String email, String rawToken, LocalDateTime expiresAt) {
            capturedTokens.put(email, rawToken);
        }

        String getLastToken(String email) {
            return capturedTokens.get(email);
        }

        void clear() {
            capturedTokens.clear();
        }
    }

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordResetTokenRepository passwordResetTokenRepository;

    @Autowired
    private RevokedTokenRepository revokedTokenRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private RecordingPasswordResetNotifier resetNotifier;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
        cleanupTestUsers();
    }

    @AfterEach
    void tearDown() {
        cleanupTestUsers();
        resetNotifier.clear();
    }

    private void cleanupTestUsers() {
        for (String email : new String[]{CANDIDATE_EMAIL, RECRUITER_EMAIL, ADMIN_EMAIL}) {
            userRepository.findByEmailIgnoreCase(email).ifPresent(user -> {
                passwordResetTokenRepository.deleteAll(passwordResetTokenRepository.findByUserIdAndUsedFalse(user.getId()));
                passwordResetTokenRepository.findAll().stream()
                        .filter(token -> token.getUser().getId().equals(user.getId()))
                        .forEach(passwordResetTokenRepository::delete);
                userRepository.delete(user);
            });
        }
        revokedTokenRepository.deleteAll();
    }

    @Test
    void fullAuthFlow_registerLoginMeLogoutAndPasswordReset() throws Exception {
        // 1. Register candidate
        MvcResult registerResult = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Security Candidate",
                                  "email": "%s",
                                  "password": "Password123!"
                                }
                                """.formatted(CANDIDATE_EMAIL)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.user.role").value("CANDIDATE"))
                .andExpect(jsonPath("$.user.password").doesNotExist())
                .andReturn();

        String token = extractToken(registerResult);

        // 2. Duplicate email registration rejected
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Duplicate Candidate",
                                  "email": "%s",
                                  "password": "Password123!"
                                }
                                """.formatted(CANDIDATE_EMAIL)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("An account with email '" + CANDIDATE_EMAIL + "' already exists"));

        // 3. /api/auth/me works with valid Bearer token
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(CANDIDATE_EMAIL));

        // 4. Wrong password rejected with 401
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "%s",
                                  "password": "WrongPassword!"
                                }
                                """.formatted(CANDIDATE_EMAIL)))
                .andExpect(status().isUnauthorized());

        // 5. Logout revokes JWT; reusing revoked token returns 401
        mockMvc.perform(post("/api/auth/logout").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("JWT token has been revoked"));

        // 6. Forgot password -> Reset password -> Login with new password
        mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\"}".formatted(CANDIDATE_EMAIL)))
                .andExpect(status().isOk());

        String rawResetToken = resetNotifier.getLastToken(CANDIDATE_EMAIL);
        assertThat(rawResetToken).isNotBlank();

        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"%s\",\"newPassword\":\"UpdatedPass999!\"}".formatted(rawResetToken)))
                .andExpect(status().isOk());

        // Single-use token reuse fails
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"%s\",\"newPassword\":\"AnotherPass999!\"}".formatted(rawResetToken)))
                .andExpect(status().isBadRequest());

        // Login with new password succeeds
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"UpdatedPass999!\"}".formatted(CANDIDATE_EMAIL)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());
    }

    @Test
    void roleBasedAuthorization_andTokenRejectionAcrossProtectedApis() throws Exception {
        User candidate = userRepository.save(new User("Cand", CANDIDATE_EMAIL, passwordEncoder.encode("Pass1234!"), Role.CANDIDATE));
        User recruiter = userRepository.save(new User("Rec", RECRUITER_EMAIL, passwordEncoder.encode("Pass1234!"), Role.RECRUITER));
        User admin = userRepository.save(new User("Adm", ADMIN_EMAIL, passwordEncoder.encode("Pass1234!"), Role.ADMIN));

        String candidateToken = jwtService.generateToken(candidate);
        String recruiterToken = jwtService.generateToken(recruiter);
        String adminToken = jwtService.generateToken(admin);
        String expiredToken = new JwtService(RUNTIME_JWT_SECRET, -1_000L).generateToken(candidate);

        // Unauthenticated and expired/invalid tokens -> 401
        mockMvc.perform(get("/api/jobs")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/jobs").header("Authorization", "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("JWT token has expired"));
        mockMvc.perform(get("/api/jobs").header("Authorization", "Bearer invalid.token.value"))
                .andExpect(status().isUnauthorized());

        // CANDIDATE: can read jobs (existing module), forbidden from matching & candidate search & deleting
        mockMvc.perform(get("/api/jobs").header("Authorization", "Bearer " + candidateToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/candidates").header("Authorization", "Bearer " + candidateToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/matching/resume/999/job/999").header("Authorization", "Bearer " + candidateToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/jobs/999").header("Authorization", "Bearer " + candidateToken))
                .andExpect(status().isForbidden());

        // RECRUITER: can browse candidates & run matching, forbidden from ADMIN-only delete
        mockMvc.perform(get("/api/candidates").header("Authorization", "Bearer " + recruiterToken))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/matching/resume/999/job/999").header("Authorization", "Bearer " + recruiterToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/candidates/999").header("Authorization", "Bearer " + recruiterToken))
                .andExpect(status().isForbidden());

        // ADMIN: authorized for admin delete endpoints (404 when ID does not exist proves security passed)
        mockMvc.perform(delete("/api/candidates/999").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound());
    }

    private String extractToken(MvcResult result) throws Exception {
        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        return root.get("accessToken").asText();
    }
}
