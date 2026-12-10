package com.intellihire;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.intellihire.entity.Candidate;
import com.intellihire.entity.Resume;
import com.intellihire.entity.Role;
import com.intellihire.entity.User;
import com.intellihire.repository.CandidateRepository;
import com.intellihire.repository.JobApplicationRepository;
import com.intellihire.repository.JobDescriptionRepository;
import com.intellihire.repository.PasswordResetTokenRepository;
import com.intellihire.repository.RecruiterRepository;
import com.intellihire.repository.ResumeRepository;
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
    private static final String RECRUITER_TWO_EMAIL = "sec.recruiter2@example.com";
    private static final String ADMIN_EMAIL = "sec.admin@example.com";
    private static final String TEST_CAND_PROFILE_EMAIL = "sec.candprofile@example.com";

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
    private RecruiterRepository recruiterRepository;

    @Autowired
    private JobDescriptionRepository jobDescriptionRepository;

    @Autowired
    private JobApplicationRepository jobApplicationRepository;

    @Autowired
    private CandidateRepository candidateRepository;

    @Autowired
    private ResumeRepository resumeRepository;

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
        for (String email : new String[]{CANDIDATE_EMAIL, RECRUITER_EMAIL, RECRUITER_TWO_EMAIL, ADMIN_EMAIL}) {
            recruiterRepository.findByUserEmailIgnoreCase(email).ifPresent(recruiter -> {
                jobApplicationRepository.findByJobDescriptionRecruiterUserEmailIgnoreCase(email)
                        .forEach(jobApplicationRepository::delete);
                jobDescriptionRepository.findAll().stream()
                        .filter(job -> job.getRecruiter() != null && job.getRecruiter().getId().equals(recruiter.getId()))
                        .forEach(jobDescriptionRepository::delete);
                recruiterRepository.delete(recruiter);
            });
            userRepository.findByEmailIgnoreCase(email).ifPresent(user -> {
                passwordResetTokenRepository.deleteAll(passwordResetTokenRepository.findByUserIdAndUsedFalse(user.getId()));
                passwordResetTokenRepository.findAll().stream()
                        .filter(token -> token.getUser().getId().equals(user.getId()))
                        .forEach(passwordResetTokenRepository::delete);
                userRepository.delete(user);
            });
        }
        candidateRepository.findByEmailIgnoreCase(TEST_CAND_PROFILE_EMAIL).ifPresent(candidate -> {
            jobApplicationRepository.findByCandidateId(candidate.getId()).forEach(jobApplicationRepository::delete);
            resumeRepository.findByCandidateId(candidate.getId()).forEach(resumeRepository::delete);
            candidateRepository.delete(candidate);
        });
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

    @Test
    void recruiterIsolation_enforcesOwnProfileJobsAndApplicationWorkflow() throws Exception {
        User rec1 = userRepository.save(new User("Recruiter One", RECRUITER_EMAIL, passwordEncoder.encode("Pass1234!"), Role.RECRUITER));
        User rec2 = userRepository.save(new User("Recruiter Two", RECRUITER_TWO_EMAIL, passwordEncoder.encode("Pass1234!"), Role.RECRUITER));
        User candUser = userRepository.save(new User("Candidate User", CANDIDATE_EMAIL, passwordEncoder.encode("Pass1234!"), Role.CANDIDATE));

        String rec1Token = jwtService.generateToken(rec1);
        String rec2Token = jwtService.generateToken(rec2);
        String candToken = jwtService.generateToken(candUser);

        // Candidate cannot access recruiter endpoints
        mockMvc.perform(get("/api/recruiters/profile/me").header("Authorization", "Bearer " + candToken))
                .andExpect(status().isForbidden());

        // Recruiter 1 creates & reads/updates their own profile
        MvcResult rec1ProfileResult = mockMvc.perform(post("/api/recruiters/profile")
                        .header("Authorization", "Bearer " + rec1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "companyName": "Acme Hiring",
                                  "companyWebsite": "https://acme.example.com",
                                  "companyDescription": "Cloud engineering firm",
                                  "industry": "Software",
                                  "companyLocation": "Pune",
                                  "recruiterDesignation": "Senior Recruiter",
                                  "contactInfo": "talent@acme.example.com"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.companyName").value("Acme Hiring"))
                .andReturn();
        long rec1ProfileId = objectMapper.readTree(rec1ProfileResult.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(post("/api/recruiters/profile")
                        .header("Authorization", "Bearer " + rec2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"companyName\":\"Beta Corp\"}"))
                .andExpect(status().isCreated());

        // Recruiter 2 cannot view Recruiter 1's profile by ID
        mockMvc.perform(get("/api/recruiters/" + rec1ProfileId).header("Authorization", "Bearer " + rec2Token))
                .andExpect(status().isForbidden());

        // Recruiter 1 posts a job; linked automatically to Recruiter 1
        MvcResult jobResult = mockMvc.perform(post("/api/jobs")
                        .header("Authorization", "Bearer " + rec1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "jobTitle": "Senior Java Engineer",
                                  "jobDescription": "Build IntelliHire microservices",
                                  "requiredSkills": "Java 21, Spring Boot, MySQL"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.companyName").value("Acme Hiring"))
                .andReturn();
        long job1Id = objectMapper.readTree(jobResult.getResponse().getContentAsString()).get("id").asLong();

        // Recruiter 2 cannot modify or delete Recruiter 1's job
        mockMvc.perform(put("/api/jobs/" + job1Id)
                        .header("Authorization", "Bearer " + rec2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jobTitle\":\"Hijacked\",\"jobDescription\":\"Hijacked\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/jobs/" + job1Id).header("Authorization", "Bearer " + rec2Token))
                .andExpect(status().isForbidden());

        // Candidate submits an application for Recruiter 1's job
        Candidate candProfile = candidateRepository.save(
                new Candidate("Cand Profile", TEST_CAND_PROFILE_EMAIL, null, "Pune", "2 yrs", "Java Dev", "B.Tech")
        );
        Resume resume = new Resume("Cand Profile", TEST_CAND_PROFILE_EMAIL, "cv.pdf", "sec-test-" + System.nanoTime() + ".pdf", "application/pdf", 512L);
        resume.setCandidate(candProfile);
        resume = resumeRepository.save(resume);

        MvcResult appResult = mockMvc.perform(post("/api/applications")
                        .header("Authorization", "Bearer " + candToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"candidateId\":%d,\"jobId\":%d,\"resumeId\":%d}".formatted(candProfile.getId(), job1Id, resume.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        long appId = objectMapper.readTree(appResult.getResponse().getContentAsString()).get("id").asLong();

        // Recruiter 1 sees their job and application paginated; Recruiter 2 sees 0 and gets 403 on Recruiter 1's app
        mockMvc.perform(get("/api/recruiters/profile/me/jobs").header("Authorization", "Bearer " + rec1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(job1Id));
        mockMvc.perform(get("/api/recruiters/profile/me/applications").header("Authorization", "Bearer " + rec1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(appId));

        mockMvc.perform(get("/api/recruiters/profile/me/applications").header("Authorization", "Bearer " + rec2Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(put("/api/applications/" + appId + "/status")
                        .header("Authorization", "Bearer " + rec2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"SHORTLISTED\"}"))
                .andExpect(status().isForbidden());

        // Recruiter 1 progresses status workflow and invalid backward/skip transition is rejected
        mockMvc.perform(put("/api/applications/" + appId + "/status")
                        .header("Authorization", "Bearer " + rec1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"SHORTLISTED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SHORTLISTED"));

        mockMvc.perform(put("/api/applications/" + appId + "/status")
                        .header("Authorization", "Bearer " + rec1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"INTERVIEW\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INTERVIEW"));

        mockMvc.perform(put("/api/applications/" + appId + "/status")
                        .header("Authorization", "Bearer " + rec1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"SELECTED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SELECTED"));

        mockMvc.perform(put("/api/applications/" + appId + "/status")
                        .header("Authorization", "Bearer " + rec1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"REJECTED\"}"))
                .andExpect(status().isBadRequest());
    }

    private String extractToken(MvcResult result) throws Exception {
        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        return root.get("accessToken").asText();
    }
}
