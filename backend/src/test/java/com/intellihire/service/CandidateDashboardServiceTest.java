package com.intellihire.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.intellihire.dto.CandidateApplicationStatsDTO;
import com.intellihire.dto.CandidateDashboardDTO;
import com.intellihire.dto.CandidateProfileRequestDTO;
import com.intellihire.dto.CandidateResponseDTO;
import com.intellihire.dto.JobApplicationResponseDTO;
import com.intellihire.dto.PagedResponseDTO;
import com.intellihire.dto.ResumeSummaryDTO;
import com.intellihire.entity.ApplicationStatus;
import com.intellihire.entity.Candidate;
import com.intellihire.entity.JobApplication;
import com.intellihire.entity.JobDescription;
import com.intellihire.entity.Resume;
import com.intellihire.entity.Role;
import com.intellihire.entity.User;
import com.intellihire.repository.CandidateRepository;
import com.intellihire.repository.JobApplicationRepository;
import com.intellihire.repository.ResumeRepository;
import com.intellihire.repository.UserRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;

class CandidateDashboardServiceTest {

    private CandidateRepository candidateRepository;
    private UserRepository userRepository;
    private JobApplicationRepository jobApplicationRepository;
    private ResumeRepository resumeRepository;
    private CandidateDashboardService dashboardService;

    @BeforeEach
    void setUp() {
        candidateRepository = mock(CandidateRepository.class);
        userRepository = mock(UserRepository.class);
        jobApplicationRepository = mock(JobApplicationRepository.class);
        resumeRepository = mock(ResumeRepository.class);
        dashboardService = new CandidateDashboardService(
                candidateRepository,
                userRepository,
                jobApplicationRepository,
                resumeRepository
        );
    }

    @Test
    void createMyProfile_linksCandidateUserAndDefaultsFullName() {
        User user = new User("Prem Mishra", "prem@example.com", "hash", Role.CANDIDATE);
        user.setId(10L);
        CandidateProfileRequestDTO request = new CandidateProfileRequestDTO(
                null, "+91 9876543210", "Pune", "1 year", "Java Backend Developer", "B.Tech CSE"
        );

        when(userRepository.findByEmailIgnoreCase("prem@example.com")).thenReturn(Optional.of(user));
        when(candidateRepository.existsByUserId(10L)).thenReturn(false);
        when(candidateRepository.findByEmailIgnoreCase("prem@example.com")).thenReturn(Optional.empty());
        when(candidateRepository.save(any(Candidate.class))).thenAnswer(inv -> {
            Candidate saved = inv.getArgument(0);
            saved.setId(1L);
            saved.setCreatedAt(LocalDateTime.now());
            return saved;
        });
        when(resumeRepository.findByCandidateIdOrderByUploadedAtDesc(1L)).thenReturn(List.of());

        CandidateResponseDTO response = dashboardService.createMyProfile("PREM@example.com", request);

        assertThat(response.getId()).isEqualTo(1L);
        assertThat(response.getFullName()).isEqualTo("Prem Mishra");
        assertThat(response.getEmail()).isEqualTo("prem@example.com");
        assertThat(response.getLocation()).isEqualTo("Pune");
    }

