package com.intellihire.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.intellihire.dto.ApplicationStatusUpdateDTO;
import com.intellihire.dto.CandidateResponseDTO;
import com.intellihire.dto.JobApplicationResponseDTO;
import com.intellihire.dto.JobDescriptionResponseDTO;
import com.intellihire.dto.JobStatusUpdateDTO;
import com.intellihire.dto.PagedResponseDTO;
import com.intellihire.dto.RecruiterDashboardDTO;
import com.intellihire.dto.RecruiterDashboardStatsDTO;
import com.intellihire.dto.ResumeSummaryDTO;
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
import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;

class RecruiterDashboardServiceTest {

    private RecruiterRepository recruiterRepository;
    private JobDescriptionRepository jobDescriptionRepository;
    private JobApplicationRepository jobApplicationRepository;
    private JobDescriptionService jobDescriptionService;
    private JobApplicationService jobApplicationService;
    private CandidateService candidateService;
    private RecruiterDashboardService dashboardService;

    @BeforeEach
    void setUp() {
        recruiterRepository = mock(RecruiterRepository.class);
        jobDescriptionRepository = mock(JobDescriptionRepository.class);
        jobApplicationRepository = mock(JobApplicationRepository.class);
        jobDescriptionService = mock(JobDescriptionService.class);
        jobApplicationService = mock(JobApplicationService.class);
        candidateService = mock(CandidateService.class);
        dashboardService = new RecruiterDashboardService(
                recruiterRepository,
                jobDescriptionRepository,
                jobApplicationRepository,
                jobDescriptionService,
                jobApplicationService,
                candidateService
        );
    }

    @Test
    void getDashboard_returnsAggregatedProfileStatsRecentJobsAndApplications() {
        Recruiter recruiter = buildRecruiter(1L, "recruiter@acme.com", "Acme Hiring");
        JobDescription job = buildJob(10L, recruiter, "Senior Java Engineer", true);
        JobApplication application = buildApplication(100L, job, 20L, "Prem Mishra", ApplicationStatus.SHORTLISTED);

        when(recruiterRepository.findByUserEmailIgnoreCase("recruiter@acme.com")).thenReturn(Optional.of(recruiter));
        when(jobDescriptionRepository.countByRecruiterId(1L)).thenReturn(3L);
        when(jobDescriptionRepository.countByRecruiterIdAndActiveTrue(1L)).thenReturn(2L);
        when(jobApplicationRepository.countApplicationsByStatusForRecruiter(1L)).thenReturn(List.of(
                new Object[]{ApplicationStatus.APPLIED, 4L},
                new Object[]{ApplicationStatus.SHORTLISTED, 2L},
                new Object[]{ApplicationStatus.INTERVIEW, 1L},
                new Object[]{ApplicationStatus.SELECTED, 1L}
        ));
        when(jobDescriptionRepository.findByRecruiterId(eq(1L), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(job)));
        when(jobApplicationRepository.findByJobDescriptionRecruiterId(eq(1L), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(application)));

        RecruiterDashboardDTO dashboard = dashboardService.getDashboard("RECRUITER@acme.com");

        assertThat(dashboard.getProfile().getCompanyName()).isEqualTo("Acme Hiring");
        assertThat(dashboard.getStatistics().getTotalJobs()).isEqualTo(3L);
        assertThat(dashboard.getStatistics().getActiveJobs()).isEqualTo(2L);
        assertThat(dashboard.getStatistics().getTotalApplications()).isEqualTo(8L);
        assertThat(dashboard.getStatistics().getShortlistedCount()).isEqualTo(2L);
        assertThat(dashboard.getStatistics().getInterviewCount()).isEqualTo(1L);
        assertThat(dashboard.getStatistics().getSelectedCount()).isEqualTo(1L);
        assertThat(dashboard.getStatistics().getRejectedCount()).isZero();
        assertThat(dashboard.getRecentJobs()).hasSize(1);
        assertThat(dashboard.getRecentJobs().get(0).isActive()).isTrue();
        assertThat(dashboard.getRecentApplications()).hasSize(1);
        assertThat(dashboard.getRecentApplications().get(0).getCandidateName()).isEqualTo("Prem Mishra");
    }

    @Test
    void getDashboardJobs_normalizesFiltersAndMapsPagedResponse() {
        Recruiter recruiter = buildRecruiter(1L, "recruiter@acme.com", "Acme Hiring");
        JobDescription job = buildJob(10L, recruiter, "Java Developer", true);
        Pageable pageable = PageRequest.of(0, 10);

        when(recruiterRepository.findByUserEmailIgnoreCase("recruiter@acme.com")).thenReturn(Optional.of(recruiter));
        when(jobDescriptionRepository.searchRecruiterJobs(1L, "Java", Boolean.TRUE, "Pune", pageable))
                .thenReturn(new PageImpl<>(List.of(job), pageable, 1));

        PagedResponseDTO<JobDescriptionResponseDTO> result = dashboardService.getDashboardJobs(
                "recruiter@acme.com", "  Java  ", Boolean.TRUE, " Pune ", pageable
        );

        assertThat(result.getTotalElements()).isEqualTo(1);
        assertThat(result.getContent().get(0).getJobTitle()).isEqualTo("Java Developer");
        assertThat(result.getContent().get(0).isActive()).isTrue();
    }

