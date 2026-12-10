package com.intellihire.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.intellihire.dto.AdminApplicationStatsDTO;
import com.intellihire.dto.AdminDashboardDTO;
import com.intellihire.dto.AdminDashboardStatsDTO;
import com.intellihire.dto.AdminJobActivityDTO;
import com.intellihire.dto.CandidateResponseDTO;
import com.intellihire.dto.JobApplicationResponseDTO;
import com.intellihire.dto.JobDescriptionResponseDTO;
import com.intellihire.dto.JobStatusUpdateDTO;
import com.intellihire.dto.PagedResponseDTO;
import com.intellihire.dto.RecruiterResponseDTO;
import com.intellihire.dto.ResumeSummaryDTO;
import com.intellihire.dto.UserResponseDTO;
import com.intellihire.dto.UserRoleUpdateDTO;
import com.intellihire.dto.UserStatusUpdateDTO;
import com.intellihire.entity.ApplicationStatus;
import com.intellihire.entity.Candidate;
import com.intellihire.entity.JobApplication;
import com.intellihire.entity.JobDescription;
import com.intellihire.entity.Recruiter;
import com.intellihire.entity.Resume;
import com.intellihire.entity.Role;
import com.intellihire.entity.User;
import com.intellihire.repository.CandidateRepository;
import com.intellihire.repository.JobApplicationRepository;
import com.intellihire.repository.JobDescriptionRepository;
import com.intellihire.repository.RecruiterRepository;
import com.intellihire.repository.ResumeRepository;
import com.intellihire.repository.UserRepository;
import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

class AdminServiceTest {

