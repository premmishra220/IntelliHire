package com.intellihire.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.intellihire.dto.CandidateRankingDTO;
import com.intellihire.dto.PagedResponseDTO;
import com.intellihire.dto.SemanticMatchDTO;
import com.intellihire.entity.ApplicationStatus;
import com.intellihire.entity.Candidate;
import com.intellihire.entity.JobApplication;
import com.intellihire.entity.JobDescription;
import com.intellihire.entity.Recruiter;
import com.intellihire.entity.Resume;
import com.intellihire.entity.Role;
import com.intellihire.entity.User;
import com.intellihire.repository.JobApplicationRepository;
import com.intellihire.repository.JobDescriptionRepository;
import com.intellihire.repository.RecruiterRepository;
import com.intellihire.repository.ResumeRepository;
import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;

class CandidateRankingServiceTest {

    private RecruiterRepository recruiterRepository;
    private JobDescriptionRepository jobDescriptionRepository;
    private JobApplicationRepository jobApplicationRepository;
    private ResumeJobMatchingService resumeJobMatchingService;
    private SemanticMatchingService semanticMatchingService;
    private CandidateRankingService rankingService;

    private Recruiter ownerRecruiter;
    private Recruiter otherRecruiter;
    private JobDescription job;

    @BeforeEach
    void setUp() {
        recruiterRepository = mock(RecruiterRepository.class);
        jobDescriptionRepository = mock(JobDescriptionRepository.class);
        jobApplicationRepository = mock(JobApplicationRepository.class);
        ResumeRepository resumeRepository = mock(ResumeRepository.class);
        resumeJobMatchingService = new ResumeJobMatchingService(resumeRepository, jobDescriptionRepository);
        semanticMatchingService = mock(SemanticMatchingService.class);
        rankingService = new CandidateRankingService(
                recruiterRepository,
                jobDescriptionRepository,
                jobApplicationRepository,
                resumeJobMatchingService,
                semanticMatchingService
        );

        User ownerUser = new User("Owner Recruiter", "owner@acme.com", "hash", Role.RECRUITER);
        ownerUser.setId(100L);
        ownerRecruiter = new Recruiter(ownerUser, "Acme", null, null, "Tech", "Pune", "Lead", null);
        ownerRecruiter.setId(10L);

        User otherUser = new User("Other Recruiter", "other@beta.com", "hash", Role.RECRUITER);
        otherUser.setId(200L);
        otherRecruiter = new Recruiter(otherUser, "Beta", null, null, "Tech", "Mumbai", "HR", null);
        otherRecruiter.setId(20L);

        job = new JobDescription(
                "Java Backend Engineer",
                "Acme",
                "Develop REST services in Java 21, Spring Boot, MySQL, and Docker.",
                "Java, Spring Boot, MySQL, Docker",
                "2-4 years",
                "Pune",
                "FULL_TIME"
        );
        job.setId(50L);
        job.setRecruiter(ownerRecruiter);

        when(recruiterRepository.findByUserEmailIgnoreCase("owner@acme.com")).thenReturn(Optional.of(ownerRecruiter));
        when(recruiterRepository.findByUserEmailIgnoreCase("other@beta.com")).thenReturn(Optional.of(otherRecruiter));
        when(jobDescriptionRepository.findById(50L)).thenReturn(Optional.of(job));
    }