    @Test
    void createMyProfile_rejectsNonCandidateAndDuplicateProfile() {
        User recruiterUser = new User("Rec", "rec@example.com", "hash", Role.RECRUITER);
        recruiterUser.setId(20L);
        when(userRepository.findByEmailIgnoreCase("rec@example.com")).thenReturn(Optional.of(recruiterUser));

        CandidateProfileRequestDTO request = new CandidateProfileRequestDTO("Name", null, "Pune", null, null, null);
        assertThatThrownBy(() -> dashboardService.createMyProfile("rec@example.com", request))
                .isInstanceOf(AccessDeniedException.class);

        User candidateUser = new User("Prem", "prem@example.com", "hash", Role.CANDIDATE);
        candidateUser.setId(10L);
        when(userRepository.findByEmailIgnoreCase("prem@example.com")).thenReturn(Optional.of(candidateUser));
        when(candidateRepository.existsByUserId(10L)).thenReturn(true);

        assertThatThrownBy(() -> dashboardService.createMyProfile("prem@example.com", request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("already exists");

        verify(candidateRepository, never()).save(any());
    }

    @Test
    void getAndUpdateMyProfile_workForAuthenticatedCandidate() {
        User user = new User("Prem Mishra", "prem@example.com", "hash", Role.CANDIDATE);
        user.setId(10L);
        Candidate candidate = sampleCandidate(1L, user);

        when(candidateRepository.findByUserEmailIgnoreCase("prem@example.com")).thenReturn(Optional.of(candidate));
        when(candidateRepository.save(any(Candidate.class))).thenAnswer(inv -> inv.getArgument(0));
        when(resumeRepository.findByCandidateIdOrderByUploadedAtDesc(1L)).thenReturn(List.of());

        assertThat(dashboardService.getMyProfile("prem@example.com").getFullName()).isEqualTo("Prem Mishra");

        CandidateProfileRequestDTO update = new CandidateProfileRequestDTO(
                "Prem K Mishra", "+91 9999999999", "Bengaluru", "2 years", "Senior Java Dev", "M.Tech"
        );
        CandidateResponseDTO updated = dashboardService.updateMyProfile("prem@example.com", update);

        assertThat(updated.getFullName()).isEqualTo("Prem K Mishra");
        assertThat(updated.getLocation()).isEqualTo("Bengaluru");
        assertThat(updated.getCurrentDesignation()).isEqualTo("Senior Java Dev");
    }

    @Test
    void getDashboard_aggregatesProfileStatsRecentApplicationsAndResumes() {
        User user = new User("Prem Mishra", "prem@example.com", "hash", Role.CANDIDATE);
        user.setId(10L);
        Candidate candidate = sampleCandidate(1L, user);
        Resume resume = sampleResume(6L, candidate, "Prem_Resume.pdf");
        JobDescription job = sampleJob(2L, "Java Backend Developer", "Google");
        JobApplication app1 = sampleApplication(100L, candidate, job, resume, ApplicationStatus.SHORTLISTED);

        when(candidateRepository.findByUserEmailIgnoreCase("prem@example.com")).thenReturn(Optional.of(candidate));
        when(jobApplicationRepository.countApplicationsByStatusForCandidate(1L)).thenReturn(List.of(
                new Object[]{ApplicationStatus.APPLIED, 2L},
                new Object[]{ApplicationStatus.SHORTLISTED, 1L},
                new Object[]{ApplicationStatus.INTERVIEW, 1L},
                new Object[]{ApplicationStatus.SELECTED, 1L},
                new Object[]{ApplicationStatus.REJECTED, 1L}
        ));
        when(jobApplicationRepository.findByCandidateId(eq(1L), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(app1)));
        when(resumeRepository.findByCandidateIdOrderByUploadedAtDesc(1L)).thenReturn(List.of(resume));

        CandidateDashboardDTO dashboard = dashboardService.getDashboard("prem@example.com");

        assertThat(dashboard.getProfile().getId()).isEqualTo(1L);
        assertThat(dashboard.getProfile().getUserId()).isEqualTo(10L);
        assertThat(dashboard.getApplicationStats().getTotalApplications()).isEqualTo(6L);
        assertThat(dashboard.getApplicationStats().getAppliedCount()).isEqualTo(2L);
        assertThat(dashboard.getApplicationStats().getShortlistedCount()).isEqualTo(1L);
        assertThat(dashboard.getApplicationStats().getInterviewCount()).isEqualTo(1L);
        assertThat(dashboard.getApplicationStats().getSelectedCount()).isEqualTo(1L);
        assertThat(dashboard.getApplicationStats().getRejectedCount()).isEqualTo(1L);
        assertThat(dashboard.getRecentApplications()).hasSize(1);
        assertThat(dashboard.getRecentApplications().get(0).getJobTitle()).isEqualTo("Java Backend Developer");
        assertThat(dashboard.getUploadedResumes()).hasSize(1);
        assertThat(dashboard.getUploadedResumes().get(0).getOriginalFileName()).isEqualTo("Prem_Resume.pdf");
    }

    @Test
    void getMyApplicationsResumesAndStats_supportPaginationAndFiltering() {
        User user = new User("Prem Mishra", "prem@example.com", "hash", Role.CANDIDATE);
        user.setId(10L);
        Candidate candidate = sampleCandidate(1L, user);
        Resume resume = sampleResume(6L, candidate, "Prem_Resume.pdf");
        JobDescription job = sampleJob(2L, "Java Backend Developer", "Google");
        JobApplication app = sampleApplication(100L, candidate, job, resume, ApplicationStatus.APPLIED);

        Pageable pageable = PageRequest.of(0, 10);
        when(candidateRepository.findByUserEmailIgnoreCase("prem@example.com")).thenReturn(Optional.of(candidate));
        when(jobApplicationRepository.findByCandidateId(1L, pageable)).thenReturn(new PageImpl<>(List.of(app), pageable, 1));
        when(jobApplicationRepository.findByCandidateIdAndStatus(1L, ApplicationStatus.APPLIED, pageable))
                .thenReturn(new PageImpl<>(List.of(app), pageable, 1));
        when(resumeRepository.findByCandidateId(1L, pageable)).thenReturn(new PageImpl<>(List.of(resume), pageable, 1));
        when(jobApplicationRepository.countApplicationsByStatusForCandidate(1L))
                .thenReturn(List.<Object[]>of(new Object[]{ApplicationStatus.APPLIED, 1L}));

        PagedResponseDTO<JobApplicationResponseDTO> allApps = dashboardService.getMyApplications("prem@example.com", null, pageable);
        PagedResponseDTO<JobApplicationResponseDTO> filteredApps =
                dashboardService.getMyApplications("prem@example.com", ApplicationStatus.APPLIED, pageable);
        PagedResponseDTO<ResumeSummaryDTO> resumes = dashboardService.getMyResumes("prem@example.com", pageable);
        CandidateApplicationStatsDTO stats = dashboardService.getMyApplicationStats("prem@example.com");

        assertThat(allApps.getContent()).hasSize(1);
        assertThat(filteredApps.getContent()).hasSize(1);
        assertThat(resumes.getContent()).hasSize(1);
        assertThat(stats.getTotalApplications()).isEqualTo(1L);
        assertThat(stats.getAppliedCount()).isEqualTo(1L);
    }

    private Candidate sampleCandidate(Long id, User user) {
        Candidate candidate = new Candidate(
                user.getFullName(), user.getEmail(), "+91 9876543210", "Pune", "1 year", "Java Dev", "B.Tech"
        );
        candidate.setId(id);
        candidate.setUser(user);
        candidate.setCreatedAt(LocalDateTime.now());
        return candidate;
    }

    private Resume sampleResume(Long id, Candidate candidate, String fileName) {
        Resume resume = new Resume(candidate.getFullName(), candidate.getEmail(), fileName, "s.pdf", "application/pdf", 1024L);
        resume.setId(id);
        resume.setCandidate(candidate);
        resume.setExtractedText("Java, Spring Boot, MySQL");
        resume.setUploadedAt(LocalDateTime.now());
        return resume;
    }

    private JobDescription sampleJob(Long id, String title, String company) {
        JobDescription job = new JobDescription(title, company, "Spring Boot services", "Java", "1 yr", "Pune", "Full Time");
        job.setId(id);
        return job;
    }

    private JobApplication sampleApplication(
            Long id,
            Candidate candidate,
            JobDescription job,
            Resume resume,
            ApplicationStatus status
    ) {
        JobApplication app = new JobApplication(candidate, job, resume, status);
        app.setId(id);
        app.setAppliedAt(LocalDateTime.now());
        app.setUpdatedAt(LocalDateTime.now());
        return app;
    }
}