    private UserRepository userRepository;
    private CandidateRepository candidateRepository;
    private RecruiterRepository recruiterRepository;
    private ResumeRepository resumeRepository;
    private JobDescriptionRepository jobDescriptionRepository;
    private JobApplicationRepository jobApplicationRepository;
    private CandidateService candidateService;
    private RecruiterService recruiterService;
    private AdminService adminService;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        candidateRepository = mock(CandidateRepository.class);
        recruiterRepository = mock(RecruiterRepository.class);
        resumeRepository = mock(ResumeRepository.class);
        jobDescriptionRepository = mock(JobDescriptionRepository.class);
        jobApplicationRepository = mock(JobApplicationRepository.class);
        candidateService = mock(CandidateService.class);
        recruiterService = mock(RecruiterService.class);
        adminService = new AdminService(
                userRepository,
                candidateRepository,
                recruiterRepository,
                resumeRepository,
                jobDescriptionRepository,
                jobApplicationRepository,
                candidateService,
                recruiterService
        );
    }

    @Test
    void getDashboardAndStatistics_aggregatesPlatformMetricsSafely() {
        User adminUser = buildUser(1L, "Admin User", "admin@intellihire.com", Role.ADMIN, true);
        Recruiter recruiter = buildRecruiter(10L, "rec@acme.com", "Acme");
        JobDescription job = buildJob(20L, recruiter, "Java Engineer", true);
        JobApplication application = buildApplication(30L, job, 40L, "Prem Mishra", ApplicationStatus.INTERVIEW);

        when(userRepository.count()).thenReturn(10L);
        when(userRepository.countByEnabledTrue()).thenReturn(9L);
        when(userRepository.countUsersByRole()).thenReturn(List.<Object[]>of(
                new Object[]{Role.ADMIN, 1L},
                new Object[]{Role.RECRUITER, 3L},
                new Object[]{Role.CANDIDATE, 6L}
        ));
        when(candidateRepository.count()).thenReturn(6L);
        when(recruiterRepository.count()).thenReturn(3L);
        when(resumeRepository.count()).thenReturn(8L);
        when(jobDescriptionRepository.count()).thenReturn(5L);
        when(jobDescriptionRepository.countByActiveTrue()).thenReturn(4L);
        when(jobApplicationRepository.countAllApplicationsByStatus()).thenReturn(List.<Object[]>of(
                new Object[]{ApplicationStatus.APPLIED, 5L},
                new Object[]{ApplicationStatus.SHORTLISTED, 2L},
                new Object[]{ApplicationStatus.INTERVIEW, 1L}
        ));
        when(userRepository.findAll(any(Pageable.class))).thenReturn(new PageImpl<>(List.of(adminUser)));
        when(jobApplicationRepository.findAdminApplicationsFiltered(eq(null), eq(null), eq(null), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(application)));
        when(jobDescriptionRepository.searchAllJobs(eq(null), eq(null), eq(null), eq(null), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(job)));

        AdminDashboardDTO dashboard = adminService.getDashboard();
        AdminDashboardStatsDTO stats = dashboard.getStatistics();

        assertThat(stats.getTotalUsers()).isEqualTo(10L);
        assertThat(stats.getEnabledUsers()).isEqualTo(9L);
        assertThat(stats.getAdminUsers()).isEqualTo(1L);
        assertThat(stats.getRecruiterUsers()).isEqualTo(3L);
        assertThat(stats.getCandidateUsers()).isEqualTo(6L);
        assertThat(stats.getTotalCandidates()).isEqualTo(6L);
        assertThat(stats.getTotalRecruiters()).isEqualTo(3L);
        assertThat(stats.getTotalResumes()).isEqualTo(8L);
        assertThat(stats.getTotalJobs()).isEqualTo(5L);
        assertThat(stats.getActiveJobs()).isEqualTo(4L);
        assertThat(stats.getInactiveJobs()).isEqualTo(1L);
        assertThat(stats.getTotalApplications()).isEqualTo(8L);
        assertThat(stats.getAppliedCount()).isEqualTo(5L);
        assertThat(stats.getShortlistedCount()).isEqualTo(2L);
        assertThat(stats.getInterviewCount()).isEqualTo(1L);
        assertThat(stats.getSelectedCount()).isZero();
        assertThat(stats.getRejectedCount()).isZero();
        assertThat(dashboard.getRecentUsers()).hasSize(1);
        assertThat(dashboard.getRecentApplications()).hasSize(1);
        assertThat(dashboard.getRecentJobs()).hasSize(1);
    }

    @Test
    void updateUserStatusAndRole_updatesTargetsAndPreventsAdminSelfDisableOrSelfDemotion() {
        User admin = buildUser(1L, "Admin", "admin@intellihire.com", Role.ADMIN, true);
        User target = buildUser(2L, "Cand", "cand@example.com", Role.CANDIDATE, true);

        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(userRepository.findById(2L)).thenReturn(Optional.of(target));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        assertThatThrownBy(() -> adminService.updateUserStatus(
                "ADMIN@intellihire.com", 1L, new UserStatusUpdateDTO(false)
        )).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("disable their own account");

        assertThatThrownBy(() -> adminService.updateUserRole(
                "admin@intellihire.com", 1L, new UserRoleUpdateDTO(Role.RECRUITER)
        )).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("demote");

        verify(userRepository, never()).save(admin);

        UserResponseDTO disabledTarget = adminService.updateUserStatus(
                "admin@intellihire.com", 2L, new UserStatusUpdateDTO(false)
        );
        assertThat(disabledTarget.isEnabled()).isFalse();

        UserResponseDTO promotedTarget = adminService.updateUserRole(
                "admin@intellihire.com", 2L, new UserRoleUpdateDTO(Role.RECRUITER)
        );
        assertThat(promotedTarget.getRole()).isEqualTo(Role.RECRUITER);
    }

    @Test
    void candidateManagement_searchesCandidatesAndListsResumes() {
        Candidate candidate = buildCandidate(40L, "Prem Mishra", "prem@example.com");
        Resume resume = buildResume(70L, candidate, "cv.pdf");
        Pageable pageable = PageRequest.of(0, 10);

        when(candidateRepository.searchAdminCandidates("Prem", "Pune", "Java", pageable))
                .thenReturn(new PageImpl<>(List.of(candidate), pageable, 1));
        when(resumeRepository.findByCandidateIdIn(List.of(40L))).thenReturn(List.of(resume));
        when(candidateRepository.existsById(40L)).thenReturn(true);
        when(resumeRepository.findByCandidateId(40L, pageable))
                .thenReturn(new PageImpl<>(List.of(resume), pageable, 1));
        when(candidateService.getCandidateById(40L)).thenReturn(new CandidateResponseDTO(
                40L, "Prem Mishra", "prem@example.com", null, "Pune", "2 yrs", "Java Dev", "B.Tech",
                LocalDateTime.now(), List.of(new ResumeSummaryDTO(70L, "cv.pdf", "application/pdf", 1024L, LocalDateTime.now(), true))
        ));

        PagedResponseDTO<CandidateResponseDTO> candidates = adminService.getCandidates(" Prem ", " Pune ", " Java ", pageable);
        assertThat(candidates.getTotalElements()).isEqualTo(1);
        assertThat(candidates.getContent().get(0).getResumes()).hasSize(1);

        CandidateResponseDTO single = adminService.getCandidateById(40L);
        assertThat(single.getEmail()).isEqualTo("prem@example.com");

        PagedResponseDTO<ResumeSummaryDTO> resumes = adminService.getCandidateResumes(40L, pageable);
        assertThat(resumes.getTotalElements()).isEqualTo(1);
        assertThat(resumes.getContent().get(0).getOriginalFileName()).isEqualTo("cv.pdf");
    }

    @Test
    void recruiterManagement_searchesRecruitersAndFetchesJobs() {
        Recruiter recruiter = buildRecruiter(10L, "rec@acme.com", "Acme");
        JobDescription job = buildJob(20L, recruiter, "Backend Dev", true);
        Pageable pageable = PageRequest.of(0, 10);

        when(recruiterRepository.searchRecruiters("Acme", "Tech", "Pune", pageable))
                .thenReturn(new PageImpl<>(List.of(recruiter), pageable, 1));
        when(recruiterService.getRecruiterById(10L, "admin@intellihire.com", true)).thenReturn(new RecruiterResponseDTO(
                10L, 100L, "Rec", "rec@acme.com", "Acme", null, null, "Tech", "Pune",
                "Lead", null, LocalDateTime.now(), LocalDateTime.now()
        ));
        when(recruiterRepository.existsById(10L)).thenReturn(true);
        when(jobDescriptionRepository.searchRecruiterJobs(10L, null, Boolean.TRUE, null, pageable))
                .thenReturn(new PageImpl<>(List.of(job), pageable, 1));

        PagedResponseDTO<RecruiterResponseDTO> recruiters = adminService.getRecruiters(" Acme ", " Tech ", " Pune ", pageable);
        assertThat(recruiters.getTotalElements()).isEqualTo(1);
        assertThat(recruiters.getContent().get(0).getCompanyName()).isEqualTo("Acme");

        assertThat(adminService.getRecruiterById("admin@intellihire.com", 10L).getId()).isEqualTo(10L);

        PagedResponseDTO<JobDescriptionResponseDTO> jobs = adminService.getRecruiterJobs(10L, null, Boolean.TRUE, null, pageable);
        assertThat(jobs.getTotalElements()).isEqualTo(1);
        assertThat(jobs.getContent().get(0).getJobTitle()).isEqualTo("Backend Dev");
    }

    @Test
    void jobManagement_updatesStatusAndMonitorsJobActivity() {
        Recruiter recruiter = buildRecruiter(10L, "rec@acme.com", "Acme");
        JobDescription job = buildJob(20L, recruiter, "Java Engineer", true);
        Pageable pageable = PageRequest.of(0, 10);

        when(jobDescriptionRepository.findById(20L)).thenReturn(Optional.of(job));
        when(jobDescriptionRepository.save(job)).thenReturn(job);
        when(jobDescriptionRepository.searchAllJobs(null, "Java", null, null, pageable))
                .thenReturn(new PageImpl<>(List.of(job), pageable, 1));
        when(jobApplicationRepository.countApplicationsByStatusForJobIds(List.of(20L))).thenReturn(List.<Object[]>of(
                new Object[]{20L, ApplicationStatus.APPLIED, 3L},
                new Object[]{20L, ApplicationStatus.SHORTLISTED, 2L},
                new Object[]{20L, ApplicationStatus.SELECTED, 1L}
        ));

        JobDescriptionResponseDTO deactivated = adminService.updateJobStatus(20L, new JobStatusUpdateDTO(false));
        assertThat(deactivated.isActive()).isFalse();

        PagedResponseDTO<AdminJobActivityDTO> activity = adminService.monitorJobActivity(null, " Java ", null, null, pageable);
        assertThat(activity.getTotalElements()).isEqualTo(1);
        AdminJobActivityDTO item = activity.getContent().get(0);
        assertThat(item.getJobId()).isEqualTo(20L);
        assertThat(item.getRecruiterEmail()).isEqualTo("rec@acme.com");
        assertThat(item.getTotalApplications()).isEqualTo(6L);
        assertThat(item.getAppliedCount()).isEqualTo(3L);
        assertThat(item.getShortlistedCount()).isEqualTo(2L);
        assertThat(item.getSelectedCount()).isEqualTo(1L);

        AdminJobActivityDTO singleActivity = adminService.getJobActivityById(20L);
        assertThat(singleActivity.getTotalApplications()).isEqualTo(6L);
    }

    @Test
    void applicationManagementAndInputValidation_workAndHandleErrors() {
        Recruiter recruiter = buildRecruiter(10L, "rec@acme.com", "Acme");
        JobDescription job = buildJob(20L, recruiter, "Java Engineer", true);
        JobApplication application = buildApplication(30L, job, 40L, "Prem Mishra", ApplicationStatus.SELECTED);
        Pageable pageable = PageRequest.of(0, 10);

        when(jobApplicationRepository.findAdminApplicationsFiltered(ApplicationStatus.SELECTED, 40L, 20L, pageable))
                .thenReturn(new PageImpl<>(List.of(application), pageable, 1));
        when(jobApplicationRepository.countAllApplicationsByStatus()).thenReturn(List.<Object[]>of(
                new Object[]{ApplicationStatus.SELECTED, 2L}
        ));
        when(userRepository.findById(999L)).thenReturn(Optional.empty());
        when(candidateRepository.existsById(999L)).thenReturn(false);

        PagedResponseDTO<JobApplicationResponseDTO> apps = adminService.getApplications(
                ApplicationStatus.SELECTED, 40L, 20L, pageable
        );
        assertThat(apps.getTotalElements()).isEqualTo(1);
        assertThat(apps.getContent().get(0).getStatus()).isEqualTo(ApplicationStatus.SELECTED);

        AdminApplicationStatsDTO appStats = adminService.getApplicationStatistics();
        assertThat(appStats.getTotalApplications()).isEqualTo(2L);
        assertThat(appStats.getSelectedCount()).isEqualTo(2L);

        assertThatThrownBy(() -> adminService.getUserById(999L)).isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> adminService.getUserById(0L)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> adminService.getCandidateById(-1L)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> adminService.getCandidateResumes(999L, pageable))
                .isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> adminService.getRecruiterById("admin@intellihire.com", 0L))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> adminService.getRecruiterJobs(999L, null, null, null, pageable))
                .isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> adminService.getJobActivityById(-5L)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> adminService.updateJobStatus(999L, new JobStatusUpdateDTO(false)))
                .isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> adminService.getApplications(null, 0L, null, pageable))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> adminService.getApplications(null, null, -2L, pageable))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> adminService.getRecentUsers(0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> adminService.getRecentApplications(51)).isInstanceOf(IllegalArgumentException.class);
    }

    private User buildUser(Long id, String fullName, String email, Role role, boolean enabled) {
        User user = new User(fullName, email, "encodedHash", role);
        user.setId(id);
        user.setEnabled(enabled);
        user.setCreatedAt(LocalDateTime.now());
        user.setUpdatedAt(LocalDateTime.now());
        return user;
    }

    private Recruiter buildRecruiter(Long id, String email, String companyName) {
        User user = buildUser(id + 100, "Recruiter User", email, Role.RECRUITER, true);
        Recruiter recruiter = new Recruiter(
                user, companyName, "https://acme.example.com", "Hiring", "Tech", "Pune", "Lead Recruiter", email
        );
        recruiter.setId(id);
        recruiter.setCreatedAt(LocalDateTime.now());
        recruiter.setUpdatedAt(LocalDateTime.now());
        return recruiter;
    }

    private Candidate buildCandidate(Long id, String fullName, String email) {
        Candidate candidate = new Candidate(fullName, email, "+91 9876543210", "Pune", "2 yrs", "Java Dev", "B.Tech");
        candidate.setId(id);
        candidate.setCreatedAt(LocalDateTime.now());
        return candidate;
    }

    private Resume buildResume(Long id, Candidate candidate, String fileName) {
        Resume resume = new Resume(candidate.getFullName(), candidate.getEmail(), fileName, "stored-" + fileName, "application/pdf", 1024L);
        resume.setId(id);
        resume.setCandidate(candidate);
        resume.setExtractedText("Java Spring Boot");
        resume.setUploadedAt(LocalDateTime.now());
        return resume;
    }

    private JobDescription buildJob(Long id, Recruiter recruiter, String title, boolean active) {
        JobDescription job = new JobDescription(
                title, recruiter.getCompanyName(), "Build APIs", "Java, Spring Boot", "2 yrs", "Pune", "FULL_TIME"
        );
        job.setId(id);
        job.setRecruiter(recruiter);
        job.setActive(active);
        job.setCreatedAt(LocalDateTime.now());
        return job;
    }

    private JobApplication buildApplication(
            Long id,
            JobDescription job,
            Long candidateId,
            String candidateName,
            ApplicationStatus status
    ) {
        Candidate candidate = buildCandidate(candidateId, candidateName, "prem@example.com");
        Resume resume = buildResume(70L, candidate, "cv.pdf");
        JobApplication application = new JobApplication(candidate, job, resume, status);
        application.setId(id);
        application.setAppliedAt(LocalDateTime.now());
        application.setUpdatedAt(LocalDateTime.now());
        return application;
    }
}