    @Test
    void getJobCandidateRankings_ranksMultipleCandidatesWithExperienceAndRuleBasedMatch() {
        // Candidate 1: 4/4 skills (100%) + 3 years (meets 2-4 yrs -> 100%) => 100.0
        Candidate c1 = createCandidate(1L, "Ananya Sharma", "3 years", "Senior Java Dev");
        Resume r1 = createResume(101L, c1, "Experienced with Java, Spring Boot, MySQL, and Docker.");
        JobApplication a1 = createApplication(1001L, c1, r1, ApplicationStatus.APPLIED, LocalDateTime.of(2026, 1, 5, 10, 0));

        // Candidate 2: 2/4 skills (50%) + 2 years (meets 2-4 yrs -> 100%) => (50*0.60 + 100*0.15)/0.75 = 60.0
        Candidate c2 = createCandidate(2L, "Rohan Verma", "2 years", "Backend Dev");
        Resume r2 = createResume(102L, c2, "Built services using Java and Spring Boot.");
        JobApplication a2 = createApplication(1002L, c2, r2, ApplicationStatus.SHORTLISTED, LocalDateTime.of(2026, 1, 2, 10, 0));

        // Candidate 3: 3/4 skills (75%) + no parseable experience => exact rule-based score 75.0
        Candidate c3 = createCandidate(3L, "Prem Mishra", null, "Software Engineer");
        Resume r3 = createResume(103L, c3, "Java, Spring Boot, and MySQL developer.");
        JobApplication a3 = createApplication(1003L, c3, r3, ApplicationStatus.APPLIED, LocalDateTime.of(2026, 1, 3, 10, 0));

        when(jobApplicationRepository.findByJobDescriptionId(50L)).thenReturn(List.of(a2, a3, a1));

        PagedResponseDTO<CandidateRankingDTO> result = rankingService.getJobCandidateRankings(
                "owner@acme.com",
                50L,
                null,
                null,
                null,
                false,
                PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "matchScore"))
        );

        assertThat(result.getTotalElements()).isEqualTo(3L);
        List<CandidateRankingDTO> ranked = result.getContent();
        assertThat(ranked).extracting(CandidateRankingDTO::getCandidateId).containsExactly(1L, 3L, 2L);
        assertThat(ranked).extracting(CandidateRankingDTO::getCandidateRank).containsExactly(1, 2, 3);
        assertThat(ranked.get(0).getMatchScore()).isEqualTo(100.0);
        assertThat(ranked.get(0).getExperienceMatchScore()).isEqualTo(100.0);
        assertThat(ranked.get(0).getScoreSource()).isEqualTo("RULE_BASED_AND_EXPERIENCE");

        assertThat(ranked.get(1).getMatchScore()).isEqualTo(75.0);
        assertThat(ranked.get(1).getExperienceMatchScore()).isNull();
        assertThat(ranked.get(1).getScoreSource()).isEqualTo("RULE_BASED");
        assertThat(ranked.get(1).getMissingSkills()).containsExactly("Docker");

        assertThat(ranked.get(2).getRuleBasedMatchScore()).isEqualTo(50.0);
        assertThat(ranked.get(2).getMatchScore()).isEqualTo(60.0);
        assertThat(ranked.get(2).getRankingExplanation()).contains("Required skills match 50.00%").contains("Experience alignment 100.00%");
    }

    @Test
    void getJobCandidateRankings_handlesEqualScoresUsingCompetitionRankingAndStatusTieBreaker() {
        job.setExperienceRequired(null); // rely purely on required skills

        // Candidate 1 & 2 both match 2/4 skills (50%), different statuses -> competition rank 1, 1, then 3
        Candidate c1 = createCandidate(1L, "Asha", null, null);
        Resume r1 = createResume(101L, c1, "Java and MySQL");
        JobApplication a1 = createApplication(1001L, c1, r1, ApplicationStatus.APPLIED, LocalDateTime.of(2026, 1, 1, 10, 0));

        Candidate c2 = createCandidate(2L, "Vikram", null, null);
        Resume r2 = createResume(102L, c2, "Java and Docker");
        JobApplication a2 = createApplication(1002L, c2, r2, ApplicationStatus.SHORTLISTED, LocalDateTime.of(2026, 1, 4, 10, 0));

        Candidate c3 = createCandidate(3L, "Karan", null, null);
        Resume r3 = createResume(103L, c3, "JavaScript and React only");
        JobApplication a3 = createApplication(1003L, c3, r3, ApplicationStatus.APPLIED, LocalDateTime.of(2026, 1, 1, 9, 0));

        when(jobApplicationRepository.findByJobDescriptionId(50L)).thenReturn(List.of(a1, a3, a2));

        PagedResponseDTO<CandidateRankingDTO> result = rankingService.getJobCandidateRankings(
                "owner@acme.com",
                50L,
                null,
                null,
                null,
                false,
                PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "matchScore"))
        );

        List<CandidateRankingDTO> content = result.getContent();
        assertThat(content).extracting(CandidateRankingDTO::getCandidateId).containsExactly(2L, 1L, 3L);
        assertThat(content).extracting(CandidateRankingDTO::getCandidateRank).containsExactly(1, 1, 3);
        assertThat(content.get(0).getApplicationStatus()).isEqualTo(ApplicationStatus.SHORTLISTED);
        assertThat(content.get(2).getMatchScore()).isEqualTo(0.0);
    }

    @Test
    void getJobCandidateRankings_handlesMissingOrBlankResumeWithoutFakeScores() {
        Candidate validCand = createCandidate(1L, "Valid Dev", null, null);
        Resume validResume = createResume(101L, validCand, "Java, Spring Boot, MySQL");
        JobApplication validApp = createApplication(1001L, validCand, validResume, ApplicationStatus.APPLIED, LocalDateTime.now());

        Candidate blankTextCand = createCandidate(2L, "Blank Text Cand", "5 years", "Architect");
        Resume blankResume = createResume(102L, blankTextCand, "   ");
        JobApplication blankApp = createApplication(1002L, blankTextCand, blankResume, ApplicationStatus.INTERVIEW, LocalDateTime.now());

        Candidate nullResumeCand = createCandidate(3L, "No Resume Cand", "4 years", null);
        JobApplication nullResumeApp = createApplication(1003L, nullResumeCand, null, ApplicationStatus.APPLIED, LocalDateTime.now());

        when(jobApplicationRepository.findByJobDescriptionId(50L)).thenReturn(List.of(blankApp, nullResumeApp, validApp));

        PagedResponseDTO<CandidateRankingDTO> result = rankingService.getJobCandidateRankings(
                "owner@acme.com",
                50L,
                null,
                null,
                null,
                false,
                PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "matchScore"))
        );

        assertThat(result.getContent()).hasSize(3);
        assertThat(result.getContent().get(0).getCandidateId()).isEqualTo(1L);
        assertThat(result.getContent().get(0).isResumeDataValid()).isTrue();

        CandidateRankingDTO blankEntry = result.getContent().get(1);
        assertThat(blankEntry.isResumeDataValid()).isFalse();
        assertThat(blankEntry.getMatchScore()).isEqualTo(0.0);
        assertThat(blankEntry.getRuleBasedMatchScore()).isNull();
        assertThat(blankEntry.getSemanticMatchScore()).isNull();
        assertThat(blankEntry.getExperienceMatchScore()).isNull();
        assertThat(blankEntry.getMissingSkills()).containsExactly("Java", "Spring Boot", "MySQL", "Docker");
        assertThat(blankEntry.getScoreSource()).isEqualTo("MISSING_RESUME_DATA");

        CandidateRankingDTO nullEntry = result.getContent().get(2);
        assertThat(nullEntry.getResumeId()).isNull();
        assertThat(nullEntry.isResumeDataValid()).isFalse();
        assertThat(nullEntry.getMatchScore()).isEqualTo(0.0);
    }

    @Test
    void getJobCandidateRankings_deduplicatesDuplicateApplicationsForSameCandidate() {
        Candidate c1 = createCandidate(1L, "Dup Candidate", null, null);
        Resume rEmpty = createResume(101L, c1, "");
        Resume rValid = createResume(102L, c1, "Java, Spring Boot, MySQL, Docker");

        JobApplication olderEmptyApp = createApplication(1001L, c1, rEmpty, ApplicationStatus.APPLIED, LocalDateTime.of(2026, 1, 1, 9, 0));
        JobApplication validShortlistedApp = createApplication(1002L, c1, rValid, ApplicationStatus.SHORTLISTED, LocalDateTime.of(2026, 1, 2, 9, 0));

        when(jobApplicationRepository.findByJobDescriptionId(50L)).thenReturn(List.of(olderEmptyApp, validShortlistedApp));

        PagedResponseDTO<CandidateRankingDTO> result = rankingService.getJobCandidateRankings(
                "owner@acme.com",
                50L,
                null,
                null,
                null,
                false,
                PageRequest.of(0, 10)
        );

        assertThat(result.getTotalElements()).isEqualTo(1L);
        assertThat(result.getContent().get(0).getApplicationId()).isEqualTo(1002L);
        assertThat(result.getContent().get(0).getApplicationStatus()).isEqualTo(ApplicationStatus.SHORTLISTED);
        assertThat(result.getContent().get(0).getRuleBasedMatchScore()).isEqualTo(100.0);
    }

    @Test
    void getJobCandidateRankings_supportsHybridSemanticAndHandlesOllamaFailureGracefully() {
        job.setExperienceRequired(null);

        Candidate c1 = createCandidate(1L, "Maya", null, null);
        Resume r1 = createResume(101L, c1, "Built Spring Boot and Java microservices with MySQL.");
        JobApplication a1 = createApplication(1001L, c1, r1, ApplicationStatus.APPLIED, LocalDateTime.now());

        Candidate c2 = createCandidate(2L, "Dev", null, null);
        Resume r2 = createResume(102L, c2, "Java developer.");
        JobApplication a2 = createApplication(1002L, c2, r2, ApplicationStatus.APPLIED, LocalDateTime.now());

        when(jobApplicationRepository.findByJobDescriptionId(50L)).thenReturn(List.of(a1, a2));
        when(semanticMatchingService.evaluateSemanticMatch(
                eq(r1.getExtractedText()),
                eq(job.getJobDescription()),
                eq(job.getRequiredSkills())
        )).thenReturn(new SemanticMatchDTO(
                90.0,
                List.of("Built Spring Boot microservices"),
                List.of("Strong Java & MySQL background"),
                List.of("Docker"),
                "Strong backend fit."
        ));
        when(semanticMatchingService.evaluateSemanticMatch(
                eq(r2.getExtractedText()),
                eq(job.getJobDescription()),
                eq(job.getRequiredSkills())
        )).thenThrow(new IllegalStateException("Ollama unreachable"));

        PagedResponseDTO<CandidateRankingDTO> result = rankingService.getJobCandidateRankings(
                "owner@acme.com",
                50L,
                null,
                null,
                null,
                true,
                PageRequest.of(0, 10)
        );

        CandidateRankingDTO maya = result.getContent().get(0);
        // 75.0 * (0.60/0.85) + 90.0 * (0.25/0.85) = 79.41
        assertThat(maya.getRuleBasedMatchScore()).isEqualTo(75.0);
        assertThat(maya.getSemanticMatchScore()).isEqualTo(90.0);
        assertThat(maya.getMatchScore()).isEqualTo(79.41);
        assertThat(maya.getScoreSource()).isEqualTo("HYBRID_RULE_AND_SEMANTIC");
        assertThat(maya.getRelevantExperience()).containsExactly("Built Spring Boot microservices");

        CandidateRankingDTO dev = result.getContent().get(1);
        assertThat(dev.getRuleBasedMatchScore()).isEqualTo(25.0);
        assertThat(dev.getSemanticMatchScore()).isNull();
        assertThat(dev.getMatchScore()).isEqualTo(25.0);
        assertThat(dev.getRankingExplanation()).contains("Semantic AI scoring was unavailable");
    }

    @Test
    void getJobCandidateRankings_filteringPaginationAndPreservedGlobalRank() {
        job.setExperienceRequired(null);

        Candidate c1 = createCandidate(1L, "Alice Top", null, "Backend");
        Resume r1 = createResume(101L, c1, "Java, Spring Boot, MySQL, Docker");
        JobApplication a1 = createApplication(1001L, c1, r1, ApplicationStatus.APPLIED, LocalDateTime.now());

        Candidate c2 = createCandidate(2L, "Bob Shortlisted", null, "Java Engineer");
        Resume r2 = createResume(102L, c2, "Java, Spring Boot, MySQL");
        JobApplication a2 = createApplication(1002L, c2, r2, ApplicationStatus.SHORTLISTED, LocalDateTime.now());

        Candidate c3 = createCandidate(3L, "Charlie Junior", null, "Intern");
        Resume r3 = createResume(103L, c3, "Java");
        JobApplication a3 = createApplication(1003L, c3, r3, ApplicationStatus.SHORTLISTED, LocalDateTime.now());

        when(jobApplicationRepository.findByJobDescriptionId(50L)).thenReturn(List.of(a1, a2, a3));

        PagedResponseDTO<CandidateRankingDTO> filtered = rankingService.getJobCandidateRankings(
                "owner@acme.com",
                50L,
                ApplicationStatus.SHORTLISTED,
                null,
                "bob",
                false,
                PageRequest.of(0, 5, Sort.by(Sort.Direction.DESC, "matchScore"))
        );

        assertThat(filtered.getTotalElements()).isEqualTo(1L);
        assertThat(filtered.getContent().get(0).getCandidateId()).isEqualTo(2L);
        assertThat(filtered.getContent().get(0).getCandidateRank()).isEqualTo(2);

        PagedResponseDTO<CandidateRankingDTO> page2 = rankingService.getJobCandidateRankings(
                "owner@acme.com",
                50L,
                null,
                null,
                null,
                false,
                PageRequest.of(1, 2, Sort.by(Sort.Direction.DESC, "matchScore"))
        );

        assertThat(page2.getTotalElements()).isEqualTo(3L);
        assertThat(page2.getTotalPages()).isEqualTo(2);
        assertThat(page2.isLast()).isTrue();
        assertThat(page2.getContent()).extracting(CandidateRankingDTO::getCandidateId).containsExactly(3L);
    }

    @Test
    void getJobCandidateRankings_handlesEmptyResults() {
        when(jobApplicationRepository.findByJobDescriptionId(50L)).thenReturn(List.of());

        PagedResponseDTO<CandidateRankingDTO> empty = rankingService.getJobCandidateRankings(
                "owner@acme.com",
                50L,
                null,
                null,
                null,
                false,
                PageRequest.of(0, 10)
        );

        assertThat(empty.getContent()).isEmpty();
        assertThat(empty.getTotalElements()).isZero();
        assertThat(empty.getTotalPages()).isZero();
        assertThat(empty.isLast()).isTrue();
    }

    @Test
    void securityAndMissingResourceValidations_behaveAsExpected() {
        when(jobDescriptionRepository.findById(999L)).thenReturn(Optional.empty());
        when(jobApplicationRepository.findByJobDescriptionId(50L)).thenReturn(List.of());

        assertThatThrownBy(() -> rankingService.getJobCandidateRankings(
                "other@beta.com", 50L, null, null, null, false, PageRequest.of(0, 10)))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("another recruiter's job");

        assertThatThrownBy(() -> rankingService.getCandidateRankingForJob(
                "other@beta.com", 50L, 1L, false))
                .isInstanceOf(AccessDeniedException.class);

        assertThatThrownBy(() -> rankingService.getJobCandidateRankings(
                "owner@acme.com", 999L, null, null, null, false, PageRequest.of(0, 10)))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessageContaining("Job description not found");

        assertThatThrownBy(() -> rankingService.getCandidateRankingForJob(
                "owner@acme.com", 50L, 888L, false))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessageContaining("No ranking found for candidate id 888");

        assertThatThrownBy(() -> rankingService.getJobCandidateRankings(
                "owner@acme.com", -1L, null, null, null, false, PageRequest.of(0, 10)))
                .isInstanceOf(IllegalArgumentException.class);

        verify(semanticMatchingService, never()).evaluateSemanticMatch(anyString(), anyString(), anyString());
    }

    private Candidate createCandidate(Long id, String name, String experience, String designation) {
        Candidate candidate = new Candidate(name, name.toLowerCase().replace(" ", "") + "@example.com", null, "Pune", experience, designation, "B.Tech");
        candidate.setId(id);
        return candidate;
    }

    private Resume createResume(Long id, Candidate candidate, String extractedText) {
        Resume resume = new Resume(candidate.getFullName(), candidate.getEmail(), "cv.pdf", "cv-" + id + ".pdf", "application/pdf", 1024L);
        resume.setId(id);
        resume.setCandidate(candidate);
        resume.setExtractedText(extractedText);
        return resume;
    }

    private JobApplication createApplication(Long id, Candidate candidate, Resume resume, ApplicationStatus status, LocalDateTime appliedAt) {
        JobApplication application = new JobApplication(candidate, job, resume, status);
        application.setId(id);
        application.setAppliedAt(appliedAt);
        application.setUpdatedAt(appliedAt);
        return application;
    }
}