    @Test
    void getDashboardApplications_enforcesJobOwnershipWhenJobIdFilterProvided() {
        Recruiter recruiter = buildRecruiter(1L, "recruiter@acme.com", "Acme Hiring");
        Recruiter otherRecruiter = buildRecruiter(2L, "other@beta.com", "Beta Corp");
        JobDescription otherJob = buildJob(99L, otherRecruiter, "Other Job", true);
        Pageable pageable = PageRequest.of(0, 10);

        when(recruiterRepository.findByUserEmailIgnoreCase("recruiter@acme.com")).thenReturn(Optional.of(recruiter));
        when(jobDescriptionRepository.findById(99L)).thenReturn(Optional.of(otherJob));

        assertThatThrownBy(() -> dashboardService.getDashboardApplications(
                "recruiter@acme.com", ApplicationStatus.APPLIED, 99L, pageable
        )).isInstanceOf(AccessDeniedException.class);

        verify(jobApplicationRepository, never())
                .findRecruiterApplicationsFiltered(any(), any(), any(), any());
    }

    @Test
    void updateMyJobStatus_togglesActiveFlagAndBlocksOtherRecruiter() {
        Recruiter recruiter = buildRecruiter(1L, "recruiter@acme.com", "Acme Hiring");
        Recruiter otherRecruiter = buildRecruiter(2L, "other@beta.com", "Beta Corp");
        JobDescription ownJob = buildJob(10L, recruiter, "Java Engineer", true);
        JobDescription otherJob = buildJob(11L, otherRecruiter, "Python Engineer", true);

        when(recruiterRepository.findByUserEmailIgnoreCase("recruiter@acme.com")).thenReturn(Optional.of(recruiter));
        when(jobDescriptionRepository.findById(10L)).thenReturn(Optional.of(ownJob));
        when(jobDescriptionRepository.findById(11L)).thenReturn(Optional.of(otherJob));
        when(jobDescriptionRepository.save(ownJob)).thenReturn(ownJob);

        JobDescriptionResponseDTO updated = dashboardService.updateMyJobStatus(
                "recruiter@acme.com", 10L, new JobStatusUpdateDTO(false)
        );

        assertThat(updated.isActive()).isFalse();
        verify(jobDescriptionRepository).save(ownJob);

        assertThatThrownBy(() -> dashboardService.updateMyJobStatus(
                "recruiter@acme.com", 11L, new JobStatusUpdateDTO(false)
        )).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void createUpdateAndDeleteMyJob_enforceOwnershipAndDelegateSafely() {
        Recruiter recruiter = buildRecruiter(1L, "recruiter@acme.com", "Acme Hiring");
        Recruiter spoofedOther = buildRecruiter(99L, "spoof@evil.com", "Evil");
        JobDescription request = new JobDescription(
                "Backend Dev", "Acme Hiring", "Build APIs", "Java, Spring Boot", "2 yrs", "Pune", "FULL_TIME"
        );
        request.setRecruiter(spoofedOther);

        JobDescription saved = buildJob(10L, recruiter, "Backend Dev", true);
        when(recruiterRepository.findByUserEmailIgnoreCase("recruiter@acme.com")).thenReturn(Optional.of(recruiter));
        when(jobDescriptionService.createJob(request)).thenReturn(saved);
        when(jobDescriptionRepository.findById(10L)).thenReturn(Optional.of(saved));
        when(jobDescriptionService.updateJob(10L, request)).thenReturn(saved);

        JobDescriptionResponseDTO created = dashboardService.createMyJob("recruiter@acme.com", request);
        assertThat(created.getRecruiterId()).isEqualTo(1L);
        assertThat(request.getRecruiter()).isSameAs(recruiter);

        JobDescriptionResponseDTO updated = dashboardService.updateMyJob("recruiter@acme.com", 10L, request);
        assertThat(updated.getId()).isEqualTo(10L);

        dashboardService.deleteMyJob("recruiter@acme.com", 10L);
        verify(jobDescriptionService).deleteJob(10L);
    }

    @Test
    void getApplicantCandidateDetailsAndUpdateStatus_enforceRecruiterOwnership() {
        Recruiter recruiter = buildRecruiter(1L, "recruiter@acme.com", "Acme Hiring");
        Recruiter otherRecruiter = buildRecruiter(2L, "other@beta.com", "Beta Corp");
        JobDescription ownJob = buildJob(10L, recruiter, "Java Engineer", true);
        JobDescription otherJob = buildJob(11L, otherRecruiter, "Other Job", true);
        JobApplication ownApp = buildApplication(100L, ownJob, 50L, "Prem Mishra", ApplicationStatus.APPLIED);
        JobApplication otherApp = buildApplication(101L, otherJob, 50L, "Prem Mishra", ApplicationStatus.APPLIED);

        CandidateResponseDTO candidateDto = new CandidateResponseDTO(
                50L, "Prem Mishra", "prem@example.com", null, "Pune", "2 yrs", "Java Dev", "B.Tech",
                LocalDateTime.now(),
                List.of(new ResumeSummaryDTO(300L, "cv.pdf", "application/pdf", 1024L, LocalDateTime.now(), true))
        );
        JobApplicationResponseDTO updatedAppDto = new JobApplicationResponseDTO(
                100L, 50L, "Prem Mishra", "prem@example.com", 10L, "Java Engineer", "Acme Hiring",
                300L, "cv.pdf", ApplicationStatus.SHORTLISTED, LocalDateTime.now(), LocalDateTime.now()
        );

        when(recruiterRepository.findByUserEmailIgnoreCase("recruiter@acme.com")).thenReturn(Optional.of(recruiter));
        when(jobApplicationRepository.findById(100L)).thenReturn(Optional.of(ownApp));
        when(jobApplicationRepository.findById(101L)).thenReturn(Optional.of(otherApp));
        when(candidateService.getCandidateById(50L)).thenReturn(candidateDto);
        when(jobApplicationService.updateApplicationStatus(eq(100L), any(ApplicationStatusUpdateDTO.class)))
                .thenReturn(updatedAppDto);

        CandidateResponseDTO candidate = dashboardService.getApplicantCandidateDetails("recruiter@acme.com", 100L);
        assertThat(candidate.getFullName()).isEqualTo("Prem Mishra");
        assertThat(candidate.getResumes()).hasSize(1);

        JobApplicationResponseDTO updatedStatus = dashboardService.updateApplicationStatus(
                "recruiter@acme.com", 100L, new ApplicationStatusUpdateDTO(ApplicationStatus.SHORTLISTED)
        );
        assertThat(updatedStatus.getStatus()).isEqualTo(ApplicationStatus.SHORTLISTED);

        assertThatThrownBy(() -> dashboardService.getApplicantCandidateDetails("recruiter@acme.com", 101L))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> dashboardService.updateApplicationStatus(
                "recruiter@acme.com", 101L, new ApplicationStatusUpdateDTO(ApplicationStatus.SHORTLISTED)
        )).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void getRecentApplications_andMissingRecruiterProfile_validateInputs() {
        when(recruiterRepository.findByUserEmailIgnoreCase("missing@acme.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> dashboardService.getDashboardStatistics("missing@acme.com"))
                .isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> dashboardService.getRecentApplications("recruiter@acme.com", 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> dashboardService.getRecentApplications("recruiter@acme.com", 51))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void getDashboardStatistics_countsAllJobsAndApplications() {
        Recruiter recruiter = buildRecruiter(1L, "recruiter@acme.com", "Acme Hiring");
        when(recruiterRepository.findByUserEmailIgnoreCase("recruiter@acme.com")).thenReturn(Optional.of(recruiter));
        when(jobDescriptionRepository.countByRecruiterId(1L)).thenReturn(5L);
        when(jobDescriptionRepository.countByRecruiterIdAndActiveTrue(1L)).thenReturn(4L);
        when(jobApplicationRepository.countApplicationsByStatusForRecruiter(1L)).thenReturn(List.<Object[]>of(
                new Object[]{ApplicationStatus.REJECTED, 3L}
        ));

        RecruiterDashboardStatsDTO stats = dashboardService.getDashboardStatistics("recruiter@acme.com");
        assertThat(stats.getTotalJobs()).isEqualTo(5L);
        assertThat(stats.getActiveJobs()).isEqualTo(4L);
        assertThat(stats.getTotalApplications()).isEqualTo(3L);
        assertThat(stats.getRejectedCount()).isEqualTo(3L);
        assertThat(stats.getShortlistedCount()).isZero();
    }

    private Recruiter buildRecruiter(Long id, String email, String companyName) {
        User user = new User("Recruiter User", email, "hash", Role.RECRUITER);
        user.setId(id + 100);
        Recruiter recruiter = new Recruiter(
                user, companyName, "https://acme.example.com", "Hiring platform", "Tech", "Pune", "Lead Recruiter", "hr@acme.com"
        );
        recruiter.setId(id);
        recruiter.setCreatedAt(LocalDateTime.now());
        recruiter.setUpdatedAt(LocalDateTime.now());
        return recruiter;
    }

    private JobDescription buildJob(Long id, Recruiter recruiter, String title, boolean active) {
        JobDescription job = new JobDescription(
                title, recruiter.getCompanyName(), "Build backend APIs", "Java, Spring Boot", "2 yrs", "Pune", "FULL_TIME"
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
        Candidate candidate = new Candidate(candidateName, "cand@example.com", null, "Pune", "2 yrs", "Java Dev", "B.Tech");
        candidate.setId(candidateId);
        Resume resume = new Resume(candidateName, "cand@example.com", "cv.pdf", "stored.pdf", "application/pdf", 1024L);
        resume.setId(300L);
        JobApplication application = new JobApplication(candidate, job, resume, status);
        application.setId(id);
        application.setAppliedAt(LocalDateTime.now());
        application.setUpdatedAt(LocalDateTime.now());
        return application;
    }
}
