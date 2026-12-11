package com.intellihire;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.intellihire.entity.ApplicationStatus;
import com.intellihire.entity.AssistantConversationMessage;
import com.intellihire.entity.AuditAction;
import com.intellihire.entity.AuditLog;
import com.intellihire.entity.Candidate;
import com.intellihire.entity.DocumentEmbedding;
import com.intellihire.entity.EmailOtpToken;
import com.intellihire.entity.EmbeddingSourceType;
import com.intellihire.entity.InterviewGenerationSource;
import com.intellihire.entity.InterviewQuestion;
import com.intellihire.entity.InterviewQuestionSet;
import com.intellihire.entity.JobApplication;
import com.intellihire.entity.JobDescription;
import com.intellihire.entity.QuestionCategory;
import com.intellihire.entity.QuestionDifficulty;
import com.intellihire.entity.Resume;
import com.intellihire.entity.Role;
import com.intellihire.entity.User;
import com.intellihire.repository.AssistantConversationMessageRepository;
import com.intellihire.repository.AuditLogRepository;
import com.intellihire.repository.CandidateRepository;
import com.intellihire.repository.DocumentEmbeddingRepository;
import com.intellihire.repository.EmailOtpTokenRepository;
import com.intellihire.repository.InterviewQuestionSetRepository;
import com.intellihire.repository.JobApplicationRepository;
import com.intellihire.repository.JobDescriptionRepository;
import com.intellihire.repository.PasswordResetTokenRepository;
import com.intellihire.repository.RecruiterRepository;
import com.intellihire.repository.ResumeRepository;
import com.intellihire.repository.RevokedTokenRepository;
import com.intellihire.repository.UserRepository;
import com.intellihire.service.EmailOtpNotifier;
import com.intellihire.service.EmailService;
import com.intellihire.service.JwtService;
import com.intellihire.service.PasswordResetNotifier;
import com.intellihire.service.VectorSimilarityService;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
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
        registry.add("intellihire.mail.enabled", () -> "false");
        registry.add("spring.mail.username", () -> "");
        registry.add("spring.mail.password", () -> "");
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

        @Bean
        @Primary
        RecordingEmailOtpNotifier recordingEmailOtpNotifier() {
            return new RecordingEmailOtpNotifier();
        }
    }

    static class RecordingEmailOtpNotifier implements EmailOtpNotifier {
        private final Map<String, String> capturedOtps = new ConcurrentHashMap<>();

        @Override
        public void sendOtp(String email, String fullName, String rawOtp, LocalDateTime expiresAt, long expirationMinutes) {
            capturedOtps.put(email, rawOtp);
        }

        String getLastOtp(String email) {
            return capturedOtps.get(email);
        }

        void clear() {
            capturedOtps.clear();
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
    private EmailOtpTokenRepository emailOtpTokenRepository;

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

    @Autowired
    private RecordingEmailOtpNotifier otpNotifier;

    @Autowired
    private EmailService emailService;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private InterviewQuestionSetRepository interviewQuestionSetRepository;

    @Autowired
    private DocumentEmbeddingRepository documentEmbeddingRepository;

    @Autowired
    private VectorSimilarityService vectorSimilarityService;

    @Autowired
    private AssistantConversationMessageRepository assistantConversationMessageRepository;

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
        otpNotifier.clear();
    }

    private void cleanupTestUsers() {
        for (String email : new String[]{CANDIDATE_EMAIL, TEST_CAND_PROFILE_EMAIL, RECRUITER_EMAIL, RECRUITER_TWO_EMAIL, ADMIN_EMAIL}) {
            userRepository.findByEmailIgnoreCase(email).ifPresent(user ->
                    interviewQuestionSetRepository.deleteAll(interviewQuestionSetRepository.findByUserId(user.getId()))
            );
            candidateRepository.findByEmailIgnoreCase(email).ifPresent(candidate -> {
                jobApplicationRepository.findByCandidateId(candidate.getId()).forEach(jobApplicationRepository::delete);
                resumeRepository.findByCandidateId(candidate.getId()).forEach(resume -> {
                    documentEmbeddingRepository.deleteAll(
                            documentEmbeddingRepository.findBySourceTypeAndSourceIdOrderByChunkIndexAsc(
                                    EmbeddingSourceType.RESUME, resume.getId()
                            )
                    );
                    interviewQuestionSetRepository.deleteAll(interviewQuestionSetRepository.findByResumeId(resume.getId()));
                    resumeRepository.delete(resume);
                });
                candidateRepository.delete(candidate);
            });
            recruiterRepository.findByUserEmailIgnoreCase(email).ifPresent(recruiter -> {
                jobApplicationRepository.findByJobDescriptionRecruiterUserEmailIgnoreCase(email)
                        .forEach(jobApplicationRepository::delete);
                jobDescriptionRepository.findAll().stream()
                        .filter(job -> job.getRecruiter() != null && job.getRecruiter().getId().equals(recruiter.getId()))
                        .forEach(job -> {
                            documentEmbeddingRepository.deleteAll(
                                    documentEmbeddingRepository.findBySourceTypeAndSourceIdOrderByChunkIndexAsc(
                                            EmbeddingSourceType.JOB, job.getId()
                                    )
                            );
                            interviewQuestionSetRepository.deleteAll(interviewQuestionSetRepository.findByJobDescriptionId(job.getId()));
                            jobDescriptionRepository.delete(job);
                        });
                recruiterRepository.delete(recruiter);
            });
            userRepository.findByEmailIgnoreCase(email).ifPresent(user -> {
                assistantConversationMessageRepository.deleteAll(
                        assistantConversationMessageRepository.findByUserId(user.getId())
                );
                passwordResetTokenRepository.deleteAll(passwordResetTokenRepository.findByUserIdAndUsedFalse(user.getId()));
                passwordResetTokenRepository.findAll().stream()
                        .filter(token -> token.getUser().getId().equals(user.getId()))
                        .forEach(passwordResetTokenRepository::delete);
                emailOtpTokenRepository.findAll().stream()
                        .filter(token -> token.getUser().getId().equals(user.getId()))
                        .forEach(emailOtpTokenRepository::delete);
                userRepository.delete(user);
            });
        }
        revokedTokenRepository.deleteAll();
        auditLogRepository.findAll().stream()
                .filter(log -> log.getUserEmail() != null && (
                        CANDIDATE_EMAIL.equalsIgnoreCase(log.getUserEmail())
                                || TEST_CAND_PROFILE_EMAIL.equalsIgnoreCase(log.getUserEmail())
                                || RECRUITER_EMAIL.equalsIgnoreCase(log.getUserEmail())
                                || RECRUITER_TWO_EMAIL.equalsIgnoreCase(log.getUserEmail())
                                || ADMIN_EMAIL.equalsIgnoreCase(log.getUserEmail())
                ))
                .forEach(auditLogRepository::delete);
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

        // Unverified candidate cannot log in until OTP email verification completes
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"UpdatedPass999!\"}".formatted(CANDIDATE_EMAIL)))
                .andExpect(status().isForbidden());

        String registrationOtp = otpNotifier.getLastOtp(CANDIDATE_EMAIL);
        assertThat(registrationOtp).matches("^\\d{6}$");
        mockMvc.perform(post("/api/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"otp\":\"%s\"}".formatted(CANDIDATE_EMAIL, registrationOtp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Email verified successfully"));

        // Login with new password succeeds after OTP verification
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"UpdatedPass999!\"}".formatted(CANDIDATE_EMAIL)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.user.emailVerified").value(true));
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

        // Candidate submits an application for Recruiter 1's job using their own linked Candidate profile
        Candidate candProfile = new Candidate("Candidate User", CANDIDATE_EMAIL, null, "Pune", "2 yrs", "Java Dev", "B.Tech");
        candProfile.setUser(candUser);
        candProfile = candidateRepository.save(candProfile);
        Resume resume = new Resume("Candidate User", CANDIDATE_EMAIL, "cv.pdf", "sec-test-" + System.nanoTime() + ".pdf", "application/pdf", 512L);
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

    @Test
    void candidateDashboardAndProfileIsolation_enforcesCandidateRoleAndOwnData() throws Exception {
        User cand1User = userRepository.save(new User("Cand One", CANDIDATE_EMAIL, passwordEncoder.encode("Pass1234!"), Role.CANDIDATE));
        User cand2User = userRepository.save(new User("Cand Two", TEST_CAND_PROFILE_EMAIL, passwordEncoder.encode("Pass1234!"), Role.CANDIDATE));
        User recUser = userRepository.save(new User("Rec One", RECRUITER_EMAIL, passwordEncoder.encode("Pass1234!"), Role.RECRUITER));

        String cand1Token = jwtService.generateToken(cand1User);
        String cand2Token = jwtService.generateToken(cand2User);
        String recToken = jwtService.generateToken(recUser);

        // Recruiter cannot access candidate-only profile or dashboard endpoints
        mockMvc.perform(get("/api/candidates/profile/me").header("Authorization", "Bearer " + recToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/candidates/dashboard").header("Authorization", "Bearer " + recToken))
                .andExpect(status().isForbidden());

        // Candidate 1 creates, views, and updates their profile
        MvcResult profileRes = mockMvc.perform(post("/api/candidates/profile")
                        .header("Authorization", "Bearer " + cand1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "phone": "+91 9876543210",
                                  "location": "Pune",
                                  "experience": "1 year",
                                  "currentDesignation": "Java Developer",
                                  "education": "B.Tech CSE"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fullName").value("Cand One"))
                .andExpect(jsonPath("$.email").value(CANDIDATE_EMAIL))
                .andReturn();
        long cand1ProfileId = objectMapper.readTree(profileRes.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(put("/api/candidates/profile/me")
                        .header("Authorization", "Bearer " + cand1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"location\":\"Bengaluru\",\"experience\":\"2 years\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.location").value("Bengaluru"));

        // Candidate 2 creates their own profile and cannot view Candidate 1's profile or applications
        mockMvc.perform(post("/api/candidates/profile")
                        .header("Authorization", "Bearer " + cand2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"location\":\"Delhi\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/candidates/" + cand1ProfileId).header("Authorization", "Bearer " + cand2Token))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/applications/candidate/" + cand1ProfileId).header("Authorization", "Bearer " + cand2Token))
                .andExpect(status().isForbidden());

        // Recruiter posts job, Candidate 1 uploads/links resume and submits application
        mockMvc.perform(post("/api/recruiters/profile")
                        .header("Authorization", "Bearer " + recToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"companyName\":\"Acme Corp\"}"))
                .andExpect(status().isCreated());

        MvcResult jobRes = mockMvc.perform(post("/api/jobs")
                        .header("Authorization", "Bearer " + recToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jobTitle\":\"Java Engineer\",\"jobDescription\":\"Spring Boot APIs\",\"requiredSkills\":\"Java\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        long jobId = objectMapper.readTree(jobRes.getResponse().getContentAsString()).get("id").asLong();

        Candidate cand1Entity = candidateRepository.findById(cand1ProfileId).orElseThrow();
        Resume resume = new Resume("Cand One", CANDIDATE_EMAIL, "cand1_cv.pdf", "cand1-" + System.nanoTime() + ".pdf", "application/pdf", 512L);
        resume.setCandidate(cand1Entity);
        resume = resumeRepository.save(resume);

        mockMvc.perform(post("/api/applications")
                        .header("Authorization", "Bearer " + cand1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"candidateId\":%d,\"jobId\":%d,\"resumeId\":%d}".formatted(cand1ProfileId, jobId, resume.getId())))
                .andExpect(status().isCreated());

        // Candidate 1 dashboard shows stats, recent applications, and uploaded resumes; Candidate 2 dashboard stays isolated
        mockMvc.perform(get("/api/candidates/dashboard").header("Authorization", "Bearer " + cand1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profile.location").value("Bengaluru"))
                .andExpect(jsonPath("$.applicationStats.totalApplications").value(1))
                .andExpect(jsonPath("$.applicationStats.appliedCount").value(1))
                .andExpect(jsonPath("$.recentApplications[0].jobTitle").value("Java Engineer"))
                .andExpect(jsonPath("$.uploadedResumes[0].originalFileName").value("cand1_cv.pdf"));

        mockMvc.perform(get("/api/candidates/dashboard/applications")
                        .header("Authorization", "Bearer " + cand1Token)
                        .param("status", "APPLIED")
                        .param("page", "0")
                        .param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        mockMvc.perform(get("/api/candidates/dashboard/resumes").header("Authorization", "Bearer " + cand1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        mockMvc.perform(get("/api/candidates/dashboard/application-stats").header("Authorization", "Bearer " + cand1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalApplications").value(1))
                .andExpect(jsonPath("$.appliedCount").value(1));

        mockMvc.perform(get("/api/candidates/dashboard").header("Authorization", "Bearer " + cand2Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.applicationStats.totalApplications").value(0))
                .andExpect(jsonPath("$.uploadedResumes").isEmpty());
    }

    @Test
    void recruiterDashboardAndJobLifecycleIsolation_enforcesOwnershipStatsAndCompatibility() throws Exception {
        User rec1User = userRepository.save(new User("Rec One", RECRUITER_EMAIL, passwordEncoder.encode("Pass1234!"), Role.RECRUITER));
        User rec2User = userRepository.save(new User("Rec Two", RECRUITER_TWO_EMAIL, passwordEncoder.encode("Pass1234!"), Role.RECRUITER));
        User candUser = userRepository.save(new User("Cand User", CANDIDATE_EMAIL, passwordEncoder.encode("Pass1234!"), Role.CANDIDATE));
        User adminUser = userRepository.save(new User("Admin User", ADMIN_EMAIL, passwordEncoder.encode("Pass1234!"), Role.ADMIN));

        String rec1Token = jwtService.generateToken(rec1User);
        String rec2Token = jwtService.generateToken(rec2User);
        String candToken = jwtService.generateToken(candUser);
        String adminToken = jwtService.generateToken(adminUser);

        // Unauthenticated, CANDIDATE, and ADMIN callers cannot access recruiter-only dashboard/job/application endpoints
        mockMvc.perform(get("/api/recruiters/dashboard")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/recruiters/dashboard").header("Authorization", "Bearer " + candToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/recruiters/dashboard").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());

        // Recruiters create their profiles
        mockMvc.perform(post("/api/recruiters/profile")
                        .header("Authorization", "Bearer " + rec1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"companyName\":\"Acme Hiring\",\"companyLocation\":\"Pune\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/recruiters/profile")
                        .header("Authorization", "Bearer " + rec2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"companyName\":\"Beta Corp\"}"))
                .andExpect(status().isCreated());

        // Recruiter 1 posts two jobs via /api/recruiters/jobs; body cannot spoof recruiter
        MvcResult job1Res = mockMvc.perform(post("/api/recruiters/jobs")
                        .header("Authorization", "Bearer " + rec1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "jobTitle": "Senior Java Developer",
                                  "jobDescription": "Build Spring Boot microservices",
                                  "requiredSkills": "Java, Spring Boot",
                                  "location": "Pune"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.companyName").value("Acme Hiring"))
                .andExpect(jsonPath("$.active").value(true))
                .andReturn();
        long job1Id = objectMapper.readTree(job1Res.getResponse().getContentAsString()).get("id").asLong();

        MvcResult job2Res = mockMvc.perform(post("/api/recruiters/jobs")
                        .header("Authorization", "Bearer " + rec1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "jobTitle": "Frontend React Developer",
                                  "jobDescription": "Build React dashboard",
                                  "requiredSkills": "React, TypeScript",
                                  "location": "Remote"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        long job2Id = objectMapper.readTree(job2Res.getResponse().getContentAsString()).get("id").asLong();

        // Deactivate Job 2 and verify search & active filtering
        mockMvc.perform(patch("/api/recruiters/jobs/" + job2Id + "/status")
                        .header("Authorization", "Bearer " + rec1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        mockMvc.perform(get("/api/recruiters/dashboard/jobs")
                        .header("Authorization", "Bearer " + rec1Token)
                        .param("keyword", "Java")
                        .param("active", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(job1Id));

        mockMvc.perform(get("/api/recruiters/dashboard/jobs")
                        .header("Authorization", "Bearer " + rec1Token)
                        .param("active", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(job2Id));

        // Recruiter 2 cannot view, update, toggle status, or delete Recruiter 1's job
        mockMvc.perform(get("/api/recruiters/jobs/" + job1Id).header("Authorization", "Bearer " + rec2Token))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/recruiters/jobs/" + job1Id)
                        .header("Authorization", "Bearer " + rec2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jobTitle\":\"Hijacked\",\"jobDescription\":\"Hijacked\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/recruiters/jobs/" + job1Id + "/status")
                        .header("Authorization", "Bearer " + rec2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/recruiters/jobs/" + job1Id).header("Authorization", "Bearer " + rec2Token))
                .andExpect(status().isForbidden());

        // Candidate creates resume & applies to Job 1
        Candidate candProfile = new Candidate("Cand User", CANDIDATE_EMAIL, null, "Pune", "3 yrs", "Java Dev", "B.Tech");
        candProfile.setUser(candUser);
        candProfile = candidateRepository.save(candProfile);
        Resume resume = new Resume("Cand User", CANDIDATE_EMAIL, "cand_java.pdf", "rec-dash-" + System.nanoTime() + ".pdf", "application/pdf", 512L);
        resume.setExtractedText("Experienced in Java and Spring Boot microservices.");
        resume.setCandidate(candProfile);
        resume = resumeRepository.save(resume);

        MvcResult appRes = mockMvc.perform(post("/api/applications")
                        .header("Authorization", "Bearer " + candToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"candidateId\":%d,\"jobId\":%d,\"resumeId\":%d}".formatted(candProfile.getId(), job1Id, resume.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        long appId = objectMapper.readTree(appRes.getResponse().getContentAsString()).get("id").asLong();

        // Recruiter 1 transitions status, inspects candidate + resume, and checks aggregated dashboard statistics
        mockMvc.perform(put("/api/recruiters/applications/" + appId + "/status")
                        .header("Authorization", "Bearer " + rec1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"SHORTLISTED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SHORTLISTED"));

        mockMvc.perform(put("/api/recruiters/applications/" + appId + "/status")
                        .header("Authorization", "Bearer " + rec1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"INTERVIEW\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INTERVIEW"));

        mockMvc.perform(get("/api/recruiters/applications/" + appId + "/candidate")
                        .header("Authorization", "Bearer " + rec1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Cand User"))
                .andExpect(jsonPath("$.resumes[0].originalFileName").value("cand_java.pdf"));

        mockMvc.perform(get("/api/recruiters/dashboard").header("Authorization", "Bearer " + rec1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statistics.totalJobs").value(2))
                .andExpect(jsonPath("$.statistics.activeJobs").value(1))
                .andExpect(jsonPath("$.statistics.totalApplications").value(1))
                .andExpect(jsonPath("$.statistics.interviewCount").value(1));

        mockMvc.perform(get("/api/recruiters/dashboard/statistics").header("Authorization", "Bearer " + rec1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalJobs").value(2))
                .andExpect(jsonPath("$.activeJobs").value(1))
                .andExpect(jsonPath("$.interviewCount").value(1));

        mockMvc.perform(get("/api/recruiters/dashboard/applications")
                        .header("Authorization", "Bearer " + rec1Token)
                        .param("status", "INTERVIEW")
                        .param("jobId", String.valueOf(job1Id)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        mockMvc.perform(get("/api/recruiters/dashboard/recent-applications")
                        .header("Authorization", "Bearer " + rec1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(appId));

        // Recruiter 2 cannot inspect applicant candidate, update status, or filter by Recruiter 1's jobId
        mockMvc.perform(get("/api/recruiters/applications/" + appId + "/candidate")
                        .header("Authorization", "Bearer " + rec2Token))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/recruiters/applications/" + appId + "/status")
                        .header("Authorization", "Bearer " + rec2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"REJECTED\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/recruiters/dashboard/applications")
                        .header("Authorization", "Bearer " + rec2Token)
                        .param("jobId", String.valueOf(job1Id)))
                .andExpect(status().isForbidden());

        // Existing matching, jobs, and resume dashboard/upload endpoints remain operational
        mockMvc.perform(post("/api/matching/resume/" + resume.getId() + "/job/" + job1Id)
                        .header("Authorization", "Bearer " + rec1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.matchPercentage").value(100.0));
        mockMvc.perform(get("/api/jobs/" + job1Id)
                        .header("Authorization", "Bearer " + candToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));
        mockMvc.perform(get("/api/candidates/dashboard/resumes")
                        .header("Authorization", "Bearer " + candToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].originalFileName").value("cand_java.pdf"));
    }

    @Test
    void adminDashboardAndManagement_enforcesAdminRoleSelfProtectionAndPlatformControls() throws Exception {
        User adminUser = userRepository.save(new User("Admin User", ADMIN_EMAIL, passwordEncoder.encode("Pass1234!"), Role.ADMIN));
        User recUser = userRepository.save(new User("Rec One", RECRUITER_EMAIL, passwordEncoder.encode("Pass1234!"), Role.RECRUITER));
        User recTwoUser = userRepository.save(new User("Rec Two", RECRUITER_TWO_EMAIL, passwordEncoder.encode("Pass1234!"), Role.RECRUITER));
        User candUser = userRepository.save(new User("Cand One", CANDIDATE_EMAIL, passwordEncoder.encode("Pass1234!"), Role.CANDIDATE));

        String adminToken = jwtService.generateToken(adminUser);
        String recToken = jwtService.generateToken(recUser);
        String recTwoToken = jwtService.generateToken(recTwoUser);
        String candToken = jwtService.generateToken(candUser);

        // Non-admin callers are rejected across admin endpoints
        mockMvc.perform(get("/api/admin/dashboard")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/dashboard").header("Authorization", "Bearer " + candToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/dashboard").header("Authorization", "Bearer " + recToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + recToken))
                .andExpect(status().isForbidden());

        // Seed recruiter profile, candidate profile, resume, job, and application
        mockMvc.perform(post("/api/recruiters/profile")
                        .header("Authorization", "Bearer " + recToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"companyName\":\"Acme Hiring\",\"industry\":\"FinTech\",\"companyLocation\":\"Pune\"}"))
                .andExpect(status().isCreated());
        long recProfileId = recruiterRepository.findByUserEmailIgnoreCase(RECRUITER_EMAIL).orElseThrow().getId();

        MvcResult jobRes = mockMvc.perform(post("/api/recruiters/jobs")
                        .header("Authorization", "Bearer " + recToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "jobTitle": "Platform Java Architect",
                                  "jobDescription": "Design IntelliHire distributed APIs",
                                  "requiredSkills": "Java 21, Spring Boot, MySQL",
                                  "location": "Pune"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        long jobId = objectMapper.readTree(jobRes.getResponse().getContentAsString()).get("id").asLong();

        Candidate candProfile = new Candidate("Cand One", CANDIDATE_EMAIL, null, "Pune", "3 yrs", "Java Dev", "B.Tech");
        candProfile.setUser(candUser);
        candProfile = candidateRepository.save(candProfile);
        Resume resume = new Resume("Cand One", CANDIDATE_EMAIL, "admin_cv.pdf", "admin-cv-" + System.nanoTime() + ".pdf", "application/pdf", 1024L);
        resume.setExtractedText("Senior Java 21 Spring Boot engineer");
        resume.setCandidate(candProfile);
        resume = resumeRepository.save(resume);

        MvcResult appRes = mockMvc.perform(post("/api/applications")
                        .header("Authorization", "Bearer " + candToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"candidateId\":%d,\"jobId\":%d,\"resumeId\":%d}".formatted(candProfile.getId(), jobId, resume.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        long appId = objectMapper.readTree(appRes.getResponse().getContentAsString()).get("id").asLong();

        // Admin cannot disable or demote themselves, and password is never exposed
        mockMvc.perform(put("/api/admin/users/" + adminUser.getId() + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":false}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/admin/users/" + adminUser.getId() + "/role")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"CANDIDATE\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/admin/users/" + recTwoUser.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(RECRUITER_TWO_EMAIL))
                .andExpect(jsonPath("$.password").doesNotExist());

        // Admin disables/re-enables and promotes another user; disabled user's JWT is rejected immediately
        mockMvc.perform(put("/api/admin/users/" + recTwoUser.getId() + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false));
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + recTwoToken))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(put("/api/admin/users/" + recTwoUser.getId() + "/role")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"));
        mockMvc.perform(put("/api/admin/users/" + recTwoUser.getId() + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true));
        mockMvc.perform(get("/api/admin/users")
                        .header("Authorization", "Bearer " + recTwoToken)
                        .param("keyword", "Rec Two")
                        .param("role", "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        // Admin candidate, recruiter, job activity, and application monitoring views work
        mockMvc.perform(get("/api/admin/candidates")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("keyword", "Cand One")
                        .param("location", "Pune")
                        .param("skill", "Spring Boot"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].resumes[0].originalFileName").value("admin_cv.pdf"));

        mockMvc.perform(get("/api/admin/candidates/" + candProfile.getId() + "/resumes")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        mockMvc.perform(get("/api/admin/recruiters")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("keyword", "Acme Hiring"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        mockMvc.perform(get("/api/admin/recruiters/" + recProfileId + "/jobs")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        mockMvc.perform(patch("/api/admin/jobs/" + jobId + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        mockMvc.perform(get("/api/admin/jobs/" + jobId + "/activity")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jobId").value(jobId))
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.totalApplications").value(1))
                .andExpect(jsonPath("$.appliedCount").value(1));

        mockMvc.perform(get("/api/admin/applications")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("status", "APPLIED")
                        .param("candidateId", String.valueOf(candProfile.getId()))
                        .param("jobId", String.valueOf(jobId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(appId));

        mockMvc.perform(get("/api/admin/dashboard")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statistics.totalUsers").isNumber())
                .andExpect(jsonPath("$.recentUsers").isArray())
                .andExpect(jsonPath("$.recentApplications").isArray());

        mockMvc.perform(get("/api/admin/applications/statistics")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalApplications").isNumber());

        mockMvc.perform(get("/api/admin/dashboard/statistics")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalUsers").isNumber());
        mockMvc.perform(get("/api/admin/dashboard/recent-users")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
        mockMvc.perform(get("/api/admin/dashboard/recent-applications")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
        mockMvc.perform(get("/api/admin/jobs/activity")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());

        // Invalid IDs and invalid role payloads return 400 / 404
        mockMvc.perform(get("/api/admin/users/0").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + adminToken).param("role", "INVALID"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/admin/users/" + recTwoUser.getId() + "/role")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"SUPERADMIN\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/jobs/999999/activity").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound());

        // Existing modules remain operational alongside admin controls
        mockMvc.perform(get("/api/jobs/" + jobId).header("Authorization", "Bearer " + candToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jobTitle").value("Platform Java Architect"));
        mockMvc.perform(get("/api/recruiters/dashboard").header("Authorization", "Bearer " + recToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statistics.totalJobs").value(1));
        mockMvc.perform(get("/api/candidates/dashboard").header("Authorization", "Bearer " + candToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.applicationStats.totalApplications").value(1));
        mockMvc.perform(post("/api/matching/resume/" + resume.getId() + "/job/" + jobId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.matchPercentage").value(66.67));
    }

    @Test
    void swaggerUiAndOpenApiDocs_areAccessibleWithoutAuthenticationWhileApisStaySecured() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("IntelliHire – AI Powered Recruitment Platform"))
                .andExpect(jsonPath("$.info.version").value("1.0.0"))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.type").value("http"))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
                .andExpect(jsonPath("$.paths['/api/auth/login']").exists())
                .andExpect(jsonPath("$.paths['/api/resumes/upload']").exists())
                .andExpect(jsonPath("$.paths['/api/resumes/{id}/analyze']").exists())
                .andExpect(jsonPath("$.paths['/api/jobs']").exists())
                .andExpect(jsonPath("$.paths['/api/matching/resume/{resumeId}/job/{jobId}']").exists())
                .andExpect(jsonPath("$.paths['/api/matching/semantic/resume/{resumeId}/job/{jobId}']").exists())
                .andExpect(jsonPath("$.paths['/api/candidates']").exists())
                .andExpect(jsonPath("$.paths['/api/applications']").exists())
                .andExpect(jsonPath("$.paths['/api/candidates/dashboard']").exists())
                .andExpect(jsonPath("$.paths['/api/recruiters/profile/me']").exists())
                .andExpect(jsonPath("$.paths['/api/recruiters/dashboard']").exists())
                .andExpect(jsonPath("$.paths['/api/admin/dashboard']").exists());

        mockMvc.perform(get("/swagger-ui.html"))
                .andExpect(status().is3xxRedirection());

        mockMvc.perform(get("/swagger-ui/index.html"))
                .andExpect(status().isOk());

        // Business endpoints remain protected when accessed unauthenticated
        mockMvc.perform(get("/api/jobs")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/dashboard")).andExpect(status().isUnauthorized());
    }

    @Test
    void emailService_safelySkipsWithoutRollingBackWhenSmtpUnconfigured() {
        assertThat(emailService.isSmtpConfigured()).isFalse();
        assertThat(emailService.sendRegistrationConfirmation(
                CANDIDATE_EMAIL, "Candidate", Role.CANDIDATE
        )).isFalse();
        assertThat(emailService.sendPasswordResetEmail(
                CANDIDATE_EMAIL, "sample-token", LocalDateTime.now().plusMinutes(15)
        )).isFalse();
    }

    @Test
    void emailOtpVerification_testsInvalidExpiredReusedResendAndAdminSafety() throws Exception {
        // 1. Register recruiter -> emailVerified=false and OTP stored strictly hashed
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Recruiter OTP",
                                  "email": "%s",
                                  "password": "Password123!",
                                  "role": "RECRUITER"
                                }
                                """.formatted(RECRUITER_EMAIL)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.emailVerified").value(false))
                .andExpect(jsonPath("$.user.role").value("RECRUITER"));

        String firstOtp = otpNotifier.getLastOtp(RECRUITER_EMAIL);
        assertThat(firstOtp).matches("^\\d{6}$");

        User recruiter = userRepository.findByEmailIgnoreCase(RECRUITER_EMAIL).orElseThrow();
        EmailOtpToken storedToken = emailOtpTokenRepository.findTopByUserIdOrderByCreatedAtDescIdDesc(recruiter.getId())
                .orElseThrow();
        assertThat(storedToken.getOtpHash()).isNotEqualTo(firstOtp);
        assertThat(storedToken.getOtpHash()).hasSize(64);

        // 2. Resend cooldown enforced within 60 seconds
        mockMvc.perform(post("/api/auth/resend-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\"}".formatted(RECRUITER_EMAIL)))
                .andExpect(status().isTooManyRequests());

        // 3. Simulate expired OTP -> rejected with 400
        storedToken.setExpiresAt(LocalDateTime.now().minusMinutes(1));
        storedToken.setLastSentAt(LocalDateTime.now().minusMinutes(2));
        emailOtpTokenRepository.save(storedToken);
        mockMvc.perform(post("/api/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"otp\":\"%s\"}".formatted(RECRUITER_EMAIL, firstOtp)))
                .andExpect(status().isBadRequest());

        // 4. Resend after cooldown generates a new OTP; 5 failed attempts lock out that token
        mockMvc.perform(post("/api/auth/resend-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\"}".formatted(RECRUITER_EMAIL)))
                .andExpect(status().isOk());

        String secondOtp = otpNotifier.getLastOtp(RECRUITER_EMAIL);
        assertThat(secondOtp).matches("^\\d{6}$");
        String wrongOtp = "000000".equals(secondOtp) ? "999999" : "000000";
        for (int i = 0; i < 4; i++) {
            mockMvc.perform(post("/api/auth/verify-email")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"%s\",\"otp\":\"%s\"}".formatted(RECRUITER_EMAIL, wrongOtp)))
                    .andExpect(status().isBadRequest());
        }
        mockMvc.perform(post("/api/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"otp\":\"%s\"}".formatted(RECRUITER_EMAIL, wrongOtp)))
                .andExpect(status().isTooManyRequests());

        // 5. Resend again (advance cooldown timestamp in test DB), verify valid OTP, block reuse, allow login
        EmailOtpToken lockedToken = emailOtpTokenRepository.findTopByUserIdOrderByCreatedAtDescIdDesc(recruiter.getId())
                .orElseThrow();
        lockedToken.setLastSentAt(LocalDateTime.now().minusMinutes(2));
        emailOtpTokenRepository.save(lockedToken);

        mockMvc.perform(post("/api/auth/resend-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\"}".formatted(RECRUITER_EMAIL)))
                .andExpect(status().isOk());
        String validOtp = otpNotifier.getLastOtp(RECRUITER_EMAIL);

        mockMvc.perform(post("/api/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"otp\":\"%s\"}".formatted(RECRUITER_EMAIL, validOtp)))
                .andExpect(status().isOk());

        // Reusing valid OTP fails
        mockMvc.perform(post("/api/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"otp\":\"%s\"}".formatted(RECRUITER_EMAIL, validOtp)))
                .andExpect(status().isBadRequest());

        // Verified recruiter can log in
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"Password123!\"}".formatted(RECRUITER_EMAIL)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.user.emailVerified").value(true));

        // 6. Existing ADMIN account logs in safely without OTP lockout
        userRepository.save(new User("Admin User", ADMIN_EMAIL, passwordEncoder.encode("AdminPass123!"), Role.ADMIN));
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"AdminPass123!\"}".formatted(ADMIN_EMAIL)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.role").value("ADMIN"));
    }

    @Test
    void auditTrailAndSecurity_recordsActivitiesPreventsDuplicatesEnforcesAdminOnlyAndImmutability() throws Exception {
        LocalDateTime testStart = LocalDateTime.now().minusSeconds(5);

        // 1. Register + verify OTP + login candidate
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Audit Candidate",
                                  "email": "%s",
                                  "password": "Password123!",
                                  "role": "CANDIDATE"
                                }
                                """.formatted(CANDIDATE_EMAIL)))
                .andExpect(status().isCreated());
        String candOtp = otpNotifier.getLastOtp(CANDIDATE_EMAIL);
        mockMvc.perform(post("/api/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"otp\":\"%s\"}".formatted(CANDIDATE_EMAIL, candOtp)))
                .andExpect(status().isOk());

        MvcResult candLogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"Password123!\"}".formatted(CANDIDATE_EMAIL)))
                .andExpect(status().isOk())
                .andReturn();
        String candToken = extractToken(candLogin);
        User candUser = userRepository.findByEmailIgnoreCase(CANDIDATE_EMAIL).orElseThrow();

        // 2. Register + verify OTP + login recruiter & create admin
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Audit Recruiter",
                                  "email": "%s",
                                  "password": "Password123!",
                                  "role": "RECRUITER"
                                }
                                """.formatted(RECRUITER_EMAIL)))
                .andExpect(status().isCreated());
        String recOtp = otpNotifier.getLastOtp(RECRUITER_EMAIL);
        mockMvc.perform(post("/api/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"otp\":\"%s\"}".formatted(RECRUITER_EMAIL, recOtp)))
                .andExpect(status().isOk());
        MvcResult recLogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"Password123!\"}".formatted(RECRUITER_EMAIL)))
                .andExpect(status().isOk())
                .andReturn();
        String recToken = extractToken(recLogin);

        User adminUser = userRepository.save(new User("Audit Admin", ADMIN_EMAIL, passwordEncoder.encode("AdminPass123!"), Role.ADMIN));
        String adminToken = jwtService.generateToken(adminUser);

        // Audit endpoints restricted strictly to ADMIN and read-only
        mockMvc.perform(get("/api/admin/audit-logs")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/audit-logs").header("Authorization", "Bearer " + candToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/audit-logs").header("Authorization", "Bearer " + recToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/audit-logs/action").param("action", "USER_REGISTERED")
                        .header("Authorization", "Bearer " + recToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/admin/audit-logs/1").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isMethodNotAllowed());
        mockMvc.perform(put("/api/admin/audit-logs/1").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isMethodNotAllowed());

        // 3. Profiles, jobs, applications, and admin governance actions
        mockMvc.perform(post("/api/recruiters/profile")
                        .header("Authorization", "Bearer " + recToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"companyName\":\"Audit Corp\",\"companyLocation\":\"Pune\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(put("/api/recruiters/profile/me")
                        .header("Authorization", "Bearer " + recToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"companyName\":\"Audit Corp Updated\",\"companyLocation\":\"Pune\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/candidates/profile")
                        .header("Authorization", "Bearer " + candToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"location\":\"Pune\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(put("/api/candidates/profile/me")
                        .header("Authorization", "Bearer " + candToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"location\":\"Bengaluru\",\"experience\":\"2 yrs\"}"))
                .andExpect(status().isOk());

        MvcResult jobRes = mockMvc.perform(post("/api/recruiters/jobs")
                        .header("Authorization", "Bearer " + recToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jobTitle\":\"Audit Java Dev\",\"jobDescription\":\"Spring Boot\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        long jobId = objectMapper.readTree(jobRes.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(put("/api/recruiters/jobs/" + jobId)
                        .header("Authorization", "Bearer " + recToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jobTitle\":\"Audit Java Dev V2\",\"jobDescription\":\"Spring Boot 4\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/api/recruiters/jobs/" + jobId + "/status")
                        .header("Authorization", "Bearer " + recToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isOk());

        Candidate candProfile = candidateRepository.findByUserEmailIgnoreCase(CANDIDATE_EMAIL).orElseThrow();
        Resume resume = new Resume("Audit Candidate", CANDIDATE_EMAIL, "audit_cv.pdf", "audit-" + System.nanoTime() + ".pdf", "application/pdf", 512L);
        resume.setCandidate(candProfile);
        resume = resumeRepository.save(resume);

        MvcResult appRes = mockMvc.perform(post("/api/applications")
                        .header("Authorization", "Bearer " + candToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"candidateId\":%d,\"jobId\":%d,\"resumeId\":%d}".formatted(candProfile.getId(), jobId, resume.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        long appId = objectMapper.readTree(appRes.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(put("/api/recruiters/applications/" + appId + "/status")
                        .header("Authorization", "Bearer " + recToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"SHORTLISTED\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/admin/jobs/" + jobId + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":true}"))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/admin/users/" + candUser.getId() + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":false}"))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/applications/" + appId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());

        // 4. Query Admin Audit APIs and verify zero duplicate actions and zero secret exposure
        mockMvc.perform(get("/api/admin/audit-logs/user/" + candUser.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").isNumber());

        MvcResult jobCreateLogs = mockMvc.perform(get("/api/admin/audit-logs/action")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("action", "JOB_CREATED")
                        .param("sortBy", "createdAt")
                        .param("sortDir", "desc"))
                .andExpect(status().isOk())
                .andReturn();
        long createdJobLogId = objectMapper.readTree(jobCreateLogs.getResponse().getContentAsString())
                .get("content").get(0).get("id").asLong();

        // Delegated RecruiterDashboardService.createMyJob -> JobDescriptionService.createJob produces exactly 1 JOB_CREATED for jobId
        long jobCreatedCount = auditLogRepository.findAll().stream()
                .filter(l -> l.getAction() == AuditAction.JOB_CREATED && Long.valueOf(jobId).equals(l.getEntityId()))
                .count();
        assertThat(jobCreatedCount).isEqualTo(1L);

        // Delegated RecruiterDashboardService.updateApplicationStatus -> JobApplicationService produces exactly 1 APPLICATION_STATUS_CHANGED
        long appStatusCount = auditLogRepository.findAll().stream()
                .filter(l -> l.getAction() == AuditAction.APPLICATION_STATUS_CHANGED && Long.valueOf(appId).equals(l.getEntityId()))
                .count();
        assertThat(appStatusCount).isEqualTo(1L);

        mockMvc.perform(get("/api/admin/audit-logs/" + createdJobLogId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.action").value("JOB_CREATED"))
                .andExpect(jsonPath("$.userEmail").value(RECRUITER_EMAIL));

        LocalDateTime testEnd = LocalDateTime.now().plusSeconds(5);
        mockMvc.perform(get("/api/admin/audit-logs/date-range")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("startDate", testStart.toString())
                        .param("endDate", testEnd.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isNotEmpty());

        mockMvc.perform(get("/api/admin/audit-logs")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("action", "EMAIL_VERIFIED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").isNumber());

        // Ensure no secret material ever entered audit descriptions
        for (AuditLog logEntry : auditLogRepository.findAll()) {
            assertThat(logEntry.getDescription()).doesNotContain("Password123!").doesNotContain(candOtp).doesNotContain(candToken);
        }
    }

    @Test
    void candidateRanking_endToEndSecurityOwnershipFilteringAndMissingResumeHandling() throws Exception {
        // 1. Register and verify Recruiter 1, Recruiter 2, Candidate 1, Candidate 2, and create Admin
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Rank Owner",
                                  "email": "%s",
                                  "password": "Password123!",
                                  "role": "RECRUITER"
                                }
                                """.formatted(RECRUITER_EMAIL)))
                .andExpect(status().isCreated());
        verifyRegisteredEmail(RECRUITER_EMAIL);
        String rec1Token = extractToken(mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"Password123!\"}".formatted(RECRUITER_EMAIL)))
                .andExpect(status().isOk())
                .andReturn());

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Rank Other Recruiter",
                                  "email": "%s",
                                  "password": "Password123!",
                                  "role": "RECRUITER"
                                }
                                """.formatted(RECRUITER_TWO_EMAIL)))
                .andExpect(status().isCreated());
        verifyRegisteredEmail(RECRUITER_TWO_EMAIL);
        String rec2Token = extractToken(mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"Password123!\"}".formatted(RECRUITER_TWO_EMAIL)))
                .andExpect(status().isOk())
                .andReturn());

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Rank Top Candidate",
                                  "email": "%s",
                                  "password": "Password123!",
                                  "role": "CANDIDATE"
                                }
                                """.formatted(CANDIDATE_EMAIL)))
                .andExpect(status().isCreated());
        verifyRegisteredEmail(CANDIDATE_EMAIL);
        String cand1Token = extractToken(mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"Password123!\"}".formatted(CANDIDATE_EMAIL)))
                .andExpect(status().isOk())
                .andReturn());

        User adminUser = userRepository.save(new User("Rank Admin", ADMIN_EMAIL, passwordEncoder.encode("AdminPass123!"), Role.ADMIN));
        String adminToken = jwtService.generateToken(adminUser);

        // 2. Recruiter 1 creates profile and job posting
        mockMvc.perform(post("/api/recruiters/profile")
                        .header("Authorization", "Bearer " + rec1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"companyName\":\"RankCorp\",\"companyLocation\":\"Pune\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/recruiters/profile")
                        .header("Authorization", "Bearer " + rec2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"companyName\":\"OtherCorp\",\"companyLocation\":\"Mumbai\"}"))
                .andExpect(status().isCreated());

        MvcResult jobRes = mockMvc.perform(post("/api/recruiters/jobs")
                        .header("Authorization", "Bearer " + rec1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "jobTitle": "Senior Java Developer",
                                  "jobDescription": "Build REST APIs using Java, Spring Boot, MySQL, and Docker.",
                                  "requiredSkills": "Java, Spring Boot, MySQL, Docker",
                                  "experienceRequired": "2-4 years",
                                  "location": "Pune"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        long jobId = objectMapper.readTree(jobRes.getResponse().getContentAsString()).get("id").asLong();

        // Empty ranking result before applications are submitted
        mockMvc.perform(get("/api/recruiters/jobs/" + jobId + "/rankings")
                        .header("Authorization", "Bearer " + rec1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.content").isEmpty());

        // 3. Create two candidates with resumes (one valid match, one invalid empty resume text) and submit applications
        MvcResult cand1ProfileRes = mockMvc.perform(post("/api/candidates/profile")
                        .header("Authorization", "Bearer " + cand1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"location\":\"Pune\",\"experience\":\"3 years\",\"currentDesignation\":\"Java Dev\",\"education\":\"B.Tech\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        long cand1Id = objectMapper.readTree(cand1ProfileRes.getResponse().getContentAsString()).get("id").asLong();
        Candidate cand1 = candidateRepository.findById(cand1Id).orElseThrow();
        Resume res1 = new Resume("Rank Top Candidate", CANDIDATE_EMAIL, "top_cv.pdf", "rank-top-" + System.nanoTime() + ".pdf", "application/pdf", 512L);
        res1.setCandidate(cand1);
        res1.setExtractedText("Experienced in Java, Spring Boot, and MySQL API development.");
        res1 = resumeRepository.save(res1);

        Candidate cand2 = candidateRepository.save(new Candidate("Empty Resume Candidate", TEST_CAND_PROFILE_EMAIL, null, "Pune", "5 years", "Architect", "B.Tech"));
        Resume res2 = new Resume("Empty Resume Candidate", TEST_CAND_PROFILE_EMAIL, "empty_cv.pdf", "rank-empty-" + System.nanoTime() + ".pdf", "application/pdf", 128L);
        res2.setCandidate(cand2);
        res2.setExtractedText("   ");
        res2 = resumeRepository.save(res2);

        MvcResult app1Res = mockMvc.perform(post("/api/applications")
                        .header("Authorization", "Bearer " + cand1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"candidateId\":%d,\"jobId\":%d,\"resumeId\":%d}".formatted(cand1.getId(), jobId, res1.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        long app1Id = objectMapper.readTree(app1Res.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(put("/api/recruiters/applications/" + app1Id + "/status")
                        .header("Authorization", "Bearer " + rec1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"SHORTLISTED\"}"))
                .andExpect(status().isOk());

        JobDescription persistedJob = jobDescriptionRepository.findById(jobId).orElseThrow();
        jobApplicationRepository.save(new JobApplication(cand2, persistedJob, res2, ApplicationStatus.APPLIED));

        // 4. Security assertions: unauthenticated 401, candidate 403, non-owner recruiter 403, admin on recruiter URL 403
        mockMvc.perform(get("/api/recruiters/jobs/" + jobId + "/rankings"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/recruiters/jobs/" + jobId + "/rankings")
                        .header("Authorization", "Bearer " + cand1Token))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/recruiters/jobs/" + jobId + "/rankings")
                        .header("Authorization", "Bearer " + rec2Token))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/recruiters/jobs/" + jobId + "/rankings/" + cand1.getId())
                        .header("Authorization", "Bearer " + rec2Token))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/recruiters/jobs/" + jobId + "/rankings")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());

        // Admin ranking endpoints follow /api/admin/** convention (200 for ADMIN, 403 for RECRUITER/CANDIDATE)
        mockMvc.perform(get("/api/admin/jobs/" + jobId + "/rankings")
                        .header("Authorization", "Bearer " + cand1Token))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/jobs/" + jobId + "/rankings")
                        .header("Authorization", "Bearer " + rec1Token))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/jobs/" + jobId + "/rankings")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].candidateId").value(cand1.getId()));
        mockMvc.perform(get("/api/admin/jobs/" + jobId + "/rankings/" + cand1.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.candidateRank").value(1));

        // 5. Owning recruiter queries paginated rankings, filtering, sorting, and single candidate rank
        // cand1: 3/4 skills = 75.0%, 3 years meets 2-4 years = 100.0% => (75*0.60 + 100*0.15)/0.75 = 80.0
        mockMvc.perform(get("/api/recruiters/jobs/" + jobId + "/rankings")
                        .header("Authorization", "Bearer " + rec1Token)
                        .param("page", "0")
                        .param("size", "10")
                        .param("sortBy", "matchScore")
                        .param("sortDir", "desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].candidateRank").value(1))
                .andExpect(jsonPath("$.content[0].candidateId").value(cand1.getId()))
                .andExpect(jsonPath("$.content[0].matchScore").value(80.0))
                .andExpect(jsonPath("$.content[0].ruleBasedMatchScore").value(75.0))
                .andExpect(jsonPath("$.content[0].experienceMatchScore").value(100.0))
                .andExpect(jsonPath("$.content[0].matchedSkills.length()").value(3))
                .andExpect(jsonPath("$.content[0].missingSkills[0]").value("Docker"))
                .andExpect(jsonPath("$.content[0].applicationStatus").value("SHORTLISTED"))
                .andExpect(jsonPath("$.content[1].candidateRank").value(2))
                .andExpect(jsonPath("$.content[1].candidateId").value(cand2.getId()))
                .andExpect(jsonPath("$.content[1].resumeDataValid").value(false))
                .andExpect(jsonPath("$.content[1].matchScore").value(0.0));

        // Filter by status & candidateId while preserving rank
        mockMvc.perform(get("/api/recruiters/jobs/" + jobId + "/rankings")
                        .header("Authorization", "Bearer " + rec1Token)
                        .param("status", "APPLIED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].candidateId").value(cand2.getId()))
                .andExpect(jsonPath("$.content[0].candidateRank").value(2));

        mockMvc.perform(get("/api/recruiters/jobs/" + jobId + "/rankings/" + cand1.getId())
                        .header("Authorization", "Bearer " + rec1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.candidateId").value(cand1.getId()))
                .andExpect(jsonPath("$.candidateRank").value(1))
                .andExpect(jsonPath("$.matchScore").value(80.0));
    }

    @Test
    void interviewQuestions_securityOwnershipPersistenceAndValidationIntegration() throws Exception {
        // 1. Register Candidate 1, Recruiter 1, Recruiter 2, and create Admin
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Interview Cand",
                                  "email": "%s",
                                  "password": "Password123!",
                                  "role": "CANDIDATE"
                                }
                                """.formatted(CANDIDATE_EMAIL)))
                .andExpect(status().isCreated());
        verifyRegisteredEmail(CANDIDATE_EMAIL);
        String candToken = extractToken(mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"Password123!\"}".formatted(CANDIDATE_EMAIL)))
                .andExpect(status().isOk())
                .andReturn());

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Interview Rec 1",
                                  "email": "%s",
                                  "password": "Password123!",
                                  "role": "RECRUITER"
                                }
                                """.formatted(RECRUITER_EMAIL)))
                .andExpect(status().isCreated());
        verifyRegisteredEmail(RECRUITER_EMAIL);
        String rec1Token = extractToken(mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"Password123!\"}".formatted(RECRUITER_EMAIL)))
                .andExpect(status().isOk())
                .andReturn());

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Interview Rec 2",
                                  "email": "%s",
                                  "password": "Password123!",
                                  "role": "RECRUITER"
                                }
                                """.formatted(RECRUITER_TWO_EMAIL)))
                .andExpect(status().isCreated());
        verifyRegisteredEmail(RECRUITER_TWO_EMAIL);
        String rec2Token = extractToken(mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"Password123!\"}".formatted(RECRUITER_TWO_EMAIL)))
                .andExpect(status().isOk())
                .andReturn());

        User adminUser = userRepository.save(new User("Interview Admin", ADMIN_EMAIL, passwordEncoder.encode("AdminPass123!"), Role.ADMIN));
        String adminToken = jwtService.generateToken(adminUser);

        mockMvc.perform(post("/api/recruiters/profile")
                        .header("Authorization", "Bearer " + rec1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"companyName\":\"IQ Corp\",\"companyLocation\":\"Pune\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/recruiters/profile")
                        .header("Authorization", "Bearer " + rec2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"companyName\":\"Other Corp\",\"companyLocation\":\"Mumbai\"}"))
                .andExpect(status().isCreated());

        MvcResult candProfileRes = mockMvc.perform(post("/api/candidates/profile")
                        .header("Authorization", "Bearer " + candToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"location\":\"Pune\",\"experience\":\"2 years\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        long candId = objectMapper.readTree(candProfileRes.getResponse().getContentAsString()).get("id").asLong();
        Candidate cand1 = candidateRepository.findById(candId).orElseThrow();

        Resume ownEmptyResume = new Resume("Interview Cand", CANDIDATE_EMAIL, "empty.pdf", "iq-empty-" + System.nanoTime() + ".pdf", "application/pdf", 100L);
        ownEmptyResume.setCandidate(cand1);
        ownEmptyResume.setExtractedText("   ");
        ownEmptyResume = resumeRepository.save(ownEmptyResume);

        Candidate otherCandidate = candidateRepository.save(new Candidate("Other Cand", TEST_CAND_PROFILE_EMAIL, null, "Delhi", "1 year", "Dev", "B.Tech"));
        Resume otherResume = new Resume("Other Cand", TEST_CAND_PROFILE_EMAIL, "other.pdf", "iq-other-" + System.nanoTime() + ".pdf", "application/pdf", 100L);
        otherResume.setCandidate(otherCandidate);
        otherResume.setExtractedText("Java and Spring Boot developer");
        otherResume = resumeRepository.save(otherResume);

        MvcResult jobRes = mockMvc.perform(post("/api/recruiters/jobs")
                        .header("Authorization", "Bearer " + rec1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "jobTitle": "Backend Engineer",
                                  "jobDescription": "Java, Spring Boot, and MySQL.",
                                  "requiredSkills": "Java, Spring Boot, MySQL"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        long rec1JobId = objectMapper.readTree(jobRes.getResponse().getContentAsString()).get("id").asLong();
        JobDescription rec1Job = jobDescriptionRepository.findById(rec1JobId).orElseThrow();

        // 2. Unauthenticated -> 401 and empty history -> 200
        mockMvc.perform(get("/api/interview/questions")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/interview/questions").header("Authorization", "Bearer " + candToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        // 3. Input validation failures before AI invocation (400 / 404)
        mockMvc.perform(post("/api/interview/questions/generate")
                        .header("Authorization", "Bearer " + candToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resumeId\":%d,\"questionCount\":5,\"difficulty\":\"GODLIKE\"}".formatted(ownEmptyResume.getId())))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/interview/questions/generate")
                        .header("Authorization", "Bearer " + candToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resumeId\":%d,\"questionCount\":0}".formatted(ownEmptyResume.getId())))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/interview/questions/generate/resume/" + ownEmptyResume.getId())
                        .header("Authorization", "Bearer " + candToken))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/interview/questions/generate/resume/999999")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/interview/questions/generate/job/999999")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound());

        // 4. Role & ownership enforcement (403)
        // Candidate accessing job endpoint or another candidate's resume
        mockMvc.perform(post("/api/interview/questions/generate/job/" + rec1JobId)
                        .header("Authorization", "Bearer " + candToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/interview/questions/generate")
                        .header("Authorization", "Bearer " + candToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jobId\":%d,\"questionCount\":3}".formatted(rec1JobId)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/interview/questions/generate/resume/" + otherResume.getId())
                        .header("Authorization", "Bearer " + candToken))
                .andExpect(status().isForbidden());
        // Recruiter accessing another recruiter's job or pure resume generation without own job
        mockMvc.perform(post("/api/interview/questions/generate/job/" + rec1JobId)
                        .header("Authorization", "Bearer " + rec2Token))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/interview/questions/generate/resume/" + otherResume.getId())
                        .header("Authorization", "Bearer " + rec1Token))
                .andExpect(status().isForbidden());

        // 5. Persist real question sets in MySQL and verify role-scoped GET /{id} and GET / history access
        User candUser = userRepository.findByEmailIgnoreCase(CANDIDATE_EMAIL).orElseThrow();
        User rec1User = userRepository.findByEmailIgnoreCase(RECRUITER_EMAIL).orElseThrow();

        InterviewQuestionSet candSet = new InterviewQuestionSet(
                candUser, InterviewGenerationSource.RESUME, ownEmptyResume, null,
                QuestionDifficulty.MEDIUM, 1, 1, "Resume-Based Interview Prep"
        );
        candSet.addQuestion(new InterviewQuestion(
                1,
                "Describe how you structured Spring Boot controllers cleanly.",
                QuestionCategory.TECHNICAL,
                QuestionDifficulty.MEDIUM,
                "Spring Boot",
                "Grounded in candidate's Spring Boot experience.",
                List.of("Constructor injection", "Clear separation between controller and service"),
                List.of("Clarity of architectural explanation")
        ));
        candSet = interviewQuestionSetRepository.save(candSet);

        InterviewQuestionSet recJobSet = new InterviewQuestionSet(
                rec1User, InterviewGenerationSource.JOB, null, rec1Job,
                QuestionDifficulty.HARD, 1, 1, "Backend Engineer"
        );
        recJobSet.addQuestion(new InterviewQuestion(
                1,
                "How would you tune MySQL connection pooling and indexing for high load?",
                QuestionCategory.PROBLEM_SOLVING,
                QuestionDifficulty.HARD,
                "MySQL",
                "Required by the Backend Engineer posting.",
                List.of("HikariCP pool sizing", "Composite index selectivity"),
                List.of("Quantitative bottleneck analysis")
        ));
        recJobSet = interviewQuestionSetRepository.save(recJobSet);

        // Candidate accesses own resume set (200), blocked from recruiter job set (403)
        mockMvc.perform(get("/api/interview/questions/" + candSet.getId())
                        .header("Authorization", "Bearer " + candToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questions[0].category").value("Technical"));
        mockMvc.perform(get("/api/interview/questions/" + recJobSet.getId())
                        .header("Authorization", "Bearer " + candToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/interview/questions")
                        .header("Authorization", "Bearer " + candToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(candSet.getId()));

        // Owning recruiter accesses job set (200), blocked from candidate set (403); other recruiter blocked from job set (403)
        mockMvc.perform(get("/api/interview/questions/" + recJobSet.getId())
                        .header("Authorization", "Bearer " + rec1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questions[0].difficulty").value("HARD"));
        mockMvc.perform(get("/api/interview/questions/" + candSet.getId())
                        .header("Authorization", "Bearer " + rec1Token))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/interview/questions/" + recJobSet.getId())
                        .header("Authorization", "Bearer " + rec2Token))
                .andExpect(status().isForbidden());

        // Admin views both sets following existing platform convention
        mockMvc.perform(get("/api/interview/questions/" + candSet.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/interview/questions/" + recJobSet.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/interview/questions")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(org.hamcrest.Matchers.greaterThanOrEqualTo(2)));
    }

    @Test
    void embeddings_mysqlBinaryVectorPersistenceDeletionCleanupAndSecurityIntegration() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Emb Cand\",\"email\":\"%s\",\"password\":\"Password123!\",\"role\":\"CANDIDATE\"}".formatted(CANDIDATE_EMAIL)))
                .andExpect(status().isCreated());
        verifyRegisteredEmail(CANDIDATE_EMAIL);
        String candToken = extractToken(mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"Password123!\"}".formatted(CANDIDATE_EMAIL)))
                .andExpect(status().isOk())
                .andReturn());

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Emb Rec 1\",\"email\":\"%s\",\"password\":\"Password123!\",\"role\":\"RECRUITER\"}".formatted(RECRUITER_EMAIL)))
                .andExpect(status().isCreated());
        verifyRegisteredEmail(RECRUITER_EMAIL);
        String rec1Token = extractToken(mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"Password123!\"}".formatted(RECRUITER_EMAIL)))
                .andExpect(status().isOk())
                .andReturn());

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Emb Rec 2\",\"email\":\"%s\",\"password\":\"Password123!\",\"role\":\"RECRUITER\"}".formatted(RECRUITER_TWO_EMAIL)))
                .andExpect(status().isCreated());
        verifyRegisteredEmail(RECRUITER_TWO_EMAIL);
        String rec2Token = extractToken(mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"Password123!\"}".formatted(RECRUITER_TWO_EMAIL)))
                .andExpect(status().isOk())
                .andReturn());

        User adminUser = userRepository.save(new User("Emb Admin", ADMIN_EMAIL, passwordEncoder.encode("AdminPass123!"), Role.ADMIN));
        String adminToken = jwtService.generateToken(adminUser);

        mockMvc.perform(post("/api/recruiters/profile")
                        .header("Authorization", "Bearer " + rec1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"companyName\":\"EmbCorp\",\"companyLocation\":\"Pune\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/recruiters/profile")
                        .header("Authorization", "Bearer " + rec2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"companyName\":\"OtherEmbCorp\",\"companyLocation\":\"Mumbai\"}"))
                .andExpect(status().isCreated());

        MvcResult candProfileRes = mockMvc.perform(post("/api/candidates/profile")
                        .header("Authorization", "Bearer " + candToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"location\":\"Pune\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        long candId = objectMapper.readTree(candProfileRes.getResponse().getContentAsString()).get("id").asLong();
        Candidate cand = candidateRepository.findById(candId).orElseThrow();

        Resume resume = new Resume("Emb Cand", CANDIDATE_EMAIL, "emb_cv.pdf", "emb-" + System.nanoTime() + ".pdf", "application/pdf", 512L);
        resume.setCandidate(cand);
        resume.setExtractedText("Java 21 and Spring Boot backend engineer.");
        resume = resumeRepository.save(resume);

        MvcResult jobRes = mockMvc.perform(post("/api/recruiters/jobs")
                        .header("Authorization", "Bearer " + rec1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jobTitle\":\"Java Engineer\",\"jobDescription\":\"Spring Boot services\",\"requiredSkills\":\"Java, Spring Boot\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        long jobId = objectMapper.readTree(jobRes.getResponse().getContentAsString()).get("id").asLong();

        // Persist IEEE-754 binary embedding vectors directly in MySQL and verify exact float[] round-trip
        float[] sampleVec = new float[]{0.25f, -0.5f, 0.75f, 1.0f};
        documentEmbeddingRepository.save(new DocumentEmbedding(
                EmbeddingSourceType.RESUME, resume.getId(), cand.getId(), 0, 1,
                "Java 21 and Spring Boot backend engineer.", "hash-resume", "nomic-embed-text",
                4, 1.3693, sampleVec, "emb_cv.pdf"
        ));
        documentEmbeddingRepository.save(new DocumentEmbedding(
                EmbeddingSourceType.JOB, jobId, null, 0, 1,
                "Java Engineer", "hash-job", "nomic-embed-text",
                4, 1.3693, sampleVec, "Java Engineer"
        ));

        List<DocumentEmbedding> loaded = documentEmbeddingRepository
                .findBySourceTypeAndSourceIdOrderByChunkIndexAsc(EmbeddingSourceType.RESUME, resume.getId());
        assertThat(loaded).hasSize(1);
        assertThat(loaded.get(0).getEmbeddingVector()).containsExactly(sampleVec);

        // Security checks: unauthenticated 401; metadata status never exposes raw vectors; cross-role / cross-owner 403
        mockMvc.perform(get("/api/embeddings/status").param("sourceType", "RESUME").param("sourceId", String.valueOf(resume.getId())))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/embeddings/status")
                        .header("Authorization", "Bearer " + candToken)
                        .param("sourceType", "RESUME")
                        .param("sourceId", String.valueOf(resume.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.embedded").value(true))
                .andExpect(jsonPath("$.chunkCount").value(1))
                .andExpect(jsonPath("$.dimensions").value(4))
                .andExpect(jsonPath("$.embeddingVector").doesNotExist())
                .andExpect(jsonPath("$.chunkText").doesNotExist());

        mockMvc.perform(get("/api/embeddings/status")
                        .header("Authorization", "Bearer " + rec1Token)
                        .param("sourceType", "JOB")
                        .param("sourceId", String.valueOf(jobId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.embedded").value(true));

        mockMvc.perform(get("/api/embeddings/status")
                        .header("Authorization", "Bearer " + rec2Token)
                        .param("sourceType", "JOB")
                        .param("sourceId", String.valueOf(jobId)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/embeddings/status")
                        .header("Authorization", "Bearer " + candToken)
                        .param("sourceType", "JOB")
                        .param("sourceId", String.valueOf(jobId)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/embeddings/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("sourceType", "JOB")
                        .param("sourceId", String.valueOf(jobId)))
                .andExpect(status().isOk());

        // Deletion synchronization cleanup in MySQL
        mockMvc.perform(delete("/api/resumes/" + resume.getId())
                        .header("Authorization", "Bearer " + candToken))
                .andExpect(status().isNoContent());
        assertThat(documentEmbeddingRepository.countBySourceTypeAndSourceId(EmbeddingSourceType.RESUME, resume.getId()))
                .isZero();

        mockMvc.perform(delete("/api/recruiters/jobs/" + jobId)
                        .header("Authorization", "Bearer " + rec1Token))
                .andExpect(status().isNoContent());
        assertThat(documentEmbeddingRepository.countBySourceTypeAndSourceId(EmbeddingSourceType.JOB, jobId))
                .isZero();
    }

    @Test
    void vectorSearch_mysqlScopedQueriesAndSecurityEnforcementIntegration() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"VS Cand\",\"email\":\"%s\",\"password\":\"Password123!\",\"role\":\"CANDIDATE\"}".formatted(CANDIDATE_EMAIL)))
                .andExpect(status().isCreated());
        verifyRegisteredEmail(CANDIDATE_EMAIL);
        String candToken = extractToken(mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"Password123!\"}".formatted(CANDIDATE_EMAIL)))
                .andExpect(status().isOk())
                .andReturn());

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"VS Rec\",\"email\":\"%s\",\"password\":\"Password123!\",\"role\":\"RECRUITER\"}".formatted(RECRUITER_EMAIL)))
                .andExpect(status().isCreated());
        verifyRegisteredEmail(RECRUITER_EMAIL);
        String recToken = extractToken(mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"Password123!\"}".formatted(RECRUITER_EMAIL)))
                .andExpect(status().isOk())
                .andReturn());

        mockMvc.perform(post("/api/recruiters/profile")
                        .header("Authorization", "Bearer " + recToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"companyName\":\"VSCorp\",\"companyLocation\":\"Pune\"}"))
                .andExpect(status().isCreated());

        MvcResult candRes = mockMvc.perform(post("/api/candidates/profile")
                        .header("Authorization", "Bearer " + candToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"location\":\"Pune\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        long candId = objectMapper.readTree(candRes.getResponse().getContentAsString()).get("id").asLong();
        Candidate cand = candidateRepository.findById(candId).orElseThrow();
        User candUser = userRepository.findByEmailIgnoreCase(CANDIDATE_EMAIL).orElseThrow();

        Candidate otherCand = candidateRepository.save(new Candidate("VS Other", TEST_CAND_PROFILE_EMAIL, null, "Delhi", "2 yrs", "Dev", "B.Tech"));
        Resume ownResume = new Resume("VS Cand", CANDIDATE_EMAIL, "own.pdf", "vs-own-" + System.nanoTime() + ".pdf", "application/pdf", 128L);
        ownResume.setCandidate(cand);
        ownResume = resumeRepository.save(ownResume);

        Resume otherResume = new Resume("VS Other", TEST_CAND_PROFILE_EMAIL, "other.pdf", "vs-other-" + System.nanoTime() + ".pdf", "application/pdf", 128L);
        otherResume.setCandidate(otherCand);
        otherResume = resumeRepository.save(otherResume);

        MvcResult activeJobRes = mockMvc.perform(post("/api/recruiters/jobs")
                        .header("Authorization", "Bearer " + recToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jobTitle\":\"Active Java Role\",\"jobDescription\":\"Java Spring Boot\",\"requiredSkills\":\"Java\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        long activeJobId = objectMapper.readTree(activeJobRes.getResponse().getContentAsString()).get("id").asLong();

        MvcResult inactiveJobRes = mockMvc.perform(post("/api/recruiters/jobs")
                        .header("Authorization", "Bearer " + recToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jobTitle\":\"Paused Java Role\",\"jobDescription\":\"Java Docker\",\"requiredSkills\":\"Docker\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        long inactiveJobId = objectMapper.readTree(inactiveJobRes.getResponse().getContentAsString()).get("id").asLong();
        mockMvc.perform(patch("/api/recruiters/jobs/" + inactiveJobId + "/status")
                        .header("Authorization", "Bearer " + recToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isOk());

        // Persist binary embeddings in MySQL for own resume, other resume, active job, and inactive job
        documentEmbeddingRepository.saveAll(List.of(
                new DocumentEmbedding(EmbeddingSourceType.RESUME, ownResume.getId(), cand.getId(), 0, 1,
                        "Java 21 Spring Boot", "h1", "nomic-embed-text", 2, 1.0, new float[]{1.0f, 0.0f}, "own.pdf"),
                new DocumentEmbedding(EmbeddingSourceType.RESUME, otherResume.getId(), otherCand.getId(), 0, 1,
                        "Java 21 Spring Boot", "h2", "nomic-embed-text", 2, 1.0, new float[]{1.0f, 0.0f}, "other.pdf"),
                new DocumentEmbedding(EmbeddingSourceType.JOB, activeJobId, null, 0, 1,
                        "Active Java Role", "h3", "nomic-embed-text", 2, 1.0, new float[]{0.8f, 0.6f}, "Active Java Role"),
                new DocumentEmbedding(EmbeddingSourceType.JOB, inactiveJobId, null, 0, 1,
                        "Paused Java Role", "h4", "nomic-embed-text", 2, 1.0, new float[]{0.0f, 1.0f}, "Paused Java Role")
        ));

        // Verify MySQL scoped JPQL queries return strictly authorized rows
        List<DocumentEmbedding> ownScoped = documentEmbeddingRepository.findResumeEmbeddingsOwnedByUser(
                candUser.getId(), CANDIDATE_EMAIL
        );
        assertThat(ownScoped).extracting(DocumentEmbedding::getSourceId).containsExactly(ownResume.getId());

        List<DocumentEmbedding> activeJobs = documentEmbeddingRepository.findActiveJobEmbeddings();
        assertThat(activeJobs).extracting(DocumentEmbedding::getSourceId)
                .contains(activeJobId)
                .doesNotContain(inactiveJobId);

        assertThat(VectorSimilarityService.cosineSimilarity(
                ownScoped.get(0).getEmbeddingVector(),
                activeJobs.stream().filter(e -> e.getSourceId().equals(activeJobId)).findFirst().orElseThrow().getEmbeddingVector()
        )).isEqualTo(0.8);
        assertThat(vectorSimilarityService).isNotNull();

        // HTTP security & parameter validation
        mockMvc.perform(get("/api/search/resumes").param("query", "Java")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/search/resumes")
                        .header("Authorization", "Bearer " + recToken)
                        .param("query", "   "))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/search/jobs")
                        .header("Authorization", "Bearer " + recToken)
                        .param("query", "Java")
                        .param("minSimilarity", "1.5"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/search/resumes")
                        .header("Authorization", "Bearer " + candToken)
                        .param("query", "Java")
                        .param("candidateId", String.valueOf(otherCand.getId())))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/search/jobs")
                        .header("Authorization", "Bearer " + candToken)
                        .param("query", "Java")
                        .param("includeInactive", "true"))
                .andExpect(status().isForbidden());
    }

    @Test
    void ragAssistant_securityAuthorizationHealthValidationAndConversationIsolationIntegration() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"RAG Cand\",\"email\":\"%s\",\"password\":\"Password123!\",\"role\":\"CANDIDATE\"}".formatted(CANDIDATE_EMAIL)))
                .andExpect(status().isCreated());
        verifyRegisteredEmail(CANDIDATE_EMAIL);
        String candToken = extractToken(mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"Password123!\"}".formatted(CANDIDATE_EMAIL)))
                .andExpect(status().isOk())
                .andReturn());

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"RAG Rec 1\",\"email\":\"%s\",\"password\":\"Password123!\",\"role\":\"RECRUITER\"}".formatted(RECRUITER_EMAIL)))
                .andExpect(status().isCreated());
        verifyRegisteredEmail(RECRUITER_EMAIL);
        String rec1Token = extractToken(mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"Password123!\"}".formatted(RECRUITER_EMAIL)))
                .andExpect(status().isOk())
                .andReturn());

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"RAG Rec 2\",\"email\":\"%s\",\"password\":\"Password123!\",\"role\":\"RECRUITER\"}".formatted(RECRUITER_TWO_EMAIL)))
                .andExpect(status().isCreated());
        verifyRegisteredEmail(RECRUITER_TWO_EMAIL);
        String rec2Token = extractToken(mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"Password123!\"}".formatted(RECRUITER_TWO_EMAIL)))
                .andExpect(status().isOk())
                .andReturn());

        User adminUser = userRepository.save(new User("RAG Admin", ADMIN_EMAIL, passwordEncoder.encode("AdminPass123!"), Role.ADMIN));
        String adminToken = jwtService.generateToken(adminUser);

        mockMvc.perform(post("/api/recruiters/profile")
                        .header("Authorization", "Bearer " + rec1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"companyName\":\"RagCorp\",\"companyLocation\":\"Pune\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/recruiters/profile")
                        .header("Authorization", "Bearer " + rec2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"companyName\":\"RagOther\",\"companyLocation\":\"Mumbai\"}"))
                .andExpect(status().isCreated());

        MvcResult candRes = mockMvc.perform(post("/api/candidates/profile")
                        .header("Authorization", "Bearer " + candToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"location\":\"Pune\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        long candId = objectMapper.readTree(candRes.getResponse().getContentAsString()).get("id").asLong();
        Candidate cand = candidateRepository.findById(candId).orElseThrow();
        Candidate otherCand = candidateRepository.save(new Candidate("RAG Other Cand", TEST_CAND_PROFILE_EMAIL, null, "Delhi", "1 yr", "Dev", "B.Tech"));
        Resume otherResume = new Resume("RAG Other Cand", TEST_CAND_PROFILE_EMAIL, "other.pdf", "rag-other-" + System.nanoTime() + ".pdf", "application/pdf", 128L);
        otherResume.setCandidate(otherCand);
        otherResume = resumeRepository.save(otherResume);

        MvcResult rec1JobRes = mockMvc.perform(post("/api/recruiters/jobs")
                        .header("Authorization", "Bearer " + rec1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jobTitle\":\"Rag Java Role\",\"jobDescription\":\"Spring Boot API\",\"requiredSkills\":\"Java\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        long rec1JobId = objectMapper.readTree(rec1JobRes.getResponse().getContentAsString()).get("id").asLong();
        mockMvc.perform(patch("/api/recruiters/jobs/" + rec1JobId + "/status")
                        .header("Authorization", "Bearer " + rec1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isOk());

        // 1. Unauthenticated access -> 401
        mockMvc.perform(get("/api/assistant/health")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/assistant/chat").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"Find Java\"}"))
                .andExpect(status().isUnauthorized());

        // 2. Health endpoint returns model & MySQL vector readiness
        mockMvc.perform(get("/api/assistant/health")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.chatModel").value("llama3.2:3b"))
                .andExpect(jsonPath("$.embeddingModel").value("nomic-embed-text"));

        // 3. Input validation (blank question / bad topK -> 400)
        mockMvc.perform(post("/api/assistant/chat")
                        .header("Authorization", "Bearer " + candToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"   \",\"topK\":5}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/assistant/chat")
                        .header("Authorization", "Bearer " + candToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"Summarize\",\"topK\":0}"))
                .andExpect(status().isBadRequest());

        // 4. Role & ownership enforcement before retrieval (403)
        mockMvc.perform(post("/api/assistant/chat")
                        .header("Authorization", "Bearer " + candToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"Summarize\",\"resumeId\":%d,\"topK\":5}".formatted(otherResume.getId())))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/assistant/chat")
                        .header("Authorization", "Bearer " + candToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"Explain job\",\"jobId\":%d,\"topK\":5}".formatted(rec1JobId)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/assistant/chat")
                        .header("Authorization", "Bearer " + rec2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"Summarize job\",\"jobId\":%d,\"topK\":5}".formatted(rec1JobId)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/assistant/search")
                        .header("Authorization", "Bearer " + rec2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"query\":\"Java\",\"jobId\":%d,\"topK\":5}".formatted(rec1JobId)))
                .andExpect(status().isForbidden());

        // 5. Cross-user conversationId isolation in MySQL -> 403
        User candUser = userRepository.findByEmailIgnoreCase(CANDIDATE_EMAIL).orElseThrow();
        assistantConversationMessageRepository.save(
                new AssistantConversationMessage("shared-conv-id", candUser.getId(), "USER", "My resume question")
        );
        mockMvc.perform(post("/api/assistant/chat")
                        .header("Authorization", "Bearer " + rec1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"Follow up\",\"conversationId\":\"shared-conv-id\",\"topK\":5}"))
                .andExpect(status().isForbidden());
        assertThat(cand.getId()).isNotNull();
    }

    @Test
    void auditFixes_enforceCorsInactiveJobAndCrossCandidateIdorGuards() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Cand Audit\",\"email\":\"%s\",\"password\":\"StrongPass123!\",\"role\":\"CANDIDATE\"}".formatted(CANDIDATE_EMAIL)))
                .andExpect(status().isCreated());
        verifyRegisteredEmail(CANDIDATE_EMAIL);
        String candToken = extractToken(mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"StrongPass123!\"}".formatted(CANDIDATE_EMAIL)))
                .andExpect(status().isOk())
                .andReturn());

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Rec Audit\",\"email\":\"%s\",\"password\":\"StrongPass123!\",\"role\":\"RECRUITER\"}".formatted(RECRUITER_EMAIL)))
                .andExpect(status().isCreated());
        verifyRegisteredEmail(RECRUITER_EMAIL);
        String recToken = extractToken(mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"StrongPass123!\"}".formatted(RECRUITER_EMAIL)))
                .andExpect(status().isOk())
                .andReturn());

        // 1. CORS preflight allows configured origin and rejects untrusted origin
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options("/api/auth/login")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("Access-Control-Allow-Origin", "http://localhost:5173"));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options("/api/auth/login")
                        .header("Origin", "https://evil.example.com")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden());

        // 2. Victim unlinked resume stored with different email
        Resume victimResume = new Resume("Victim Audit", TEST_CAND_PROFILE_EMAIL, "v.pdf", "audit-v-" + System.nanoTime() + ".pdf", "application/pdf", 512L);
        victimResume.setExtractedText("Java Spring Boot AWS");
        victimResume = resumeRepository.save(victimResume);

        // Cross-candidate AI resume analysis IDOR must return 403
        mockMvc.perform(post("/api/resumes/{id}/analyze", victimResume.getId())
                        .header("Authorization", "Bearer " + candToken))
                .andExpect(status().isForbidden());

        // Cross-candidate unlinked resume link IDOR must return 403
        String callerCandResp = mockMvc.perform(post("/api/candidates/profile")
                        .header("Authorization", "Bearer " + candToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"location\":\"Pune\",\"experience\":\"1y\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long callerCandId = objectMapper.readTree(callerCandResp).get("id").asLong();

        mockMvc.perform(post("/api/candidates/{candidateId}/resumes/{resumeId}", callerCandId, victimResume.getId())
                        .header("Authorization", "Bearer " + candToken))
                .andExpect(status().isForbidden());

        // 3. Cross-candidate unlinked resume in job application must return 403
        mockMvc.perform(post("/api/recruiters/profile")
                        .header("Authorization", "Bearer " + recToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"companyName\":\"Audit Corp\",\"companyLocation\":\"Pune\"}"))
                .andExpect(status().isCreated());
        String jobResp = mockMvc.perform(post("/api/recruiters/jobs")
                        .header("Authorization", "Bearer " + recToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jobTitle\":\"Audit Java Role\",\"jobDescription\":\"Java APIs\",\"requiredSkills\":\"Java\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long jobId = objectMapper.readTree(jobResp).get("id").asLong();

        mockMvc.perform(post("/api/applications")
                        .header("Authorization", "Bearer " + candToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"candidateId\":%d,\"jobId\":%d,\"resumeId\":%d}".formatted(callerCandId, jobId, victimResume.getId())))
                .andExpect(status().isForbidden());
    }

    private void verifyRegisteredEmail(String email) throws Exception {
        String otp = otpNotifier.getLastOtp(email);
        mockMvc.perform(post("/api/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"otp\":\"%s\"}".formatted(email, otp)))
                .andExpect(status().isOk());
    }

    private String extractToken(MvcResult result) throws Exception {
        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        return root.get("accessToken").asText();
    }
}
